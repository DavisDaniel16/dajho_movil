package com.example.dajho

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class EmailOtpUiState(
    val busy:Boolean=false,val error:String?=null,val notice:String?=null,
    val stage:EmailOtpStage=EmailOtpStage.CODE,val maskedEmail:String="",
    val waitSeconds:Long=0,val ready:Boolean=false,val revoked:Boolean=true
)
internal class EmailOtpViewModel:ViewModel() {
    private val mutableState=MutableStateFlow(EmailOtpUiState())
    val state=mutableState.asStateFlow()
    var flow:EmailOtpFlow?=null
        private set
    private var attached=false
    private var transferred=false
    private var request:Job?=null
    private fun publish(error:String?=null,notice:String?=null,revoked:Boolean=true) {
        val current=flow
        mutableState.value=EmailOtpUiState(
            busy=current?.busy?.value==true,error=error,notice=notice,stage=current?.stage?.value ?: EmailOtpStage.CODE,
            maskedEmail=maskEmail(current?.email.orEmpty()),waitSeconds=current?.secondsUntilResend() ?: 0,
            ready=current!=null,revoked=revoked
        )
    }
    fun attach(context:Context,id:String?,email:String,purpose:EmailOtpPurpose,legacy:Uri?=null,resetOnly:Boolean=false) {
        if(attached) return
        attached=true
        viewModelScope.launch {
            try {
                flow=EmailOtpSessions.find(id)
                if(resetOnly) {
                    if(flow?.canUpdatePassword()!=true) throw OtpFlowException(OtpFailure.RECOVERY)
                } else if(flow==null) {
                    if(legacy==null && !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches())
                        throw OtpFlowException(OtpFailure.CONTEXT)
                    flow=EmailOtpSessions.create(context,email,purpose)
                }
                if(flow?.purpose!=purpose) throw OtpFlowException(OtpFailure.CONTEXT)
                publish(notice=if(id!=null && EmailOtpSessions.find(id)==null) "Solicita un código nuevo para continuar." else null)
                if(legacy!=null) {
                    val recoveryFragment=purpose==EmailOtpPurpose.RECOVERY && legacy.getQueryParameter("token_hash")==null
                    runAction(notice=if(recoveryFragment) "Enlace histórico reconocido. Solicita un código nuevo para recuperar la contraseña." else null) {
                        val link=LegacyAuthLink.parse(legacy) ?: throw OtpFlowException(OtpFailure.CONTEXT)
                        if(link.purpose!=purpose) throw OtpFlowException(OtpFailure.CONTEXT)
                        if(link.hash!=null) it.verifyHistoricalHash(link.hash)
                        else it.inspectHistoricalSession(requireNotNull(link.access),requireNotNull(link.refresh))
                    }
                }
                while(true) {
                    delay(1_000)
                    if(flow?.stage?.value==EmailOtpStage.RECOVERY_VERIFIED && flow?.canUpdatePassword()!=true) {
                        flow?.cancel();publish(error=OtpFlowException(OtpFailure.RECOVERY).otpMessage())
                    } else mutableState.value=mutableState.value.copy(waitSeconds=flow?.secondsUntilResend() ?: 0)
                }
            } catch(error:Exception) {
                error.rethrowCancellation()
                logTechnicalFailure("EmailOtp","attach_verification",error)
                publish(error=error.otpMessage())
            }
        }
    }
    fun verify(code:String)=runAction {it.verify(code)}
    fun resend()=runAction(notice="Si la dirección puede recibir este correo, encontrarás un código nuevo. Revisa también Spam.") {it.resend()}
    fun updatePassword(password:String)=runAction {current ->
        val revoked=current.updatePassword(password)
        publish(revoked=revoked)
    }
    private fun runAction(notice:String?=null,action:suspend (EmailOtpFlow)->Unit) {
        if(request?.isActive==true || mutableState.value.busy) return
        val current=flow ?: return
        request=viewModelScope.launch {
            mutableState.value=mutableState.value.copy(busy=true,error=null,notice=null)
            try {
                action(current)
                val revoked=mutableState.value.revoked
                publish(notice=notice,revoked=revoked)
            } catch(error:Exception) {
                error.rethrowCancellation()
                logTechnicalFailure("EmailOtp",if(current.purpose==EmailOtpPurpose.RECOVERY) "recovery_step" else "signup_step",error)
                publish(error=error.otpMessage())
            }
        }
    }
    fun transfer():String? {transferred=true;return flow?.id}
    override fun onCleared() {
        if(!transferred) EmailOtpSessions.release(flow?.id)
        super.onCleared()
    }
}
internal fun maskEmail(email:String):String {
    val parts=email.split('@',limit=2)
    if(parts.size!=2 || parts[0].isBlank()) return "•••"
    val domain=parts[1].split('.',limit=2)
    return parts[0].take(1)+"•••@"+domain[0].take(1)+"•••"+(domain.getOrNull(1)?.let {".$it"} ?: "")
}
internal class LegacyAuthLink(
    val purpose:EmailOtpPurpose,val hash:String?=null,val access:String?=null,val refresh:String?=null
) {
    companion object {
        fun parse(uri:Uri):LegacyAuthLink? {
            if(!AuthRedirect.isTrusted(uri)) return null
            val fragment=Uri.parse("https://callback.invalid/?"+uri.fragment.orEmpty())
            if(listOf("type","token_hash","code").any {uri.getQueryParameters(it).size>1} ||
                listOf("type","access_token","refresh_token").any {fragment.getQueryParameters(it).size>1}) return null
            if(uri.getQueryParameter("token_hash")!=null && fragment.getQueryParameter("access_token")!=null) return null
            val queryType=uri.getQueryParameter("type")
            val fragmentType=fragment.getQueryParameter("type")
            if(queryType!=null && fragmentType!=null && queryType!=fragmentType) return null
            val purpose=when(queryType ?: fragmentType) {
                "signup","email" ->EmailOtpPurpose.SIGNUP
                "recovery" ->EmailOtpPurpose.RECOVERY
                else ->return null
            }
            val hash=uri.getQueryParameter("token_hash")?.takeIf {it.isNotBlank()}
            if(hash!=null) return LegacyAuthLink(purpose,hash=hash)
            val access=fragment.getQueryParameter("access_token")?.takeIf {it.isNotBlank()} ?: return null
            val refresh=fragment.getQueryParameter("refresh_token")?.takeIf {it.isNotBlank()} ?: return null
            return LegacyAuthLink(purpose,access=access,refresh=refresh)
        }
    }
}
