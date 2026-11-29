package com.example.dajho

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

internal data class LoadSnapshot<T>(
    val value: T?,
    val refreshing: Boolean = false,
    val offline: Boolean = false,
    val error: Throwable? = null,
    val connection: ConnectionState? = null
) {
    val initialLoading: Boolean get() = value == null && refreshing
}

/**
 * Emit SQLite first. A refresh never replaces available data with a loading/error screen.
 * Remote writers must also validate their captured scope immediately before persisting.
 */
internal fun <T> cacheFirstLoad(
    local: suspend () -> T?,
    online: () -> Boolean,
    remote: suspend () -> T,
    connection: (() -> ConnectionState)? = null,
    isCurrent: () -> Boolean = { true }
): Flow<LoadSnapshot<T>> = flow {
    suspend fun checkScope() {
        currentCoroutineContext().ensureActive()
        if (!isCurrent()) throw CancellationException("El contexto de la consulta cambió")
    }
    checkScope()
    val cached = withContext(Dispatchers.IO) { local() }
    checkScope()
    val network = connection?.invoke()
    val connected = network?.let { it == ConnectionState.VALIDATED } ?: online()
    emit(LoadSnapshot(cached, refreshing=connected, offline=!connected, connection=network))
    if (connected) {
        checkScope()
        val next = try {
            val result = withContext(Dispatchers.IO) { remote() }
            checkScope()
            LoadSnapshot(result, connection=network)
        } catch (error: Exception) {
            error.rethrowCancellation()
            checkScope()
            logTechnicalFailure("CacheFirstLoad", "remote_refresh", error)
            LoadSnapshot(cached, error=error, connection=network)
        }
        checkScope()
        emit(next)
    }
}
