package com.example.dajho

import io.github.jan.supabase.exceptions.RestException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.toList
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean

class ScopedLoadAndConnectionTest {
    @Test fun networkConfigurationWithoutValidationIsNotPublicInternet() {
        assertEquals(ConnectionState.NO_NETWORK, connectionState(false,false,false))
        assertEquals(ConnectionState.UNVALIDATED, connectionState(true,true,false))
        assertEquals(ConnectionState.UNVALIDATED, connectionState(true,false,true))
        assertEquals(ConnectionState.VALIDATED, connectionState(true,true,true))
    }

    @Test fun unvalidatedNetworkKeepsCacheAndExplainsWhyItCannotRefresh() = runBlocking {
        var requests=0
        val states=cacheFirstLoad(local={"cached"},online={true},remote={requests++;"remote"},
            connection={ConnectionState.UNVALIDATED}).toList()
        assertEquals(0,requests)
        assertEquals("cached",states.single().value)
        assertTrue(states.single().statusText().contains("internet validado"))
        assertTrue(states.single().statusText().contains("datos guardados"))
    }

    @Test fun aChangedAccountDuringLocalReadEmitsNoPreviousAccountData() = runBlocking {
        val current=AtomicBoolean(true)
        val seen=mutableListOf<LoadSnapshot<String>>()
        val error=runCatching {
            cacheFirstLoad(local={current.set(false);"private old cache"},online={true},remote={"remote"},
                isCurrent={current.get()}).collect {seen+=it}
        }.exceptionOrNull()
        assertTrue(error is CancellationException)
        assertTrue(seen.isEmpty())
    }

    @Test fun aChangedDateDuringRemoteReadCannotEmitItsObsoleteResponse() = runBlocking {
        val current=AtomicBoolean(true)
        val seen=mutableListOf<LoadSnapshot<String>>()
        val error=runCatching {
            cacheFirstLoad(local={"cached"},online={true},remote={current.set(false);"obsolete"},
                isCurrent={current.get()}).collect {seen+=it}
        }.exceptionOrNull()
        assertTrue(error is CancellationException)
        assertEquals(listOf("cached"),seen.map {it.value})
        assertTrue(seen.none {it.error!=null})
    }

    @Test fun cancellingASlowRequestDoesNotPublishAnErrorOrLateResult() = runBlocking {
        val started=CompletableDeferred<Unit>()
        val gate=CompletableDeferred<String>()
        val seen=mutableListOf<LoadSnapshot<String>>()
        val job=launch {
            cacheFirstLoad(local={"cached"},online={true},remote={started.complete(Unit);gate.await()})
                .collect {seen+=it}
        }
        withTimeout(2000) {started.await()}
        job.cancelAndJoin()
        gate.complete("obsolete")
        assertEquals(listOf("cached"),seen.map {it.value})
        assertTrue(seen.none {it.error!=null})
    }

    @Test fun diagnosticsNeverIncludePrivateExceptionMessagesOrHeaders() {
        val remote=RestException("23503","private customer detail",400,"Authorization: secret; https://private?token=secret")
        val summary=IllegalStateException("private wrapper",remote).technicalSummary()
        assertTrue(summary.contains("http=400"))
        assertTrue(summary.contains("sqlstate=23503"))
        assertFalse(summary.contains("private"))
        assertFalse(summary.contains("secret"))
        assertFalse(summary.contains("Authorization"))
        assertFalse(RestException("secret","secret",500,"secret").technicalSummary().contains("secret"))
    }

    @Test fun pendingEffectsAndDatabaseRejectionsAreNotNetworkFailures() {
        assertTrue(LocalDataPendingException().userMessage().contains("pendientes"))
        val message=RestException("P0001","private SQL",400,"private headers").userMessage()
        assertTrue(message.contains("reglas del negocio"))
        assertFalse(message.contains("internet"))
        assertFalse(message.contains("private"))
    }
}
