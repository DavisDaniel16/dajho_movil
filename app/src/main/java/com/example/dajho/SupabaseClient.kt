package com.example.dajho

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.gotrue.Auth
import io.github.jan.supabase.gotrue.SettingsSessionManager
import io.github.jan.supabase.storage.Storage
import io.github.jan.supabase.postgrest.Postgrest

object SupabaseModule {
    val client: SupabaseClient by lazy {
        createSupabaseClient(
            supabaseUrl = AuthUrls.projectOrigin(BuildConfig.SUPABASE_URL),
            supabaseKey = BuildConfig.SUPABASE_ANON_KEY
        ) {
            // SDK exceptions can include private request context. App diagnostics use sanitized labels.
            defaultLogLevel=io.github.jan.supabase.logging.LogLevel.NONE
            install(Auth) {
                sessionManager = SettingsSessionManager()
                autoLoadFromStorage = true
                autoSaveToStorage = true
                alwaysAutoRefresh = true
                scheme = AuthRedirect.scheme
                host = AuthRedirect.host
            }
            install(Postgrest)
            install(Storage)
        }
    }
}
