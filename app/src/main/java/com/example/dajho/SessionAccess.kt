package com.example.dajho

import android.content.Context
import io.github.jan.supabase.gotrue.SessionStatus
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.gotrue.user.UserInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Local identity is allowed from storage only while the SDK reports a transport error.
 * This never imports an expired token as a valid server session or replaces server authorization.
 */
internal suspend fun resolveLocalUser(
    status: () -> SessionStatus,
    storedUser: suspend () -> UserInfo?
): UserInfo? {
    val initial = status()
    if (initial is SessionStatus.Authenticated) return initial.session.user
    if (initial !is SessionStatus.NetworkError) return null
    val cached = try {
        storedUser()
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        error.rethrowCancellation()
        logTechnicalFailure("SessionAccess", "read_stored_identity", error)
        null
    }
    // Storage may suspend while a logout or a different login completes.
    return when (val latest = status()) {
        is SessionStatus.Authenticated -> latest.session.user
        is SessionStatus.NetworkError -> cached
        else -> null
    }
}

/** Older non-email identity snapshots remain usable; explicit unconfirmed email accounts cannot access commerce. */
internal fun UserInfo.commercialIdentityAllowed():Boolean =
    email.isNullOrBlank() || emailConfirmedAt!=null

/** An older app may have persisted the purpose from a recovery email fragment. */
internal fun io.github.jan.supabase.gotrue.user.UserSession.commercialSessionAllowed():Boolean =
    !type.trim().equals("recovery",ignoreCase=true)

internal suspend fun resolveCommercialUser(
    status:()->SessionStatus,
    storedSession:suspend ()->io.github.jan.supabase.gotrue.user.UserSession?
):UserInfo? {
    val before=status()
    if(before is SessionStatus.Authenticated && !before.session.commercialSessionAllowed()) return null
    val user=resolveLocalUser(status) {storedSession()?.takeIf {it.commercialSessionAllowed()}?.user}
    val after=status()
    if(after is SessionStatus.Authenticated && !after.session.commercialSessionAllowed()) return null
    return user?.takeIf {it.commercialIdentityAllowed()}
}

internal object SessionAccess {
    suspend fun localUser(): UserInfo? {
        val auth = SupabaseModule.client.auth
        auth.awaitInitialization()
        return resolveCommercialUser({ auth.sessionStatus.value }) { auth.sessionManager.loadSession() }
    }

    /** Revoke this server session when reachable and always forget it on this device. */
    suspend fun signOut(context: Context) {
        AppSessionLock.clear()
        try {
            if (context.hasInternetConnection()) withTimeoutOrNull(3_000L) {
                try {
                    SupabaseModule.client.auth.signOut()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    error.rethrowCancellation()
                    logTechnicalFailure("SessionAccess", "sign_out", error)
                    // A transport failure must not retain a session on a device being signed out.
                }
            }
        } finally {
            withContext(NonCancellable) {
                SupabaseModule.client.auth.clearSession()
                BusinessSession.clear()
                RetailNotifications.clearVisible(context)
            }
        }
    }
}
