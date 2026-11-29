package com.example.dajho

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

internal data class LoadSnapshot<T>(
    val value:T?,
    val refreshing:Boolean=false,
    val offline:Boolean=false,
    val error:Throwable?=null
) {
    val initialLoading:Boolean get()=value==null && refreshing
}

/** Emit SQLite first. A refresh never replaces available data with a loading/error screen. */
internal fun <T> cacheFirstLoad(
    local:suspend ()->T?,
    online:()->Boolean,
    remote:suspend ()->T
):Flow<LoadSnapshot<T>> = flow {
    val cached=withContext(Dispatchers.IO) {local()}
    val connected=online()
    emit(LoadSnapshot(cached,refreshing=connected,offline=!connected))
    if(connected) {
        val next = try {
            LoadSnapshot(withContext(Dispatchers.IO) {remote()})
        } catch(error:Exception) {
            if(error is CancellationException) throw error
            LoadSnapshot(cached,error=error)
        }
        emit(next)
    }
}
