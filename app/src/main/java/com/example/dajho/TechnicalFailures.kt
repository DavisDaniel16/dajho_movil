package com.example.dajho

import android.util.Log
import io.github.jan.supabase.exceptions.RestException
import kotlinx.coroutines.CancellationException

internal class LocalDataPendingException : IllegalStateException()

internal fun Throwable.causeChain(): List<Throwable> =
    generateSequence(this) { it.cause }.take(8).toList()

internal fun Throwable.rethrowCancellation() {
    causeChain().filterIsInstance<CancellationException>().firstOrNull()?.let { throw it }
}

/** Class names, HTTP status and exact SQLSTATE only. Never messages, URLs, headers or payloads. */
internal fun Throwable.technicalSummary(): String {
    val causes = causeChain()
    val remote = causes.filterIsInstance<RestException>().firstOrNull()
    val sqlState = remote?.error?.takeIf { it.matches(Regex("(?:[0-9][0-9A-Z]{4}|P[0-9]{4}|XX[0-9]{3})")) }
    return buildString {
        append("causes=")
        append(causes.joinToString("->") { it.javaClass.simpleName.replace(Regex("[^A-Za-z0-9_]"), "").take(64) })
        remote?.let { append(" http="); append(it.statusCode) }
        sqlState?.let { append(" sqlstate="); append(it) }
    }
}

/** operation is an application-owned label, never business data. Cancellation is expected control flow. */
internal fun logTechnicalFailure(tag: String, operation: String, error: Throwable) {
    if (error.causeChain().any { it is CancellationException }) return
    // JVM-only tests do not provide Android Log; diagnostics must never change the operation's result.
    runCatching { Log.w(tag, operation + " " + error.technicalSummary()) }
}
