package com.example.dajho

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder

object WhatsappHelper {
    fun send(context: Context, phone: String?, message: String) {
        val digits = phone?.filter { it.isDigit() }.orEmpty()
        val cleanPhone = when {
            digits.length == 10 && digits.startsWith("0") -> "593" + digits.substring(1)
            digits.length == 9 && digits.startsWith("9") -> "593$digits"
            else -> digits
        }
        val encodedMsg = runCatching { URLEncoder.encode(message, "UTF-8") }.getOrDefault(message)
        val url = if (cleanPhone.isNotBlank()) {
            "https://api.whatsapp.com/send?phone=$cleanPhone&text=$encodedMsg"
        } else {
            "https://api.whatsapp.com/send?text=$encodedMsg"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Enviar resumen"))
        }
    }
}
