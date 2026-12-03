package com.example.dajho

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ProgressBar
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.gotrue.handleDeeplinks
import kotlinx.coroutines.launch

class ResetPasswordActivity : AppCompatActivity() {

    private lateinit var tilNewPassword: TextInputLayout
    private lateinit var etNewPassword: TextInputEditText
    private lateinit var tilConfirmPassword: TextInputLayout
    private lateinit var etConfirmPassword: TextInputEditText
    private lateinit var btnSavePassword: Button
    private lateinit var progressBar: ProgressBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_reset_password)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        tilNewPassword = findViewById(R.id.tilNewPassword)
        etNewPassword = findViewById(R.id.etNewPassword)
        tilConfirmPassword = findViewById(R.id.tilConfirmPassword)
        etConfirmPassword = findViewById(R.id.etConfirmPassword)
        btnSavePassword = findViewById(R.id.btnSavePassword)
        progressBar = findViewById(R.id.progressBar)

        val pbPasswordStrength = findViewById<ProgressBar>(R.id.pbPasswordStrength)
        val tvPasswordStrengthLabel = findViewById<android.widget.TextView>(R.id.tvPasswordStrengthLabel)
        val tvPasswordStrengthHint = findViewById<android.widget.TextView>(R.id.tvPasswordStrengthHint)

        etNewPassword.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                PasswordStrengthHelper.updateIndicator(
                    this@ResetPasswordActivity,
                    s?.toString().orEmpty(),
                    pbPasswordStrength,
                    tvPasswordStrengthLabel,
                    tvPasswordStrengthHint
                )
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        handleLink(intent)

        btnSavePassword.setOnClickListener {
            resetPassword()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLink(intent)
    }

    private fun handleLink(intent: Intent) {
        val uri = intent.data ?: return
        if (AuthRedirect.isTrusted(uri)) {
            val tokenHash = uri.getQueryParameter("token_hash")
            val type = uri.getQueryParameter("type")
            if (tokenHash != null && (type == "recovery" || type == null)) {
                lifecycleScope.launch {
                    try {
                        SupabaseModule.client.auth.verifyEmailOtp(
                            type = io.github.jan.supabase.gotrue.OtpType.Email.RECOVERY,
                            tokenHash = tokenHash
                        )
                    } catch (e: Exception) {
                        e.rethrowCancellation()
                        logTechnicalFailure("ResetPassword","auth_recovery_token_hash",e)
                        AppFeedback.makeText(
                            this@ResetPasswordActivity,
                            e.userMessage("verificar el enlace de recuperación"),
                            AppFeedback.LENGTH_LONG,
                            AppFeedback.Kind.ERROR
                        ).show()
                    }
                }
            } else {
                SupabaseModule.client.handleDeeplinks(intent)
            }
        }
    }

    private fun resetPassword() {
        tilNewPassword.error = null
        tilConfirmPassword.error = null

        val newPassword = etNewPassword.text.toString()
        val confirmPassword = etConfirmPassword.text.toString()

        if (newPassword.isEmpty()) {
            tilNewPassword.error = "Ingresa la nueva contraseña"
            return
        }

        val strength = PasswordStrength.evaluate(newPassword)
        if (newPassword.length < 8) {
            tilNewPassword.error = "La contraseña debe tener al menos 8 a 10 caracteres"
            return
        }

        if (!strength.isAcceptable) {
            tilNewPassword.error = "Ingresa una contraseña más segura (combina mayúsculas, números o símbolos)"
            return
        }

        if (confirmPassword != newPassword) {
            tilConfirmPassword.error = "Las contraseñas no coinciden"
            return
        }

        setLoading(true)

        lifecycleScope.launch {
            try {
                SupabaseModule.client.auth.updateUser {
                    password = newPassword
                }
                setLoading(false)

                AppFeedback.onNextScreen(LoginActivity::class.java, R.string.password_changed)
                val intent = Intent(this@ResetPasswordActivity, LoginActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
                }
                startActivity(intent)
                finish()
            } catch (e: Exception) {
                e.rethrowCancellation()
                logTechnicalFailure("ResetPassword","auth_password_update",e)
                setLoading(false)
                AppFeedback.makeText(
                    this@ResetPasswordActivity,
                    e.userMessage("restablecer la contraseña"),
                    AppFeedback.LENGTH_LONG,
                    AppFeedback.Kind.ERROR
                ).show()
            }
        }
    }

    private fun setLoading(loading: Boolean) {
        btnSavePassword.isEnabled = !loading
        etNewPassword.isEnabled = !loading
        etConfirmPassword.isEnabled = !loading
        progressBar.visibility = if (loading) View.VISIBLE else View.GONE
    }
}
