package com.example.dajho

import android.app.Application
import android.os.Bundle
import android.os.Looper
import android.view.View
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class,qualifiers="w360dp-h800dp")
class EmailOtpScreenTest {
    @Test fun numericCodeSupportsFullPasteWithoutSavingSensitiveTextAcrossRecreation() {
        val context=RuntimeEnvironment.getApplication()
        val client=createEmailOtpClient("https://auth.example.test","test-key",MockEngine {error("No request expected")})
        val flow=EmailOtpFlow(client,"person@example.test",EmailOtpPurpose.SIGNUP)
        EmailOtpSessions.retain(flow)
        val controller=Robolectric.buildActivity(EmailOtpActivity::class.java,EmailOtpActivity.intent(context,flow))
        controller.get().setTheme(R.style.Theme_DAJHO)
        var activity=controller.setup().visible().get()
        try {
            shadowOf(Looper.getMainLooper()).idle()
            val code=activity.findViewById<OtpCodeEditText>(R.id.otpCode)
            assertFalse(code.isSaveEnabled)
            assertTrue(code.inputType and android.text.InputType.TYPE_CLASS_NUMBER!=0)
            code.setText("12345678")
            assertEquals("12345678",code.text.toString())
            controller.recreate();activity=controller.get()
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals("",activity.findViewById<OtpCodeEditText>(R.id.otpCode).text.toString())
            val displayed=activity.findViewById<android.widget.TextView>(R.id.otpEmail).text.toString()
            assertFalse(displayed.contains("person"));assertFalse(displayed.contains("example"))
            assertTrue(activity.findViewById<View>(R.id.otpVerify).isEnabled)
        } finally {
            controller.pause().stop().destroy()
            EmailOtpSessions.release(flow.id)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
    @Test fun cooldownSurvivesActivityRecreationAndPreventsResending()=runBlocking {
        var calls=0
        val context=RuntimeEnvironment.getApplication()
        val client=createEmailOtpClient("https://auth.example.test","test-key",MockEngine {
            calls++;respond("{}",HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
        })
        val flow=EmailOtpFlow(client,"person@example.test",EmailOtpPurpose.RECOVERY)
        flow.resend();EmailOtpSessions.retain(flow)
        val controller=Robolectric.buildActivity(EmailOtpActivity::class.java,EmailOtpActivity.intent(context,flow))
        controller.get().setTheme(R.style.Theme_DAJHO)
        val activity=controller.setup().visible().get()
        try {
            shadowOf(Looper.getMainLooper()).idle()
            assertFalse(activity.findViewById<View>(R.id.otpResend).isEnabled)
            controller.recreate();shadowOf(Looper.getMainLooper()).idle()
            assertFalse(controller.get().findViewById<View>(R.id.otpResend).isEnabled)
            assertEquals(1,calls)
        } finally {
            controller.pause().stop().destroy();EmailOtpSessions.release(flow.id)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}
