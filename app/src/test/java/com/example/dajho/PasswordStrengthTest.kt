package com.example.dajho

import org.junit.Assert.*
import org.junit.Test

class PasswordStrengthTest {

    @Test
    fun evaluateEmptyPasswordReturnsEmpty() {
        val strength = PasswordStrength.evaluate("")
        assertEquals(PasswordStrength.EMPTY, strength)
        assertFalse(strength.isAcceptable)
        assertEquals(0, strength.progress)
    }

    @Test
    fun evaluateShortPasswordReturnsRegular() {
        val strength = PasswordStrength.evaluate("Abc1!")
        assertEquals(PasswordStrength.REGULAR, strength)
        assertFalse(strength.isAcceptable)
        assertEquals(33, strength.progress)
    }

    @Test
    fun evaluateMediumPasswordReturnsNormal() {
        val strength = PasswordStrength.evaluate("dajho2026")
        assertEquals(PasswordStrength.NORMAL, strength)
        assertTrue(strength.isAcceptable)
        assertEquals(66, strength.progress)
    }

    @Test
    fun evaluateStrongPasswordReturnsSegura() {
        val strength = PasswordStrength.evaluate("DajhoSecure#2026")
        assertEquals(PasswordStrength.SEGURA, strength)
        assertTrue(strength.isAcceptable)
        assertEquals(100, strength.progress)
    }
}
