package com.example.dajho

import android.content.Context
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.gotrue.*
import kotlinx.coroutines.*
import java.util.concurrent.ConcurrentHashMap

internal fun createEmailOtpClient(url:String,key:String,engine:io.ktor.client.engine.HttpClientEngine?=null)=
    createSupabaseClient(AuthUrls.projectOrigin(url),key) {
        defaultLogLevel=io.github.jan.supabase.logging.LogLevel.NONE
        if(engine!=null) httpEngine=engine
        install(Auth) {
            sessionManager=MemorySessionManager();codeVerifierCache=MemoryCodeVerifierCache()
            autoLoadFromStorage=false;autoSaveToStorage=false;alwaysAutoRefresh=false
        }
    }

/** Process-only ownership: IDs may survive recreation, but never restore a recovery grant after process death. */
internal object EmailOtpSessions {
    private val flows=ConcurrentHashMap<String,EmailOtpFlow>()
    private val legacyLinks=ConcurrentHashMap<String,android.net.Uri>()
    fun putLegacy(id:String,uri:android.net.Uri) {legacyLinks[id]=uri}
    fun takeLegacy(id:String?):android.net.Uri?=id?.let(legacyLinks::remove)
    private val cleanupScope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private fun scope():String=(SupabaseModule.client.auth.currentUserOrNull()?.id
        ?: BusinessSession.localUserId.orEmpty())+":"+BusinessSession.scopeVersion
    suspend fun create(context:Context,email:String,purpose:EmailOtpPurpose):EmailOtpFlow {
        SupabaseModule.client.auth.awaitInitialization()
        val app=context.applicationContext
        val isolated=createEmailOtpClient(BuildConfig.SUPABASE_URL,BuildConfig.SUPABASE_ANON_KEY)
        return EmailOtpFlow(isolated,email,purpose,::scope,{app.hasInternetConnection()}).also {flow ->
            retain(flow)
            // Bound abandoned sensitive contexts even if an Activity never returns.
            cleanupScope.launch {delay(30*60_000L);release(flow.id)}
        }
    }
    internal fun retain(flow:EmailOtpFlow) {flows[flow.id]=flow}
    fun find(id:String?):EmailOtpFlow?=id?.let(flows::get)
    fun release(id:String?) {
        id?.let(legacyLinks::remove)
        val flow=id?.let(flows::remove) ?: return
        flow.cancel()
        cleanupScope.launch {flow.dispose()}
    }
}
