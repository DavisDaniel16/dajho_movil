package com.example.dajho

import android.app.Application
import android.net.Uri
import io.github.jan.supabase.gotrue.SessionStatus
import io.github.jan.supabase.gotrue.user.UserInfo
import io.github.jan.supabase.gotrue.user.UserSession
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OtpIdentityCompatibilityTest {
    private fun emailUser(confirmed: Boolean): UserInfo = ScreenArgs.json.decodeFromString(
        if (confirmed)
            """{"id":"existing-account","aud":"authenticated","email":"person@example.test","email_confirmed_at":"2026-11-01T00:00:00Z"}"""
        else
            """{"id":"pending-account","aud":"authenticated","email":"person@example.test"}"""
    )

    private fun authenticated(user: UserInfo) = SessionStatus.Authenticated(
        UserSession(
            accessToken = "fixture-access",
            refreshToken = "fixture-refresh",
            expiresIn = 3600,
            tokenType = "bearer",
            user = user
        )
    )

    @Test
    fun unconfirmedEmailCannotAuthorizeCommerceFromLiveSessionOrOfflineSnapshot() = runBlocking {
        val pending = emailUser(false)
        val live = resolveLocalUser({ authenticated(pending) }) { error("Live session must not read storage") }
            ?.takeIf { it.commercialIdentityAllowed() }
        val offline = resolveLocalUser({ SessionStatus.NetworkError }) { pending }
            ?.takeIf { it.commercialIdentityAllowed() }
        assertNull(live)
        assertNull(offline)
    }

    @Test
    fun existingConfirmedEmailStillAuthorizesNormalPasswordSession() = runBlocking {
        val existing = emailUser(true)
        val current = resolveLocalUser({ authenticated(existing) }) { error("Unexpected storage read") }
            ?.takeIf { it.commercialIdentityAllowed() }
        assertEquals(existing.id, current?.id)
    }

    @Test
    fun confirmedEmailSnapshotRemainsUsableDuringTransportFailure() = runBlocking {
        val existing = emailUser(true)
        val offline = resolveLocalUser({ SessionStatus.NetworkError }) { existing }
            ?.takeIf { it.commercialIdentityAllowed() }
        assertEquals(existing.id, offline?.id)
    }

    @Test
    fun olderSnapshotWithoutEmailKeepsExistingCompatibility() = runBlocking {
        val existing = UserInfo(aud = "authenticated", id = "legacy-account")
        val offline = resolveLocalUser({ SessionStatus.NetworkError }) { existing }
            ?.takeIf { it.commercialIdentityAllowed() }
        assertEquals(existing.id, offline?.id)
    }

    @Test fun recoverySessionsNeverAuthorizeCommerceLiveOrOffline()=runBlocking {
        val recovery=authenticated(emailUser(true)).session.copy(type="recovery")
        assertNull(resolveCommercialUser({SessionStatus.Authenticated(recovery)}) {error("Unexpected storage read")})
        assertNull(resolveCommercialUser({SessionStatus.NetworkError}) {recovery})
        val normal=recovery.copy(type="")
        assertEquals(normal.user?.id,resolveCommercialUser({SessionStatus.NetworkError}) {normal}?.id)
    }
    @Test fun aRecoverySessionPublishedDuringStorageReadDoesNotAuthorizeCommerce()=runBlocking {
        val normal=authenticated(emailUser(true)).session
        var state:SessionStatus=SessionStatus.NetworkError
        val user=resolveCommercialUser({state}) {
            state=SessionStatus.Authenticated(normal.copy(type="recovery"))
            normal
        }
        assertNull(user)
    }
    @Test fun genericOrPhoneConfirmationDoesNotConfirmAnEmailAddress() {
        val user=ScreenArgs.json.decodeFromString<UserInfo>(
            """{"id":"phone-account","aud":"authenticated","email":"pending@example.test","confirmed_at":"2026-11-01T00:00:00Z","phone_confirmed_at":"2026-11-01T00:00:00Z"}""")
        assertFalse(user.commercialIdentityAllowed())
    }

    @Test
    fun displayedEmailIsMaskedAndMalformedValueDoesNotLeakTheInput() {
        assertEquals("p•••@e•••.test", maskEmail("person@example.test"))
        assertEquals("•••", maskEmail("private-invalid-address"))
        assertFalse(maskEmail("person@example.test").contains("person"))
        assertFalse(maskEmail("person@example.test").contains("example"))
    }

    @Test
    fun bothHistoricalCallbacksSupportSignupAndRecoveryHashLinks() {
        for (callback in listOf("dajho://confirm", "dajho://auth/callback")) {
            for ((type, purpose) in listOf("signup" to EmailOtpPurpose.SIGNUP, "recovery" to EmailOtpPurpose.RECOVERY)) {
                val parsed = LegacyAuthLink.parse(Uri.parse("$callback?type=$type&token_hash=fixture-hash"))
                assertNotNull(parsed)
                assertEquals(purpose, parsed!!.purpose)
                assertEquals("fixture-hash", parsed.hash)
                assertNull(parsed.access)
                assertNull(parsed.refresh)
            }
        }
    }

    @Test
    fun bothHistoricalCallbacksParseImplicitSessionsWithoutAuthorizingThemLocally() {
        for (callback in listOf("dajho://confirm", "dajho://auth/callback")) {
            for ((type, purpose) in listOf("signup" to EmailOtpPurpose.SIGNUP, "recovery" to EmailOtpPurpose.RECOVERY)) {
                val parsed = LegacyAuthLink.parse(
                    Uri.parse("$callback#type=$type&access_token=fixture-access&refresh_token=fixture-refresh")
                )
                assertEquals(purpose, parsed?.purpose)
                assertEquals("fixture-access", parsed?.access)
                assertEquals("fixture-refresh", parsed?.refresh)
                assertNull(parsed?.hash)
            }
        }
    }

    @Test
    fun historicalParserRejectsForeignAuthorityUserInfoPortAndUnrelatedPurpose() {
        val links = listOf(
            "dajho://foreign/callback?type=recovery&token_hash=fixture-hash",
            "https://auth/callback?type=recovery&token_hash=fixture-hash",
            "dajho://user@auth/callback?type=recovery&token_hash=fixture-hash",
            "dajho://auth:443/callback?type=recovery&token_hash=fixture-hash",
            "dajho://auth:invalid/callback?type=recovery&token_hash=fixture-hash",
            "dajho://confirm:443?type=signup&token_hash=fixture-hash",
            "dajho://confirm/other?type=signup&token_hash=fixture-hash",
            "dajho://auth/callback?type=magiclink&token_hash=fixture-hash",
            "dajho://auth/callback?type=invite&token_hash=fixture-hash",
            "dajho://auth/callback?token_hash=fixture-hash",
            "dajho://auth/callback?type=signup&token_hash=fixture-hash#type=recovery"
        )
        links.forEach { assertNull(it, LegacyAuthLink.parse(Uri.parse(it))) }
    }

    @Test
    fun duplicatePurposeParametersAreAmbiguousAndCannotChooseTheFirstValue() {
        val links = listOf(
            "dajho://auth/callback?type=signup&type=recovery&token_hash=fixture-hash",
            "dajho://auth/callback?type=signup&token_hash=one&token_hash=two",
            "dajho://auth/callback?type=signup&token_hash=one#access_token=two&refresh_token=three",
            "dajho://confirm#type=recovery&type=signup&access_token=fixture-access&refresh_token=fixture-refresh"
        )
        links.forEach { assertNull(it, LegacyAuthLink.parse(Uri.parse(it))) }
    }
}
