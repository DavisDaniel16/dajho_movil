package com.example.dajho

import android.app.Application
import android.content.Intent
import android.widget.Button
import com.google.android.material.textfield.TextInputEditText
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * No real Auth client, account or device is used. The production Activity must refuse
 * password changes until it owns a successfully verified recovery context.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RecoveryEntryGuardTest {
    @Test
    fun openingResetWithoutVerifiedRecoveryKeepsPasswordUpdateDisabled() {
        val controller = Robolectric.buildActivity(
            ResetPasswordActivity::class.java,
            Intent()
        )
        controller.get().setTheme(R.style.Theme_DAJHO)
        val activity = controller.setup().visible().get()
        try {
            val save = activity.findViewById<Button>(R.id.btnSavePassword)
            assertFalse("Opening the form alone must not authorize a password update", save.isEnabled)

            activity.findViewById<TextInputEditText>(R.id.etNewPassword).setText("Example-Pass-123!")
            activity.findViewById<TextInputEditText>(R.id.etConfirmPassword).setText("Example-Pass-123!")
            assertFalse("Valid fields cannot replace verification of the recovery OTP", save.isEnabled)
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
