package com.example.dajho

import io.github.jan.supabase.exceptions.RestException
import org.junit.Assert.*
import org.junit.Test

class Auth404RegressionTest {
    @Test fun registration404ExplainsEndpointFailureWithoutBlamingSmtpOrCredentials() {
        val failure=RestException("not_found","private URL with tokens",404,"Authorization: Bearer private")
        val message=failure.userMessage("crear la cuenta")
        assertTrue(message.contains("404"))
        assertFalse(message.contains("contraseña"))
        assertFalse(message.contains("private"))
        assertFalse(message.contains("Brevo"))
    }
}
