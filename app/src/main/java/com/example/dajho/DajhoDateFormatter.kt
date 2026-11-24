package com.example.dajho

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object DajhoDateFormatter {
    private val ecuadorLocale = Locale.Builder().setLanguage("es").setRegion("EC").build()
    private val ecuadorTimeZone = TimeZone.getTimeZone("America/Guayaquil")

    private val fullFormat = SimpleDateFormat("dd 'de' MMM 'de' yyyy - HH:mm", ecuadorLocale).apply {
        timeZone = ecuadorTimeZone
    }

    private val dateFormat = SimpleDateFormat("dd 'de' MMM 'de' yyyy", ecuadorLocale).apply {
        timeZone = ecuadorTimeZone
    }

    fun nowFormatted(): String {
        return fullFormat.format(Date())
    }

    fun format(dateRaw: String?): String {
        if (dateRaw.isNullOrBlank()) return nowFormatted()
        return runCatching {
            when {
                dateRaw.contains("T") || dateRaw.contains(":") -> {
                    val parsed = runCatching {
                        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = ecuadorTimeZone }.parse(dateRaw)
                    }.getOrNull() ?: runCatching {
                        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = ecuadorTimeZone }.parse(dateRaw)
                    }.getOrNull()
                    if (parsed != null) fullFormat.format(parsed) else dateRaw
                }
                dateRaw.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) -> {
                    val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = ecuadorTimeZone }.parse(dateRaw)
                    if (parsed != null) dateFormat.format(parsed) else dateRaw
                }
                else -> dateRaw
            }
        }.getOrDefault(dateRaw)
    }
}
