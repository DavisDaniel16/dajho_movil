package com.example.dajho

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.launch

class ResetPasswordActivity:AppCompatActivity() {
    private val model by lazy {ViewModelProvider(this)[EmailOtpViewModel::class.java]}
    private lateinit var newPassword:TextInputEditText
    private lateinit var confirmation:TextInputEditText
    private lateinit var save:Button
    private var navigated=false
    override fun onCreate(state:Bundle?) {
        super.onCreate(state);enableEdgeToEdge()
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        setContentView(R.layout.activity_reset_password)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) {view,insets ->
            val padding=insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(padding.left,padding.top,padding.right,padding.bottom);insets
        }
        newPassword=findViewById(R.id.etNewPassword)
        confirmation=findViewById(R.id.etConfirmPassword)
        newPassword.isSaveEnabled=false;confirmation.isSaveEnabled=false
        save=findViewById(R.id.btnSavePassword)
        save.isEnabled=false
        newPassword.addTextChangedListener(object:android.text.TextWatcher {
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) {
                PasswordStrengthHelper.updateIndicator(this@ResetPasswordActivity,s?.toString().orEmpty(),
                    findViewById(R.id.pbPasswordStrength),findViewById(R.id.tvPasswordStrengthLabel),
                    findViewById(R.id.tvPasswordStrengthHint))
            }
            override fun afterTextChanged(s:android.text.Editable?) {}
        })
        save.setOnClickListener {resetPassword()}
        findViewById<View>(R.id.btnRecoveryAgain).setOnClickListener {
            startActivity(Intent(this,ForgotPasswordActivity::class.java));finish()
        }
        val legacy=intent.data
        intent.data=null
        if(legacy!=null) {
            lifecycleScope.launch {
                try {EmailOtpActivity.openHistorical(this@ResetPasswordActivity,legacy);finish()}
                catch(error:Exception) {
                    error.rethrowCancellation();logTechnicalFailure("ResetPassword","historical_recovery_link",error)
                    findViewById<TextView>(R.id.tvSubtitle).text=error.otpMessage()
                }
            }
        } else {
            model.attach(applicationContext,intent.getStringExtra(EmailOtpActivity.FLOW),"",EmailOtpPurpose.RECOVERY,resetOnly=true)
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.state.collect {snapshot ->
                    val allowed=model.flow?.canUpdatePassword()==true
                    save.isEnabled=allowed && !snapshot.busy
                    newPassword.isEnabled=allowed && !snapshot.busy
                    confirmation.isEnabled=allowed && !snapshot.busy
                    findViewById<ProgressBar>(R.id.progressBar).visibility=if(snapshot.busy) View.VISIBLE else View.GONE
                    findViewById<View>(R.id.btnRecoveryAgain).visibility=if(!allowed && !snapshot.busy) View.VISIBLE else View.GONE
                    if(snapshot.error!=null || !allowed && !snapshot.busy && snapshot.stage!=EmailOtpStage.COMPLETE) {
                        findViewById<TextView>(R.id.tvSubtitle).text=snapshot.error ?: getString(R.string.otp_recovery_required)
                    }
                    if(snapshot.stage==EmailOtpStage.COMPLETE && !snapshot.busy && !navigated) {
                        navigated=true
                        AppFeedback.onNextScreen(LoginActivity::class.java,
                            if(snapshot.revoked) R.string.otp_password_changed else R.string.otp_revoke_notice)
                        startActivity(Intent(this@ResetPasswordActivity,LoginActivity::class.java).apply {
                            flags=Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            putExtra("force_password_login",true);putExtra("email",model.flow?.email)
                        });finish()
                    }
                }
            }
        }
    }
    private fun resetPassword() {
        if(!save.isEnabled || model.flow?.canUpdatePassword()!=true) return
        val first=findViewById<TextInputLayout>(R.id.tilNewPassword)
        val second=findViewById<TextInputLayout>(R.id.tilConfirmPassword)
        first.error=null;second.error=null
        val password=newPassword.text.toString()
        when {
            password.isEmpty() ->first.error="Ingresa la nueva contraseña"
            password.length<8 ->first.error="La contraseña debe tener al menos 8 caracteres"
            !PasswordStrength.evaluate(password).isAcceptable ->first.error="Ingresa una contraseña más segura (combina mayúsculas, números o símbolos)"
            confirmation.text.toString()!=password ->second.error="Las contraseñas no coinciden"
            else -> {model.updatePassword(password);newPassword.text?.clear();confirmation.text?.clear()}
        }
    }
}
