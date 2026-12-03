package com.example.dajho

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.gotrue.providers.builtin.Email
import kotlinx.serialization.json.JsonObject
import java.net.URI

/** Validate configuration before sending credentials; never normalize a URL into another endpoint. */
internal object AuthUrls {
    fun projectOrigin(value:String):String {
        val uri=URI(value)
        require(uri.scheme=="https" && !uri.host.isNullOrBlank() && !isLocal(uri.host) &&
            uri.userInfo==null && uri.query==null && uri.fragment==null &&
            uri.port in setOf(-1,443) && uri.path in setOf("","/")) { "La URL de autenticación no es válida" }
        return value.trimEnd('/')
    }

    fun redirect(value:String):String {
        val uri=URI(value)
        require(!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank() && !isLocal(uri.host) &&
            uri.userInfo==null && uri.query==null && uri.fragment==null && uri.port==-1 &&
            uri.scheme.lowercase() !in setOf("http","javascript","file","content","intent")) {
            "La URL de retorno de autenticación no es válida"
        }
        return value
    }

    private fun isLocal(host:String)=host.lowercase() in setOf("localhost","127.0.0.1","0.0.0.0","[::1]","::1") ||
        host.lowercase().endsWith(".localhost") || host.lowercase().endsWith(".local")
}

internal object AuthRequests {
    suspend fun register(client:SupabaseClient,redirectUrl:String,email:String,password:String,metadata:JsonObject) =
        client.auth.signUpWith(Email,redirectUrl=AuthUrls.redirect(redirectUrl)) {
            this.email=email
            this.password=password
            data=metadata
        }

    suspend fun recover(client:SupabaseClient,redirectUrl:String,email:String) =
        client.auth.resetPasswordForEmail(email,AuthUrls.redirect(redirectUrl))
}
