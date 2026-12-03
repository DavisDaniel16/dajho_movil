package com.example.dajho

import android.app.Application
import android.net.Uri
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class AuthRedirectContractTest {
    @Test fun configuredCallbackMatchesManifestPath() {
        assertTrue(AuthRedirect.isTrusted(Uri.parse(BuildConfig.AUTH_REDIRECT_URL+"?token_hash=opaque&type=signup")))
        assertFalse(AuthRedirect.isTrusted(Uri.parse("dajho://auth")))
        assertFalse(AuthRedirect.isTrusted(Uri.parse("dajho://auth/other")))
        assertFalse(AuthRedirect.isTrusted(Uri.parse("https://auth/callback")))
    }
    @Test fun callbackDoesNotAcceptAuthorityCredentialsOrUnexpectedPort() {
        assertFalse(AuthRedirect.isTrusted(Uri.parse("dajho://user:password@auth/callback")))
        assertFalse(AuthRedirect.isTrusted(Uri.parse("dajho://auth:123/callback")))
    }
}
