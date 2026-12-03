package com.example.dajho

import android.app.Application
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.gotrue.Auth
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.*
import io.ktor.http.content.TextContent
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class AuthRequestsTest {
    private val redirect="dajho://auth/callback"
    private fun client(engine:MockEngine)=createSupabaseClient("https://auth.example.test","test-key") {
        httpEngine=engine
        install(Auth) {
            sessionManager=io.github.jan.supabase.gotrue.MemorySessionManager()
            codeVerifierCache=io.github.jan.supabase.gotrue.MemoryCodeVerifierCache()
            autoLoadFromStorage=false
            autoSaveToStorage=false
            alwaysAutoRefresh=false
            scheme="dajho";host="auth"
        }
    }

    @Test fun signupUsesExactCallbackAndCorrectEndpointEvenWhenServerReturns404()=runBlocking {
        var calls=0
        val client=client(MockEngine {request ->
            calls++
            assertEquals(HttpMethod.Post,request.method)
            assertEquals("/auth/v1/signup",request.url.encodedPath)
            assertEquals(redirect,request.url.parameters["redirect_to"])
            val body=Json.parseToJsonElement((request.body as TextContent).text).jsonObject
            assertEquals("user@example.test",body["email"]!!.jsonPrimitive.content)
            assertEquals("business",body["data"]!!.jsonObject["negocio_nombre"]!!.jsonPrimitive.content)
            respond("""{"code":404,"error_code":"not_found","msg":"private SMTP details"}""",HttpStatusCode.NotFound,
                headersOf(HttpHeaders.ContentType,"application/json"))
        })
        try {
            val error=runCatching { AuthRequests.register(client,redirect,"user@example.test","valid-password",
                buildJsonObject {put("negocio_nombre","business")}) }.exceptionOrNull()
            assertNotNull(error)
            assertTrue(error!!.userMessage("crear la cuenta").contains("404"))
            assertFalse(error.userMessage().contains("SMTP"))
            assertEquals(1,calls)
        } finally {client.close()}
    }

    @Test fun recoveryUsesSameExactCallbackWithoutImportingASession()=runBlocking {
        var calls=0
        val client=client(MockEngine {request ->
            calls++
            assertEquals("/auth/v1/recover",request.url.encodedPath)
            assertEquals(redirect,request.url.parameters["redirect_to"])
            respond("{}",HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
        })
        try {
            AuthRequests.recover(client,redirect,"user@example.test")
            assertEquals(1,calls)
        } finally {client.close()}
    }

    @Test fun invalidCallbackNeverSendsCredentials()=runBlocking {
        var calls=0
        val client=client(MockEngine {calls++;respond("{}")})
        try {
            assertTrue(runCatching {AuthRequests.register(client,"http://localhost:3000","private@example.test",
                "private-password",buildJsonObject {})}.isFailure)
            assertEquals(0,calls)
        } finally {client.close()}
    }

    @Test fun urlsRejectDevelopmentPathsCredentialsAndCallbackTokens() {
        assertEquals("https://auth.example.test",AuthUrls.projectOrigin("https://auth.example.test/"))
        listOf("http://auth.example.test","https://localhost","https://auth.example.test/auth/v1",
            "https://user:pass@auth.example.test","https://auth.example.test?apikey=secret").forEach {
            assertTrue(it,runCatching {AuthUrls.projectOrigin(it)}.isFailure)
        }
        assertEquals(redirect,AuthUrls.redirect(redirect))
        listOf("http://localhost:3000","dajho://auth/callback?token_hash=secret",
            "dajho://user:password@auth/callback","file://auth/callback").forEach {
            assertTrue(it,runCatching {AuthUrls.redirect(it)}.isFailure)
        }
    }
}
