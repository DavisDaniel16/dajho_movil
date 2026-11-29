package com.example.dajho

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncRecoveryTest {
    @Test fun expiredAuthenticationDoesNotPermanentlyQuarantineAnOperation() {
        // A token may expire between the connectivity check and the RPC. The UUID
        // must remain retryable after the SDK renews the session or the user signs in.
        assertFalse(SyncContract.needsReview(401))
    }

    @Test fun onlyAuthenticationFailuresForTheCurrentOwnerAndBusinessAreRecovered() {
        val expired=PendingSyncItem(negocioId=7,tipo="registrar_venta",payloadJson="{}",requestId="stable",
            ownerId="a",status="requiere_revision",lastError="HTTP 401: Sesión vencida",attempts=3)
        val rows=listOf(expired,expired.copy(ownerId="b"),expired.copy(ownerId=null),
            expired.copy(negocioId=8),expired.copy(lastError="HTTP 403: Sin permisos"),
            expired.copy(lastError="HTTP 400: Stock insuficiente"),expired.copy(status="identidad_pendiente"))
        val recovered=SyncContract.authenticationRetries(rows,"a",7)
        org.junit.Assert.assertEquals(listOf(expired),recovered)
        org.junit.Assert.assertEquals("stable",recovered.single().requestId)
        org.junit.Assert.assertEquals(3,recovered.single().attempts)
    }

    @Test fun permissionAndBusinessValidationFailuresStillRequireReview() {
        assertTrue(SyncContract.needsReview(403))
        assertTrue(SyncContract.needsReview(400))
        assertTrue(SyncContract.needsReview(409))
    }

    @Test fun networkAndRateLimitFailuresRemainRetryable() {
        assertFalse(SyncContract.needsReview(null))
        assertFalse(SyncContract.needsReview(408))
        assertFalse(SyncContract.needsReview(429))
        assertFalse(SyncContract.needsReview(503))
    }
}
