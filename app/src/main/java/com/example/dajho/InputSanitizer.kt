package com.example.dajho

import android.text.InputFilter
import android.text.Spanned

object InputSanitizer {
    private val SQL_INJECTION_PATTERN = Regex("(?i)(\\b(SELECT|INSERT|UPDATE|DELETE|DROP|ALTER|CREATE|TRUNCATE|EXEC|UNION|WHERE|OR|AND|HAVING)\\b|--|/\\*|\\*/|;|')", RegexOption.IGNORE_CASE)
    private val SCRIPT_PATTERN = Regex("(?i)<script.*?>.*?</script>|<.*?javascript:.*?>|<.*?on\\w+\\s*=.*?>", RegexOption.IGNORE_CASE)
    private val HTML_TAG_PATTERN = Regex("<[^>]*>")
    private val NAME_PATTERN = Regex("^[a-zA-ZáéíóúÁÉÍÓÚñÑüÜ\\s]+$")
    private val PHONE_PATTERN = Regex("^\\d{7,10}$")

    fun sanitizeText(input: String?, maxLength: Int = 255): String {
        if (input.isNullOrBlank()) return ""
        var cleaned = input.trim()

        // Strip scripts and HTML tags
        cleaned = SCRIPT_PATTERN.replace(cleaned, "")
        cleaned = HTML_TAG_PATTERN.replace(cleaned, "")

        // Truncate to maximum allowed length for safety
        if (cleaned.length > maxLength) {
            cleaned = cleaned.substring(0, maxLength)
        }

        return cleaned.trim()
    }

    fun sanitizeSearchQuery(query: String?): String {
        if (query.isNullOrBlank()) return ""
        val cleaned = sanitizeText(query, 100)
        // Escape SQLite LIKE wildcard characters % and _
        return cleaned.replace("%", "\\%").replace("_", "\\_")
    }

    fun isSafeText(input: String?): Boolean {
        if (input.isNullOrBlank()) return true
        return !SQL_INJECTION_PATTERN.containsMatchIn(input) && !SCRIPT_PATTERN.containsMatchIn(input)
    }

    fun sanitizeNumberString(input: String?): String {
        if (input.isNullOrBlank()) return ""
        return input.filter { it.isDigit() || it == '.' || it == ',' }
    }

    /**
     * Valida que el nombre de una persona solo contenga letras (incluidas tildes, ñ/Ñ y espacios)
     * y no supere el límite máximo (por defecto 40 caracteres).
     */
    fun isValidName(input: String?, maxLength: Int = 40): Boolean {
        if (input.isNullOrBlank()) return false
        val trimmed = input.trim()
        if (trimmed.length > maxLength) return false
        return NAME_PATTERN.matches(trimmed)
    }

    /**
     * Valida que un número celular / teléfono contenga solo números y tenga una longitud máxima de 10 dígitos (7 a 10).
     */
    fun isValidPhone(input: String?, allowEmpty: Boolean = false): Boolean {
        if (input.isNullOrBlank()) return allowEmpty
        val trimmed = input.trim()
        return PHONE_PATTERN.matches(trimmed)
    }

    /**
     * Valida el nombre de un negocio u organización (máximo por defecto 60 caracteres).
     */
    fun isValidBusinessName(input: String?, maxLength: Int = 60): Boolean {
        if (input.isNullOrBlank()) return false
        val trimmed = input.trim()
        if (trimmed.length > maxLength) return false
        return isSafeText(trimmed)
    }

    /**
     * Filtro de entrada para campos de nombre de persona: solo permite letras (con acentos/tildes) y espacios,
     * truncando además a la longitud máxima especificada.
     */
    class LettersOnlyInputFilter(private val maxLength: Int = 40) : InputFilter {
        private val ALLOWED_CHAR = Regex("[a-zA-ZáéíóúÁÉÍÓÚñÑüÜ\\s]")

        override fun filter(
            source: CharSequence,
            start: Int,
            end: Int,
            dest: Spanned,
            dstart: Int,
            dend: Int
        ): CharSequence? {
            val keep = StringBuilder()
            var modified = false
            var currentLength = dest.length - (dend - dstart)

            for (i in start until end) {
                val c = source[i]
                if (ALLOWED_CHAR.matches(c.toString())) {
                    if (currentLength < maxLength) {
                        keep.append(c)
                        currentLength++
                    } else {
                        modified = true
                    }
                } else {
                    modified = true
                }
            }

            return if (modified) keep.toString() else null
        }
    }
}
