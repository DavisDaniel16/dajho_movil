package com.example.dajho

import android.text.Spanned
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InputSanitizerValidationTest {

    @Test
    fun testIsValidName() {
        assertTrue(InputSanitizer.isValidName("Juan Pérez"))
        assertTrue(InputSanitizer.isValidName("María José Ñúñez"))
        assertTrue(InputSanitizer.isValidName("A"))

        // Exceeds 40 chars
        assertFalse(InputSanitizer.isValidName("A".repeat(41)))
        // Contains numbers or special symbols
        assertFalse(InputSanitizer.isValidName("Juan123"))
        assertFalse(InputSanitizer.isValidName("Juan <script>"))
        assertFalse(InputSanitizer.isValidName(""))
        assertFalse(InputSanitizer.isValidName(null))
    }

    @Test
    fun testIsValidPhone() {
        assertTrue(InputSanitizer.isValidPhone("0912345678"))
        assertTrue(InputSanitizer.isValidPhone("022345678"))
        assertTrue(InputSanitizer.isValidPhone("1234567"))

        // Exceeds 10 digits
        assertFalse(InputSanitizer.isValidPhone("09123456789"))
        // Too short (< 7 digits)
        assertFalse(InputSanitizer.isValidPhone("123456"))
        // Contains letters or symbols
        assertFalse(InputSanitizer.isValidPhone("091234567a"))
        assertFalse(InputSanitizer.isValidPhone("091-234-567"))

        assertTrue(InputSanitizer.isValidPhone("", allowEmpty = true))
        assertFalse(InputSanitizer.isValidPhone("", allowEmpty = false))
    }

    @Test
    fun testIsValidBusinessName() {
        assertTrue(InputSanitizer.isValidBusinessName("Tienda Don José"))
        assertTrue(InputSanitizer.isValidBusinessName("Comercial N° 1"))
        assertFalse(InputSanitizer.isValidBusinessName("A".repeat(61)))
        assertFalse(InputSanitizer.isValidBusinessName(""))
    }

    @Test
    fun testLettersOnlyInputFilter() {
        val filter = InputSanitizer.LettersOnlyInputFilter(40)
        val dummyDest = object : Spanned {
            override val length: Int get() = 0
            override fun get(index: Int): Char = ' '
            override fun subSequence(startIndex: Int, endIndex: Int): CharSequence = ""
            override fun <T : Any?> getSpans(start: Int, end: Int, type: Class<T>?): Array<T> = @Suppress("UNCHECKED_CAST") (java.lang.reflect.Array.newInstance(type ?: Any::class.java, 0) as Array<T>)
            override fun getSpanStart(tag: Any?): Int = -1
            override fun getSpanEnd(tag: Any?): Int = -1
            override fun getSpanFlags(tag: Any?): Int = 0
            override fun nextSpanTransition(start: Int, limit: Int, type: Class<*>?): Int = limit
        }

        // Allowed characters (letters with accents, ñ, spaces)
        val resultValid = filter.filter("Carlos José", 0, 11, dummyDest, 0, 0)
        assertNull(resultValid)

        // Mixed with numbers and special symbols
        val resultInvalid = filter.filter("Juan123!@#", 0, 10, dummyDest, 0, 0)
        assertEquals("Juan", resultInvalid?.toString())

        // Exceeding length
        val longString = "A".repeat(50)
        val resultLong = filter.filter(longString, 0, 50, dummyDest, 0, 0)
        assertEquals("A".repeat(40), resultLong?.toString())
    }
}
