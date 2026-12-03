package com.example.dajho

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.textfield.TextInputEditText
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.gotrue.providers.builtin.Email
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class LoginActivity : AppCompatActivity() {

    private lateinit var etEmail: TextInputEditText
    private lateinit var etPassword: TextInputEditText
    private lateinit var btnLogin: Button
    private lateinit var tvRegister: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_login)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        etEmail = findViewById(R.id.etEmail)
        etPassword = findViewById(R.id.etPassword)
        etPassword.isSaveEnabled=false
        intent.getStringExtra("email")?.let(etEmail::setText)
        btnLogin = findViewById(R.id.btnLogin)
        tvRegister = findViewById(R.id.tvRegister)

        findViewById<TextView>(R.id.tvForgotPassword).setOnClickListener {
            val intent = Intent(this, ForgotPasswordActivity::class.java).apply {
                putExtra("email", etEmail.text.toString().trim())
            }
            startActivity(intent)
        }
        val openedAuthLink=intent.data!=null
        handleAuthLink(intent)
        if (!openedAuthLink && !intent.getBooleanExtra("force_password_login",false)) lifecycleScope.launch {
            if (SessionAccess.localUser() != null) {
                startActivity(Intent(this@LoginActivity, HomeActivity::class.java)); finish()
            }
        }

        btnLogin.setOnClickListener {
            if(!btnLogin.isEnabled) return@setOnClickListener
            val email = etEmail.text.toString().trim()
            val password = etPassword.text.toString()

            if (email.isEmpty() || password.isEmpty()) {
                AppFeedback.makeText(this, "Por favor completa todos los campos", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                return@setOnClickListener
            }

            btnLogin.isEnabled = false

            lifecycleScope.launch {
                try {
                    retryLoginOnNetworkFailure {
                        SupabaseModule.client.auth.signInWith(Email) {
                            this.email = email
                            this.password = password
                        }
                    }

                    val currentUser = SupabaseModule.client.auth.currentUserOrNull()
                    if(currentUser==null || !currentUser.email.equals(email,ignoreCase=true) || currentUser.emailConfirmedAt==null) {
                        throw OtpFlowException(OtpFailure.CONFIGURATION)
                    }
                    // 1. Verificar si ya tiene negocio en negocio_usuario
                    val negocioUsuario = BusinessSession.current()

                    // 2. Si NO tiene negocio, crearlo usando los metadatos del registro
                    val profile = runCatching {
                        SupabaseModule.client.from("perfil").select {
                            filter { eq("id", currentUser.id) }
                        }.decodeSingleOrNull<UsuarioPerfilDto>()
                    }.getOrNull()

                    if (negocioUsuario == null && profile?.es_administrador != true) {
                        val metadata = currentUser.userMetadata
                        val negocioNombre = metadata?.get("negocio_nombre")?.toString()?.replace("\"", "")
                        val negocioIdentificacion = metadata?.get("negocio_identificacion")?.toString()?.replace("\"", "")

                        if (!negocioNombre.isNullOrBlank() && !negocioIdentificacion.isNullOrBlank()) {
                            runCatching {
                                SupabaseModule.client.postgrest.rpc(
                                    "crear_negocio",
                                    buildJsonObject {
                                        put("p_nombre", negocioNombre)
                                        put("p_identificacion", negocioIdentificacion)
                                        put("p_direccion", "Sin dirección")
                                    }
                                )
                            }
                        }
                    }

                    btnLogin.isEnabled = true

                    SupabaseModule.client.auth.currentUserOrNull()?.id?.let(AppSessionLock::onLogin)
                    AppFeedback.onNextScreen(HomeActivity::class.java, R.string.feedback_welcome)
                    val intent = Intent(this@LoginActivity, HomeActivity::class.java)
                    startActivity(intent)
                    finish()
                } catch (e: Exception) {
                    e.rethrowCancellation()
                    logTechnicalFailure("LoginActivity", "auth_signin_request", e)
                    btnLogin.isEnabled = true
                    if(e.causeChain().filterIsInstance<io.github.jan.supabase.exceptions.RestException>().any {it.error=="email_not_confirmed"}) {
                        com.google.android.material.dialog.MaterialAlertDialogBuilder(this@LoginActivity)
                            .setTitle(R.string.otp_signup_title)
                            .setMessage("Confirma el correo con el código recibido. Puedes continuar la verificación o solicitar un código nuevo.")
                            .setPositiveButton("Continuar verificación") {_,_ ->lifecycleScope.launch {
                                try {
                                    val flow=EmailOtpSessions.create(applicationContext,email,EmailOtpPurpose.SIGNUP)
                                    startActivity(EmailOtpActivity.intent(this@LoginActivity,flow))
                                } catch(error:Exception) {error.rethrowCancellation();logTechnicalFailure("LoginActivity","resume_signup",error)}
                            }}.setNegativeButton("Volver",null).show()
                    } else AppFeedback.makeText(this@LoginActivity, if(e is OtpFlowException) e.otpMessage() else e.userMessage("iniciar sesión"), AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
                }
            }
        }

        tvRegister.setOnClickListener {
            val intent = Intent(this, RegisterActivity::class.java)
            startActivity(intent)
        }
    }

    override fun onResume() {
        super.onResume()
        window.decorView.post { AppFeedback.showPending(this) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra("email")?.let(etEmail::setText)
        handleAuthLink(intent)
    }

    private fun handleAuthLink(link: Intent) {
        val uri = link.data ?: return
        link.data=null
        if (!AuthRedirect.isTrusted(uri)) return
        lifecycleScope.launch {
            try { EmailOtpActivity.openHistorical(this@LoginActivity,uri) }
            catch(error:Exception) {
                error.rethrowCancellation();logTechnicalFailure("LoginActivity","historical_auth_link",error)
                AppFeedback.makeText(this@LoginActivity,error.otpMessage(),AppFeedback.LENGTH_LONG,AppFeedback.Kind.ERROR).show()
            }
        }
    }
}
