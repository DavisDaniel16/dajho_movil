package com.example.dajho

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class RegisterActivity : AppCompatActivity() {

    private lateinit var etName: TextInputEditText
    private lateinit var etBusinessName: TextInputEditText
    private lateinit var etBusinessIdentificacion: TextInputEditText
    private lateinit var etEmail: TextInputEditText
    private lateinit var etPassword: TextInputEditText
    private lateinit var etConfirmPassword: TextInputEditText
    private lateinit var btnRegister: Button
    private lateinit var tvLoginRedirect: TextView
    private lateinit var progressBar: ProgressBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_register)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        etName = findViewById(R.id.etName)
        etName.filters = arrayOf(InputSanitizer.LettersOnlyInputFilter(40))
        etBusinessName = findViewById(R.id.etBusinessName)
        etBusinessIdentificacion = findViewById(R.id.etBusinessIdentificacion)
        etEmail = findViewById(R.id.etEmail)
        etPassword = findViewById(R.id.etPassword)
        etConfirmPassword = findViewById(R.id.etConfirmPassword)
        etPassword.isSaveEnabled=false
        etConfirmPassword.isSaveEnabled=false
        btnRegister = findViewById(R.id.btnRegister)
        tvLoginRedirect = findViewById(R.id.tvLoginRedirect)
        progressBar = findViewById(R.id.progressBar)

        val pbPasswordStrength = findViewById<ProgressBar>(R.id.pbPasswordStrength)
        val tvPasswordStrengthLabel = findViewById<TextView>(R.id.tvPasswordStrengthLabel)
        val tvPasswordStrengthHint = findViewById<TextView>(R.id.tvPasswordStrengthHint)

        etPassword.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                PasswordStrengthHelper.updateIndicator(
                    this@RegisterActivity,
                    s?.toString().orEmpty(),
                    pbPasswordStrength,
                    tvPasswordStrengthLabel,
                    tvPasswordStrengthHint
                )
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        btnRegister.setOnClickListener {
            if(!btnRegister.isEnabled) return@setOnClickListener
            val name = etName.text.toString().trim()
            val businessName = etBusinessName.text.toString().trim()
            val businessIdentificacion = etBusinessIdentificacion.text.toString().trim()
            val email = etEmail.text.toString().trim()
            val password = etPassword.text.toString()
            val confirmPassword = etConfirmPassword.text.toString()

            if (name.isEmpty() || businessName.isEmpty() || businessIdentificacion.isEmpty() || email.isEmpty() || password.isEmpty() || confirmPassword.isEmpty()) {
                AppFeedback.makeText(this, "Por favor completa todos los campos", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                return@setOnClickListener
            }

            if (!InputSanitizer.isValidName(name, maxLength = 40)) {
                AppFeedback.makeText(this, "El nombre solo debe contener letras (máximo 40 caracteres)", AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
                return@setOnClickListener
            }

            if (!InputSanitizer.isValidBusinessName(businessName, maxLength = 60)) {
                AppFeedback.makeText(this, "El nombre de negocio no es válido (máximo 60 caracteres)", AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
                return@setOnClickListener
            }

            if (!EcuadorIdentification.isValid(businessIdentificacion)) {
                AppFeedback.makeText(this, "Ingresa una cédula (10 dígitos) o RUC válido (13 dígitos)", AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
                return@setOnClickListener
            }

            if (password != confirmPassword) {
                AppFeedback.makeText(this, "Las contraseñas no coinciden", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                return@setOnClickListener
            }

            val strength = PasswordStrength.evaluate(password)
            if (password.length < 8) {
                AppFeedback.makeText(this, "La contraseña debe tener al menos 8 a 10 caracteres", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                return@setOnClickListener
            }

            if (!strength.isAcceptable) {
                AppFeedback.makeText(this, "Ingresa una contraseña más segura (combina mayúsculas, números o símbolos)", AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
                return@setOnClickListener
            }

            if(!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                etEmail.error="Ingresa un correo electrónico válido";return@setOnClickListener
            }
            progressBar.visibility = View.VISIBLE
            btnRegister.isEnabled = false
            etEmail.isEnabled=false

            lifecycleScope.launch {
                var flow:EmailOtpFlow?=null
                var handedOff=false
                try {
                    flow=EmailOtpSessions.create(applicationContext,email,EmailOtpPurpose.SIGNUP)
                    flow.register(password,
                        buildJsonObject {
                            put("nombre", name)
                            put("negocio_nombre", businessName)
                            put("negocio_identificacion", businessIdentificacion)
                            // Existing Supabase user metadata; this does not select a Brevo SMTP template.
                            put("template_id", 2)
                        })

                    progressBar.visibility = View.GONE
                    btnRegister.isEnabled = true

                    if(etEmail.text.toString().trim()!=email) throw kotlinx.coroutines.CancellationException("El correo cambió")
                    etPassword.text?.clear();etConfirmPassword.text?.clear()
                    startActivity(EmailOtpActivity.intent(this@RegisterActivity,flow))
                    handedOff=true
                } catch (e: Exception) {
                    e.rethrowCancellation()
                    logTechnicalFailure("RegisterActivity", "auth_signup_request", e)
                    progressBar.visibility = View.GONE
                    btnRegister.isEnabled = true
                    AppFeedback.makeText(this@RegisterActivity, (if(e is OtpFlowException) e.otpMessage() else e.userMessage("crear la cuenta")), AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
                } finally {
                    etEmail.isEnabled=true;btnRegister.isEnabled=true;progressBar.visibility=View.GONE
                    if(!handedOff) EmailOtpSessions.release(flow?.id)
                }
            }
        }

        tvLoginRedirect.setOnClickListener {
            finish()
        }
    }
}
