package com.example.dajho

import android.app.Application
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.gotrue.*
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import io.ktor.http.content.TextContent
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class EmailOtpFlowTest {
    private val email="person@example.test"
    private val session="""{"access_token":"test-access","refresh_token":"test-refresh","expires_in":3600,"token_type":"bearer","user":{"id":"user-1","aud":"authenticated","email":"person@example.test","email_confirmed_at":"2026-11-01T00:00:00Z"}}"""
    private fun client(handler:suspend MockRequestHandleScope.(io.ktor.client.request.HttpRequestData)->io.ktor.client.request.HttpResponseData)=
        createEmailOtpClient("https://auth.example.test","test-key",MockEngine(handler))
    private fun body(r:io.ktor.client.request.HttpRequestData)=Json.parseToJsonElement((r.body as TextContent).text).jsonObject
    private fun MockRequestHandleScope.ok(raw:String=session)=respond(raw,HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))

    @Test fun signupStaysPendingAndDoesNotCreateASession()=runBlocking {
        val c=client {r ->
            assertEquals("/auth/v1/signup",r.url.encodedPath)
            assertEquals("password",body(r)["password"]!!.jsonPrimitive.content)
            ok("""{"id":"user-1","aud":"authenticated","email":"person@example.test"}""")
        }
        try {
            val flow=EmailOtpFlow(c,email,EmailOtpPurpose.SIGNUP)
            assertTrue(flow.register("password",buildJsonObject {}))
            assertEquals(EmailOtpStage.CODE,flow.stage.value)
            assertNull(c.auth.currentSessionOrNull())
            assertTrue(flow.secondsUntilResend()>0)
        } finally {c.close()}
    }
    @Test fun signupVerificationUsesSignupPurposeAndRequiresPasswordLoginAfterward()=runBlocking {
        val c=client {r ->
            assertEquals("/auth/v1/verify",r.url.encodedPath)
            assertEquals("signup",body(r)["type"]!!.jsonPrimitive.content)
            assertEquals(email,body(r)["email"]!!.jsonPrimitive.content)
            ok()
        }
        try {
            val flow=EmailOtpFlow(c,email,EmailOtpPurpose.SIGNUP)
            assertTrue(flow.verify("123456"))
            assertEquals(EmailOtpStage.SIGNUP_VERIFIED,flow.stage.value)
            assertNull(c.auth.currentSessionOrNull())
            assertFalse(flow.canUpdatePassword())
        } finally {c.close()}
    }
    @Test fun recoveryAuthorizesOnlyItsSessionAndRevokesItAfterUpdate()=runBlocking {
        val paths=mutableListOf<String>()
        val c=client {r ->
            paths+=r.url.encodedPath
            when(r.url.encodedPath) {
                "/auth/v1/verify" -> {assertEquals("recovery",body(r)["type"]!!.jsonPrimitive.content);ok()}
                "/auth/v1/user" -> {
                    assertEquals(HttpMethod.Put,r.method)
                    assertEquals("Bearer test-access",r.headers[HttpHeaders.Authorization])
                    assertEquals("Updated-Pass-123!",body(r)["password"]!!.jsonPrimitive.content)
                    ok("""{"id":"user-1","aud":"authenticated","email":"person@example.test"}""")
                }
                "/auth/v1/logout" -> {assertEquals("global",r.url.parameters["scope"]);ok("{}")}
                else ->error("Unexpected request")
            }
        }
        try {
            val flow=EmailOtpFlow(c,email,EmailOtpPurpose.RECOVERY)
            flow.verify("123456")
            assertTrue(flow.canUpdatePassword())
            assertTrue(flow.updatePassword("Updated-Pass-123!"))
            assertEquals(EmailOtpStage.COMPLETE,flow.stage.value)
            assertNull(c.auth.currentSessionOrNull())
            assertEquals(listOf("/auth/v1/verify","/auth/v1/user","/auth/v1/logout"),paths)
        } finally {c.close()}
    }
    @Test fun recoveryCannotUpdateWithoutOtpOrWithSignupPurpose()=runBlocking {
        var calls=0
        val c=client {calls++;ok()}
        try {
            for(purpose in EmailOtpPurpose.entries) {
                val f=EmailOtpFlow(c,email,purpose)
                assertTrue(runCatching {f.updatePassword("Updated-Pass-123!")}.isFailure)
            }
            assertEquals(0,calls)
        } finally {c.close()}
    }
    @Test fun incorrectExpiredReusedAndWrongPurposeResponsesNeverGrantRecovery()=runBlocking {
        for(purpose in EmailOtpPurpose.entries) for(code in listOf("otp_expired","otp_disabled","invalid_credentials")) {
            val c=client {r ->
                assertEquals(purpose.apiType.type,body(r)["type"]!!.jsonPrimitive.content)
                respond("""{"error_code":"$code","msg":"private code details"}""",
                    HttpStatusCode.Forbidden,headersOf(HttpHeaders.ContentType,"application/json"))
            }
            try {
                val f=EmailOtpFlow(c,email,purpose)
                val error=runCatching {f.verify("123456")}.exceptionOrNull()!!
                assertFalse(f.canUpdatePassword())
                assertNull(c.auth.currentSessionOrNull())
                assertFalse(error.otpMessage().contains("private"))
            } finally {c.close()}
        }
    }
    @Test fun malformedCodeDoesNotReachServerAndLongerConfiguredCodesAreAccepted()=runBlocking {
        var calls=0
        val c=client {r ->calls++;assertEquals("12345678",body(r)["token"]!!.jsonPrimitive.content);ok()}
        try {
            val f=EmailOtpFlow(c,email,EmailOtpPurpose.SIGNUP)
            for(code in listOf("","12","abcdef","12345678901")) assertTrue(runCatching {f.verify(code)}.isFailure)
            assertEquals(0,calls)
            assertTrue(f.verify("12345678"))
        } finally {c.close()}
    }
    @Test fun resendUsesSignupEndpointAndCooldownPreventsConcurrentMailRequests()=runBlocking {
        var time=0L;var count=0
        val c=client {r ->count++;assertEquals("/auth/v1/resend",r.url.encodedPath);assertEquals("signup",body(r)["type"]!!.jsonPrimitive.content);ok("{}")}
        try {
            val f=EmailOtpFlow(c,email,EmailOtpPurpose.SIGNUP,nowMs={time})
            assertTrue(f.resend())
            assertTrue(runCatching {f.resend()}.isFailure)
            time=60_000
            assertTrue(f.resend());assertEquals(2,count)
        } finally {c.close()}
    }
    @Test fun recoveryResendUsesRecoverAnd429RetainsTheWait()=runBlocking {
        val c=client {r ->
            assertEquals("/auth/v1/recover",r.url.encodedPath)
            respond("""{"error_code":"over_email_send_rate_limit","msg":"private"}""",HttpStatusCode.TooManyRequests,headersOf(HttpHeaders.ContentType,"application/json"))
        }
        try {
            val f=EmailOtpFlow(c,email,EmailOtpPurpose.RECOVERY)
            val error=runCatching {f.resend()}.exceptionOrNull()!!
            assertTrue(error.otpMessage().contains("Espera"))
            assertTrue(f.secondsUntilResend()>0)
        } finally {c.close()}
    }
    @Test fun offlineAndChangedIdentityNeverSendOrPublishAuthorization()=runBlocking {
        var online=false;var scope="account-a";var count=0
        val c=client {count++;scope="account-b";ok()}
        try {
            val f=EmailOtpFlow(c,email,EmailOtpPurpose.RECOVERY,currentScope={scope},online={online})
            assertTrue(runCatching {f.verify("123456")}.isFailure);assertEquals(0,count)
            online=true
            assertTrue(runCatching {f.verify("123456")}.isFailure)
            assertFalse(f.canUpdatePassword());assertNull(c.auth.currentSessionOrNull())
        } finally {c.close()}
    }
    @Test fun cancelledEmailFlowDiscardsLateResponseAndDoubleTapSendsOnlyOnce()=runBlocking {
        val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>();var count=0
        val c=client {count++;entered.complete(Unit);release.await();ok()}
        try {
            val f=EmailOtpFlow(c,email,EmailOtpPurpose.RECOVERY)
            val first=async {runCatching {f.verify("123456")}}
            entered.await()
            assertFalse(f.verify("123456"))
            f.cancel();release.complete(Unit)
            assertTrue(first.await().isFailure)
            assertEquals(1,count);assertFalse(f.canUpdatePassword());assertNull(c.auth.currentSessionOrNull())
        } finally {c.close()}
    }
    @Test fun mismatchedEmailNeverAuthorizesPasswordUpdate()=runBlocking {
        val c=client {ok(session.replace(email,"other@example.test"))}
        try {
            val f=EmailOtpFlow(c,email,EmailOtpPurpose.RECOVERY)
            assertTrue(runCatching {f.verify("123456")}.isFailure)
            assertFalse(f.canUpdatePassword())
        } finally {c.close()}
    }
    @Test fun disabledServerConfirmationIsRejectedRatherThanPublishingAnAutomaticSession()=runBlocking {
        val c=client {ok()}
        try {
            val f=EmailOtpFlow(c,email,EmailOtpPurpose.SIGNUP)
            val error=runCatching {f.register("password",buildJsonObject {})}.exceptionOrNull()
            assertTrue(error is OtpFlowException)
            assertEquals(OtpFailure.CONFIGURATION,(error as OtpFlowException).failure)
            assertNull(c.auth.currentSessionOrNull())
        } finally {c.close()}
    }
    @Test fun recoverySessionIsNotPersistedAndDoesNotReplaceAnExistingAccount()=runBlocking {
        val commercial=client {error("Existing account must not send requests")}
        val recovery=client {ok()}
        try {
            val existing=ScreenArgs.json.decodeFromString<io.github.jan.supabase.gotrue.user.UserSession>(
                session.replace("user-1","existing-owner").replace(email,"owner@example.test"))
            commercial.auth.importSession(existing,autoRefresh=false)
            val f=EmailOtpFlow(recovery,email,EmailOtpPurpose.RECOVERY)
            f.verify("123456")
            assertNull(recovery.auth.sessionManager.loadSession())
            assertEquals("existing-owner",commercial.auth.currentUserOrNull()?.id)
            assertEquals(io.github.jan.supabase.logging.LogLevel.NONE,io.github.jan.supabase.SupabaseClient.DEFAULT_LOG_LEVEL)
        } finally {commercial.close();recovery.close()}
    }
    @Test fun serverVerifiedHistoricalRecoveryHashGrantsOnlyAnIsolatedRecovery()=runBlocking {
        val c=client {r ->
            assertEquals("recovery",body(r)["type"]!!.jsonPrimitive.content)
            assertEquals("historical-hash",body(r)["token_hash"]!!.jsonPrimitive.content)
            assertNull(body(r)["token"]);ok()
        }
        try {
            val f=EmailOtpFlow(c,"",EmailOtpPurpose.RECOVERY)
            assertTrue(f.verifyHistoricalHash("historical-hash"));assertTrue(f.canUpdatePassword())
            assertEquals(email,f.email)
        } finally {c.close()}
    }
    @Test fun historicalFragmentWithRecoveryLabelCannotAuthorizeAResetWithoutFreshOtp()=runBlocking {
        val c=client {r ->
            assertEquals("/auth/v1/user",r.url.encodedPath)
            assertEquals(HttpMethod.Get,r.method)
            ok("""{"id":"user-1","aud":"authenticated","email":"person@example.test","email_confirmed_at":"2026-11-01T00:00:00Z"}""")
        }
        try {
            val f=EmailOtpFlow(c,"",EmailOtpPurpose.RECOVERY)
            assertTrue(f.inspectHistoricalSession("old-access","old-refresh"))
            assertEquals(EmailOtpStage.CODE,f.stage.value);assertFalse(f.canUpdatePassword())
            assertNull(c.auth.currentSessionOrNull());assertEquals(email,f.email)
        } finally {c.close()}
    }
    @Test fun expiredLocalRecoveryContextCannotUpdatePassword()=runBlocking {
        var time=0L;var calls=0
        val c=client {calls++;ok()}
        try {
            val f=EmailOtpFlow(c,email,EmailOtpPurpose.RECOVERY,nowMs={time})
            f.verify("123456");time=600_001
            assertFalse(f.canUpdatePassword())
            assertTrue(runCatching {f.updatePassword("Updated-Pass-123!")}.isFailure)
            assertEquals(1,calls)
        } finally {c.close()}
    }
    @Test fun revocationFailureDoesNotRepeatAnAlreadyConfirmedPasswordUpdate()=runBlocking {
        var updates=0
        val c=client {r ->
            when(r.url.encodedPath) {
                "/auth/v1/verify" ->ok()
                "/auth/v1/user" -> {updates++;ok("""{"id":"user-1","aud":"authenticated","email":"person@example.test"}""")}
                else ->respond("{}",HttpStatusCode.InternalServerError,headersOf(HttpHeaders.ContentType,"application/json"))
            }
        }
        try {
            val f=EmailOtpFlow(c,email,EmailOtpPurpose.RECOVERY);f.verify("123456")
            assertFalse(f.updatePassword("Updated-Pass-123!"))
            assertEquals(EmailOtpStage.COMPLETE,f.stage.value)
            assertTrue(runCatching {f.updatePassword("Updated-Pass-123!")}.isFailure)
            assertEquals(1,updates);assertNull(c.auth.currentSessionOrNull())
        } finally {c.close()}
    }
    @Test fun aConsumedChallengeCannotBeVerifiedAgainInTheSameFlow()=runBlocking {
        var count=0
        val c=client {count++;ok()}
        try {
            val f=EmailOtpFlow(c,email,EmailOtpPurpose.SIGNUP)
            assertTrue(f.verify("123456"))
            assertTrue(runCatching {f.verify("123456")}.isFailure)
            assertEquals(1,count)
        } finally {c.close()}
    }
    @Test fun sensitiveOtpNeverAppearsInDiagnosticSummary()=runBlocking {
        val c=client {respond("""{"error_code":"otp_expired","msg":"123456 password test-refresh"}""",
            HttpStatusCode.Forbidden,headersOf(HttpHeaders.ContentType,"application/json"))}
        try {
            val e=runCatching {EmailOtpFlow(c,email,EmailOtpPurpose.RECOVERY).verify("123456")}.exceptionOrNull()!!
            assertFalse(e.technicalSummary().contains("123456"))
            assertFalse(e.technicalSummary().contains("test-refresh"))
            assertFalse(e.otpMessage().contains("password"))
        } finally {c.close()}
    }
}
