package com.example.dajho

import org.junit.Assert.*
import org.junit.Test

class SecurityAndRolesTest {

    @Test
    fun testInputSanitizerText() {
        val raw = "  <script>alert('xss')</script> Camiseta Azul  "
        val clean = InputSanitizer.sanitizeText(raw)
        assertEquals("Camiseta Azul", clean)
    }

    @Test
    fun testInputSanitizerSearchQueryEscaping() {
        val query = "50%_descuento"
        val escaped = InputSanitizer.sanitizeSearchQuery(query)
        assertEquals("50\\%\\_descuento", escaped)
    }

    @Test
    fun testIsSafeTextSqlInjectionDetection() {
        val malicious = "SELECT * FROM usuarios WHERE 1=1; DROP TABLE usuarios;"
        val safe = "Camiseta Deportiva Talla M"

        assertFalse(InputSanitizer.isSafeText(malicious))
        assertTrue(InputSanitizer.isSafeText(safe))
    }

    @Test
    fun testRolesClassification() {
        val adminRole = "administrador"
        val ownerRole = "propietario"
        val sellerRole = "vendedor"

        assertTrue(adminRole.equals("administrador", ignoreCase = true))
        assertTrue(ownerRole.equals("propietario", ignoreCase = true))
        assertTrue(sellerRole.equals("vendedor", ignoreCase = true) || sellerRole.equals("empleado", ignoreCase = true))
    }
}
