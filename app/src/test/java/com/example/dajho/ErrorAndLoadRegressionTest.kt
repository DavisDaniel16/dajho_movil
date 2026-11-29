package com.example.dajho

import io.github.jan.supabase.exceptions.RestException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.SerializationException
import org.junit.Assert.*
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ErrorAndLoadRegressionTest {
    @Test fun failedRemoteWithoutCacheExplainsForbiddenAccess() = runBlocking {
        val snapshots = cacheFirstLoad<String>(local={null}, online={true}, remote={
            throw RestException("permission denied", "private SQL details", 403, "Authorization: secret")
        }).toList()
        assertNull(snapshots.last().value)
        assertTrue(snapshots.last().statusText().contains("permisos"))
        assertFalse(snapshots.last().statusText().contains("conexión"))
    }

    @Test fun failedRefreshRetainsCacheAndExplainsItsActualCause() = runBlocking {
        val snapshots = cacheFirstLoad(local={"cached"}, online={true}, remote={
            throw SocketTimeoutException("https://private?token=secret")
        }).toList()
        assertEquals("cached", snapshots.last().value)
        assertTrue(snapshots.last().statusText().contains("tiempo"))
        assertTrue(snapshots.last().statusText().contains("datos guardados"))
        assertFalse(snapshots.last().statusText().contains("secret"))
    }

    @Test fun dnsIsDifferentFromAnUnspecifiedConnectionFailure() {
        assertTrue(UnknownHostException("private-host").userMessage().contains("DNS"))
        assertFalse(UnknownHostException("private-host").userMessage().contains("private-host"))
    }

    @Test fun serializationFailureDoesNotAskTheUserToFixTheirInput() {
        val message = SerializationException("private payload").userMessage()
        assertTrue(message.contains("respuesta"))
        assertFalse(message.contains("campos"))
        assertFalse(message.contains("private payload"))
    }

    @Test fun wrappedCancellationRemainsNormalCancellation() {
        val cancellation = CancellationException("scope changed")
        val failure = runCatching { IllegalStateException("wrapped", cancellation).userMessage() }.exceptionOrNull()
        assertSame(cancellation, failure)
    }

    @Test fun validZeroIsAValueRatherThanAMissingCacheOrFailure() = runBlocking {
        val snapshots = cacheFirstLoad<ResumenDiaDto>(local={null}, online={true},
            remote={ResumenDiaDto(0.0,0.0,0.0)}).toList()
        assertNotNull(snapshots.last().value)
        assertEquals(0.0, snapshots.last().value!!.ventas, 0.0)
        assertEquals("", snapshots.last().statusText())
    }
}
