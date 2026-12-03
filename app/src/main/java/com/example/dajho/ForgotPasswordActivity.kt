package com.example.dajho

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.launch

class ForgotPasswordActivity : AppCompatActivity() {

    private lateinit var layoutForm: View
    private lateinit var layoutSuccess: View
    private lateinit var tilEmail: TextInputLayout
    private lateinit var etEmail: TextInputEditText
    private lateinit var btnSend: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var tvSuccessSubtitle: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_forgot_password)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        layoutForm = findViewById(R.id.layoutForm)
        layoutSuccess = findViewById(R.id.layoutSuccess)
        tilEmail = findViewById(R.id.tilEmail)
        etEmail = findViewById(R.id.etEmail)
        btnSend = findViewById(R.id.btnSend)
        progressBar = findViewById(R.id.progressBar)
        tvSuccessSubtitle = findViewById(R.id.tvSuccessSubtitle)

        val prefilledEmail = intent.getStringExtra("email")
        if (!prefilledEmail.isNullOrBlank()) {
            etEmail.setText(prefilledEmail)
        }

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener {
            finish()
        }

        btnSend.setOnClickListener {
            sendRecoveryEmail()
        }

        findViewById<Button>(R.id.btnBackToLogin).setOnClickListener {
            finish()
        }

        findViewById<TextView>(R.id.tvResend).setOnClickListener {
            layoutSuccess.visibility = View.GONE
            layoutForm.visibility = View.VISIBLE
        }
    }

    private fun sendRecoveryEmail() {
        if(!btnSend.isEnabled) return
        tilEmail.error = null
        val email = etEmail.text.toString().trim()

        if (email.isEmpty()) {
            tilEmail.error = "Ingresa tu correo electrónico"
            return
        }

        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            tilEmail.error = "Ingresa un correo electrónico válido"
            return
        }

        setLoading(true)

        lifecycleScope.launch {
            var flow:EmailOtpFlow?=null
            var handedOff=false
            try {
                flow=EmailOtpSessions.create(applicationContext,email,EmailOtpPurpose.RECOVERY)
                flow.resend()
                if(etEmail.text.toString().trim()!=email) throw kotlinx.coroutines.CancellationException("El correo cambió")
                setLoading(false)

                startActivity(EmailOtpActivity.intent(this@ForgotPasswordActivity,flow))
                handedOff=true

                AppFeedback.makeText(
                    this@ForgotPasswordActivity,
                    getString(R.string.otp_recovery_code_notice),
                    AppFeedback.LENGTH_LONG,
                    AppFeedback.Kind.SUCCESS
                ).show()
            } catch (e: Exception) {
                e.rethrowCancellation()
                logTechnicalFailure("ForgotPassword", "auth_recovery_request", e)
                setLoading(false)
                AppFeedback.makeText(
                    this@ForgotPasswordActivity,
                    e.otpMessage(),
                    AppFeedback.LENGTH_LONG,
                    AppFeedback.Kind.ERROR
                ).show()
            } finally {
                setLoading(false)
                if(!handedOff) EmailOtpSessions.release(flow?.id)
            }
        }
    }

    private fun setLoading(loading: Boolean) {
        btnSend.isEnabled = !loading
        etEmail.isEnabled = !loading
        progressBar.visibility = if (loading) View.VISIBLE else View.GONE
    }
}
