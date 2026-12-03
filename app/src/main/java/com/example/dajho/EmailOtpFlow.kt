package com.example.dajho

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.gotrue.OtpType
import io.github.jan.supabase.gotrue.SignOutScope
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.gotrue.user.UserInfo
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

internal enum class EmailOtpPurpose(val apiType:OtpType.Email) { SIGNUP(OtpType.Email.SIGNUP), RECOVERY(OtpType.Email.RECOVERY) }
internal enum class EmailOtpStage { CODE, SIGNUP_VERIFIED, RECOVERY_VERIFIED, COMPLETE, CANCELLED }
internal enum class OtpFailure { CODE, WAIT, CONTEXT, RECOVERY, CONFIGURATION, OFFLINE }
internal class OtpFlowException(val failure:OtpFailure):IllegalStateException()

/**
 * Owns an isolated, non-persistent Auth client. Its sessions are never imported into the
 * commercial client. Only the server can consume a signup/recovery OTP and grant a session.
 */
internal class EmailOtpFlow(
    internal val client:SupabaseClient,
    email:String,
    val purpose:EmailOtpPurpose,
    private val currentScope:()->String={""},
    private val online:()->Boolean={true},
    private val nowMs:()->Long={System.nanoTime()/1_000_000}
) {
    val id:String=java.util.UUID.randomUUID().toString()
    var email:String=email.trim()
        private set
    private val initialScope=currentScope()
    private val createdAt=nowMs()
    private var verifiedAt=0L
    private var verifiedUserId:String?=null
    private var resendAt=0L
    private val mutex=Mutex()
    private val mutableStage=MutableStateFlow(EmailOtpStage.CODE)
    val stage=mutableStage.asStateFlow()
    private val mutableBusy=MutableStateFlow(false)
    val busy=mutableBusy.asStateFlow()

    fun secondsUntilResend():Long=((resendAt-nowMs()).coerceAtLeast(0)+999)/1000
    fun cancel() {mutableStage.value=EmailOtpStage.CANCELLED;verifiedUserId=null}
    private fun checkContext() {
        if(stage.value==EmailOtpStage.CANCELLED || currentScope()!=initialScope || nowMs()-createdAt>30*60_000L)
            throw OtpFlowException(OtpFailure.CONTEXT)
    }
    private fun checkNetwork() {if(!online()) throw OtpFlowException(OtpFailure.OFFLINE)}
    private fun requireCodeStage() {
        if(stage.value!=EmailOtpStage.CODE) throw OtpFlowException(OtpFailure.CONTEXT)
    }
    private suspend fun exclusive(block:suspend ()->Unit):Boolean {
        if(!mutex.tryLock()) return false
        mutableBusy.value=true
        try {checkContext();checkNetwork();block();return true}
        finally {mutableBusy.value=false;mutex.unlock()}
    }

    suspend fun register(password:String,metadata:JsonObject):Boolean=exclusive {
        requireCodeStage()
        require(purpose==EmailOtpPurpose.SIGNUP)
        // Even if the transport outcome is unknown, avoid immediate duplicate email requests.
        resendAt=nowMs()+60_000
        val pending=AuthRequests.register(client,BuildConfig.AUTH_REDIRECT_URL,email,password,metadata)
        try {
            checkContext()
            if(pending==null || client.auth.currentSessionOrNull()!=null)
                throw OtpFlowException(OtpFailure.CONFIGURATION)
        } finally {client.auth.clearSession()}
    }

    suspend fun resend():Boolean=exclusive {
        requireCodeStage()
        if(secondsUntilResend()>0) throw OtpFlowException(OtpFailure.WAIT)
        resendAt=nowMs()+60_000
        try {
            if(purpose==EmailOtpPurpose.SIGNUP) client.auth.resendEmail(OtpType.Email.SIGNUP,email)
            else AuthRequests.recover(client,BuildConfig.AUTH_REDIRECT_URL,email)
        } catch(error:Exception) {
            error.rethrowCancellation()
            // Do not disclose whether an address exists. All other errors remain specific.
            val code=error.causeChain().filterIsInstance<RestException>().firstOrNull()?.error
            if(code !in setOf("user_not_found","email_not_found")) throw error
        }
        checkContext()
    }

    suspend fun verify(code:String):Boolean=exclusive {
        requireCodeStage()
        // Hosted Auth supports 6..10 digits. The actual project length is server-authoritative.
        if(code.length !in 6..10 || code.any {it !in '0'..'9'}) throw OtpFlowException(OtpFailure.CODE)
        try {
            client.auth.verifyEmailOtp(purpose.apiType,email,code)
            acceptVerifiedUser(client.auth.currentUserOrNull())
        } catch(error:Exception) {
            withContext(NonCancellable) {client.auth.clearSession()}
            throw error
        }
    }

    private suspend fun acceptVerifiedUser(user:UserInfo?) {
        checkContext()
        if(user==null || user.email.isNullOrBlank() || user.emailConfirmedAt==null ||
            email.isNotBlank() && !email.equals(user.email,ignoreCase=true)) throw OtpFlowException(OtpFailure.CONTEXT)
        email=requireNotNull(user.email)
        if(purpose==EmailOtpPurpose.RECOVERY) {
            verifiedUserId=user.id;verifiedAt=nowMs()
            mutableStage.value=EmailOtpStage.RECOVERY_VERIFIED
        } else {
            mutableStage.value=EmailOtpStage.SIGNUP_VERIFIED
            client.auth.clearSession()
        }
    }

    /** A historical hash is still verified by the server for the exact recovery/signup purpose. */
    suspend fun verifyHistoricalHash(hash:String):Boolean=exclusive {
        requireCodeStage()
        try {
            client.auth.verifyEmailOtp(purpose.apiType,tokenHash=hash)
            acceptVerifiedUser(client.auth.currentUserOrNull())
        } catch(error:Exception) {
            withContext(NonCancellable) {client.auth.clearSession()}
            throw error
        }
    }

    /**
     * Old implicit links lack a trusted proof of OTP purpose in their user-controlled fragment.
     * Validate the user remotely; recovery must request a fresh code before changing a password.
     */
    suspend fun inspectHistoricalSession(access:String,refresh:String):Boolean=exclusive {
        requireCodeStage()
        try {
            client.auth.importAuthToken(access,refresh,autoRefresh=false)
            val user=client.auth.retrieveUserForCurrentSession()
            checkContext()
            if(user.email.isNullOrBlank() || user.emailConfirmedAt==null) throw OtpFlowException(OtpFailure.CONTEXT)
            email=requireNotNull(user.email)
            if(purpose==EmailOtpPurpose.SIGNUP) mutableStage.value=EmailOtpStage.SIGNUP_VERIFIED
        } finally {withContext(NonCancellable) {client.auth.clearSession()}}
    }

    fun canUpdatePassword():Boolean=runCatching {
        checkContext()
        stage.value==EmailOtpStage.RECOVERY_VERIFIED && verifiedUserId!=null &&
            nowMs()-verifiedAt<=10*60_000L && client.auth.currentUserOrNull()?.id==verifiedUserId &&
            client.auth.currentUserOrNull()?.email.equals(email,ignoreCase=true)
    }.getOrDefault(false)

    /** Returns whether revocation was confirmed; a successful password update is never repeated. */
    suspend fun updatePassword(password:String):Boolean {
        var revoked=false
        val accepted=exclusive {
            if(!canUpdatePassword()) throw OtpFlowException(OtpFailure.RECOVERY)
            require(password.length>=8 && PasswordStrength.evaluate(password).isAcceptable)
            val user=client.auth.updateUser {this.password=password}
            checkContext()
            if(user.id!=verifiedUserId) throw OtpFlowException(OtpFailure.CONTEXT)
            mutableStage.value=EmailOtpStage.COMPLETE
            verifiedUserId=null
            try {
                client.auth.signOut(SignOutScope.GLOBAL)
                revoked=true
            } catch(error:Exception) {
                error.rethrowCancellation()
                logTechnicalFailure("EmailOtp","recovery_revoke_sessions",error)
            } finally {withContext(NonCancellable) {client.auth.clearSession()}}
        }
        if(!accepted) return false
        return revoked
    }

    suspend fun dispose() {
        cancel()
        withContext(NonCancellable) {client.auth.clearSession();client.close()}
    }
}

internal fun Throwable.otpMessage():String {
    rethrowCancellation()
    if(this is OtpFlowException) return when(failure) {
        OtpFailure.CODE ->"Introduce el código numérico completo que recibiste por correo (6 a 10 dígitos)."
        OtpFailure.WAIT ->"Espera a que termine la cuenta regresiva para solicitar otro código."
        OtpFailure.CONTEXT ->"El correo, la cuenta o el contexto de verificación cambió. Inicia de nuevo."
        OtpFailure.RECOVERY ->"Valida primero un código de recuperación vigente."
        OtpFailure.CONFIGURATION ->"La confirmación de correo requiere revisar la configuración de Supabase. Contacta a soporte."
        OtpFailure.OFFLINE ->"Conéctate a internet para verificar tu identidad con Supabase."
    }
    val remote=causeChain().filterIsInstance<RestException>().firstOrNull()
    return when {
        remote?.statusCode==429 || remote?.error?.startsWith("over_")==true ->"Espera antes de solicitar o verificar otro código. El servidor limita los intentos."
        remote?.error in setOf("otp_expired","otp_disabled","invalid_credentials") || remote?.statusCode==400 ->
            "El código es incorrecto, venció o ya fue utilizado. Revísalo o solicita uno nuevo."
        remote?.statusCode==401 ->"La autorización ya no es válida. Solicita y verifica un código nuevo."
        remote?.statusCode==403 ->"No se pudo autorizar esta verificación. Revisa el código o solicita uno nuevo."
        else ->userMessage("verificar tu identidad")
    }
}
