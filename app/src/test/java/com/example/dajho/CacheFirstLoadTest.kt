package com.example.dajho

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test

class CacheFirstLoadTest {
    @Test fun localSnapshotIsDeliveredBeforeSlowRemoteRequestFinishes()=runBlocking {
        val gate=CompletableDeferred<List<Int>>()
        val first=CompletableDeferred<LoadSnapshot<List<Int>>>()
        val seen=mutableListOf<LoadSnapshot<List<Int>>>()
        val job=launch {
            cacheFirstLoad(local={listOf(1)},online={true},remote={gate.await()}).collect {
                seen+=it;if(!first.isCompleted) first.complete(it)
            }
        }
        val cached=withTimeout(2000) {first.await()}
        assertEquals(listOf(1),cached.value);assertTrue(cached.refreshing)
        assertEquals(1,seen.size)
        gate.complete(listOf(2));job.join()
        assertEquals(listOf(2),seen.last().value);assertFalse(seen.last().refreshing)
    }

    @Test fun offlineCacheDoesNotStartNetworkAndMissingCacheDoesNotSpinForever()=runBlocking {
        var requests=0
        val cached=cacheFirstLoad(local={listOf(1)},online={false},remote={requests++;emptyList<Int>()}).toList()
        assertEquals(0,requests);assertTrue(cached.single().offline);assertEquals(listOf(1),cached.single().value)
        val missing=cacheFirstLoad<List<Int>>(local={null},online={false},remote={requests++;emptyList()}).toList()
        assertFalse(missing.single().initialLoading);assertNull(missing.single().value)
    }

    @Test fun failedRefreshRetainsLocalSnapshotAndCancellationIsNeverConvertedToError()=runBlocking {
        val results=cacheFirstLoad(local={listOf(1)},online={true},remote={error("sin red")}).toList()
        assertEquals(listOf(1),results.last().value);assertNotNull(results.last().error)
        assertFalse(results.last().initialLoading)
        val failure=runCatching {
            cacheFirstLoad(local={listOf(1)},online={true},remote={throw CancellationException("cancelada")}).toList()
        }.exceptionOrNull()
        assertTrue(failure is CancellationException)
    }

    @Test fun initialSkeletonEndsForSuccessfulEmptyInventory()=runBlocking {
        val results=cacheFirstLoad<List<Int>>(local={null},online={true},remote={emptyList()}).toList()
        assertTrue(results.first().initialLoading)
        assertEquals(emptyList<Int>(),results.last().value)
        assertFalse(results.last().initialLoading);assertNull(results.last().error)
    }
}
