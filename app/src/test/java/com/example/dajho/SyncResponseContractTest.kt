package com.example.dajho

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CancellationException
import org.junit.Test
import org.junit.Assert.*

class SyncResponseContractTest {
    @Test fun successfulVoidBodyDoesNotDecodeOrRepeatRequest()=runBlocking {
        var calls=0
        assertNull(SyncContract.executeResponse("editar_producto") { calls++;"" })
        assertEquals(1,calls)
    }
    @Test fun missingFinancialResponseIsAnErrorInsteadOfZero()=runBlocking {
        assertTrue(runCatching {SyncContract.executeResponse("registrar_venta") {""}}.isFailure)
    }
    @Test fun cancellationIsPropagatedWithoutInterpretingAResponse()=runBlocking {
        try {SyncContract.executeResponse("editar_producto") {throw CancellationException()};fail()}
        catch(expected:CancellationException) {}
    }
    @Test fun historicalProductEditIsNeverAutomaticallyResentAfter401() {
        val row=PendingSyncItem(5,6,"editar_producto","{}","historical",ownerId="owner",status="requiere_revision",lastError="HTTP 401: expired")
        assertTrue(SyncContract.authenticationRetries(listOf(row),"owner",6).isEmpty())
    }
}
