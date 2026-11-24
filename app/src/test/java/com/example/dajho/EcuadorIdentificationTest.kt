package com.example.dajho

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EcuadorIdentificationTest {
    @Test
    fun validatesCedulaAndNaturalPersonRuc() {
        assertTrue(EcuadorIdentification.isValidCedula("0912345675"))
        assertTrue(EcuadorIdentification.isValid("0912345675001"))
        assertFalse(EcuadorIdentification.isValid("0912345677"))
    }

    @Test
    fun rejectsWrongLengthAndRucSuffix() {
        assertFalse(EcuadorIdentification.isValid("091234567"))
        assertFalse(EcuadorIdentification.isValid("0912345677002"))
        assertFalse(EcuadorIdentification.isValid("ABCDEFGHIJ"))
    }
}
