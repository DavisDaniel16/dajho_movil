package com.example.dajho

import android.content.Context
import android.graphics.Color
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView

enum class PasswordStrength(
    val colorHex: String,
    val progress: Int,
    val isAcceptable: Boolean
) {
    EMPTY("#CBD5E1", 0, false),
    REGULAR("#EF4444", 33, false),
    NORMAL("#F59E0B", 66, true),
    SEGURA("#10B981", 100, true);

    fun label(context: Context): String = when (this) {
        REGULAR -> context.getString(R.string.password_strength_regular)
        NORMAL -> context.getString(R.string.password_strength_normal)
        SEGURA -> context.getString(R.string.password_strength_segura)
        EMPTY -> ""
    }

    companion object {
        fun evaluate(password: String): PasswordStrength {
            if (password.isEmpty()) return EMPTY
            val length = password.length
            val hasLower = password.any { it.isLowerCase() }
            val hasUpper = password.any { it.isUpperCase() }
            val hasDigit = password.any { it.isDigit() }
            val hasSpecial = password.any { !it.isLetterOrDigit() }

            val characterTypesCount = (if (hasLower) 1 else 0) +
                    (if (hasUpper) 1 else 0) +
                    (if (hasDigit) 1 else 0) +
                    (if (hasSpecial) 1 else 0)

            return when {
                length < 8 -> REGULAR
                length >= 10 && characterTypesCount >= 3 -> SEGURA
                length >= 8 && characterTypesCount >= 2 -> NORMAL
                else -> REGULAR
            }
        }
    }
}

object PasswordStrengthHelper {
    fun updateIndicator(
        context: Context,
        password: String,
        progressBar: ProgressBar?,
        tvLabel: TextView?,
        tvHint: TextView? = null
    ) {
        val strength = PasswordStrength.evaluate(password)
        val strengthColor = androidx.core.content.ContextCompat.getColor(context, when (strength) {
            PasswordStrength.EMPTY -> R.color.text_secondary
            PasswordStrength.REGULAR -> R.color.feedback_error_fg
            PasswordStrength.NORMAL -> R.color.feedback_pending_fg
            PasswordStrength.SEGURA -> R.color.feedback_success_fg
        })

        progressBar?.apply {
            progress = strength.progress
            indeterminateTintList = android.content.res.ColorStateList.valueOf(strengthColor)
            progressTintList = android.content.res.ColorStateList.valueOf(strengthColor)
            visibility = if (password.isEmpty()) View.GONE else View.VISIBLE
        }

        tvLabel?.apply {
            if (password.isEmpty()) {
                visibility = View.GONE
            } else {
                visibility = View.VISIBLE
                text = context.getString(R.string.password_strength_label, strength.label(context))
                setTextColor(strengthColor)
            }
        }

        tvHint?.apply {
            if (password.isEmpty()) {
                setText(R.string.password_strength_hint_default)
                setTextColor(androidx.core.content.ContextCompat.getColor(context, R.color.text_secondary))
            } else {
                when (strength) {
                    PasswordStrength.REGULAR -> {
                        setText(R.string.password_strength_hint_regular)
                        setTextColor(strengthColor)
                    }
                    PasswordStrength.NORMAL -> {
                        setText(R.string.password_strength_hint_normal)
                        setTextColor(strengthColor)
                    }
                    PasswordStrength.SEGURA -> {
                        setText(R.string.password_strength_hint_segura)
                        setTextColor(strengthColor)
                    }
                    PasswordStrength.EMPTY -> {
                        setText(R.string.password_strength_hint_default)
                        setTextColor(androidx.core.content.ContextCompat.getColor(context, R.color.text_secondary))
                    }
                }
            }
        }
    }
}
