package com.example.dajho

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch

class EmailOtpActivity:AppCompatActivity() {
    private val model by lazy {ViewModelProvider(this)[EmailOtpViewModel::class.java]}
    private var navigated=false
    companion object {
        internal const val FLOW="email_otp_flow"
        internal const val EMAIL="email_otp_email"
        internal const val PURPOSE="email_otp_purpose"
        internal fun intent(context:Context,flow:EmailOtpFlow)=Intent(context,EmailOtpActivity::class.java).apply {
            putExtra(FLOW,flow.id);putExtra(EMAIL,flow.email);putExtra(PURPOSE,flow.purpose.name)
        }
        internal suspend fun openHistorical(activity:AppCompatActivity,uri:Uri) {
            val parsed=LegacyAuthLink.parse(uri) ?: throw OtpFlowException(OtpFailure.CONTEXT)
            val flow=EmailOtpSessions.create(activity,"",parsed.purpose)
            EmailOtpSessions.putLegacy(flow.id,uri)
            activity.startActivity(intent(activity,flow))
        }
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state);enableEdgeToEdge()
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        setContentView(R.layout.activity_email_otp)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) {view,insets ->
            val padding=insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(padding.left,padding.top,padding.right,padding.bottom);insets
        }
        val purpose=runCatching {EmailOtpPurpose.valueOf(intent.getStringExtra(PURPOSE).orEmpty())}.getOrNull()
        val title=findViewById<TextView>(R.id.otpTitle)
        ViewCompat.setAccessibilityHeading(title,true)
        val explanation=findViewById<TextView>(R.id.otpExplanation)
        title.setText(if(purpose==EmailOtpPurpose.RECOVERY) R.string.otp_recovery_title else R.string.otp_signup_title)
        explanation.setText(if(purpose==EmailOtpPurpose.RECOVERY) R.string.otp_recovery_hint else R.string.otp_signup_hint)
        val code=findViewById<OtpCodeEditText>(R.id.otpCode)
        val verify=findViewById<View>(R.id.otpVerify)
        val resend=findViewById<com.google.android.material.button.MaterialButton>(R.id.otpResend)
        verify.setOnClickListener {model.verify(code.text.toString());code.text?.clear()}
        code.setOnEditorActionListener {_,action,_ ->
            if(action==android.view.inputmethod.EditorInfo.IME_ACTION_DONE && verify.isEnabled) {verify.performClick();true} else false
        }
        resend.setOnClickListener {code.text?.clear();model.resend()}
        findViewById<View>(R.id.otpCorrectEmail).setOnClickListener {
            if(callingActivity==null && isTaskRoot) startActivity(Intent(this,LoginActivity::class.java).putExtra("force_password_login",true))
            finish()
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.state.collect {snapshot ->
                    verify.isEnabled=snapshot.ready && !snapshot.busy && snapshot.stage==EmailOtpStage.CODE && model.flow?.email?.isNotBlank()==true
                    resend.isEnabled=snapshot.ready && !snapshot.busy && snapshot.waitSeconds==0L && snapshot.stage==EmailOtpStage.CODE && model.flow?.email?.isNotBlank()==true
                    resend.text=if(snapshot.waitSeconds>0) getString(R.string.otp_resend_wait,snapshot.waitSeconds) else getString(R.string.otp_resend)
                    code.isEnabled=!snapshot.busy
                    findViewById<View>(R.id.otpProgress).visibility=if(snapshot.busy) View.VISIBLE else View.GONE
                    findViewById<TextView>(R.id.otpEmail).text=getString(R.string.otp_destination,snapshot.maskedEmail)
                    findViewById<TextView>(R.id.otpMessage).apply {
                        text=snapshot.error ?: snapshot.notice.orEmpty()
                        setTextColor(androidx.core.content.ContextCompat.getColor(context,if(snapshot.error!=null) R.color.error else R.color.text_secondary))
                    }
                    if(!navigated && snapshot.stage==EmailOtpStage.RECOVERY_VERIFIED && !snapshot.busy) {
                        navigated=true
                        startActivity(Intent(this@EmailOtpActivity,ResetPasswordActivity::class.java)
                            .putExtra(FLOW,model.transfer()))
                        finish()
                    } else if(!navigated && snapshot.stage==EmailOtpStage.SIGNUP_VERIFIED && !snapshot.busy) {
                        navigated=true
                        AppFeedback.onNextScreen(LoginActivity::class.java,R.string.otp_confirmed)
                        startActivity(Intent(this@EmailOtpActivity,LoginActivity::class.java).apply {
                            flags=Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            putExtra("force_password_login",true);putExtra("email",model.flow?.email)
                        });finish()
                    }
                }
            }
        }
        if(purpose!=null) model.attach(applicationContext,intent.getStringExtra(FLOW),intent.getStringExtra(EMAIL).orEmpty(),
            purpose,EmailOtpSessions.takeLegacy(intent.getStringExtra(FLOW)))
    }
}
