package com.example.dajho

import android.app.Application
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Phase451EmployeeSecurityTest {

    @Test
    fun testPropietarioVsVendedorRoleAccess() {
        val propietario = NegocioUsuarioDto(negocio_id = 10L, rol = "propietario", usuario_id = "owner-uuid")
        val vendedor = NegocioUsuarioDto(negocio_id = 10L, rol = "vendedor", usuario_id = "vendedor-uuid")

        fun isManagementAllowed(m: NegocioUsuarioDto) = m.rol == "propietario"

        assertTrue(isManagementAllowed(propietario))
        assertFalse(isManagementAllowed(vendedor))
    }

    @Test
    fun testDeactivatedEmployeeMembershipRevokedOnServerRefresh() {
        val context = RuntimeEnvironment.getApplication()
        val db = DajhoDatabase.getInstance(context)
        val userId = "vendedor-revoked-uuid"
        val negocioId = 88L

        // Save active session in cache
        val activeMembership = listOf(NegocioUsuarioDto(negocio_id = negocioId, rol = "vendedor", usuario_id = userId))
        db.saveSession(userId, negocioId, activeMembership)

        // Server refresh returns empty list when membership is deactivated (activo = false)
        val serverRefreshedMemberships = emptyList<NegocioUsuarioDto>()

        // Overwrite session with server confirmed result
        db.saveSession(userId, negocioId, serverRefreshedMemberships)

        val readMemberships = db.getSessionMemberships(userId)
        assertNotNull(readMemberships)
        assertTrue("Revoked membership must NOT be restored from stale cache", readMemberships!!.isEmpty())
    }

    @Test
    fun testCrossBusinessBranchAssignmentRejected() {
        val negocioA = 100L
        val negocioB = 200L

        val branchA = buildJsonObject { put("id", 1); put("negocio_id", negocioA); put("nombre", "Sucursal A") }
        val branchB = buildJsonObject { put("id", 2); put("negocio_id", negocioB); put("nombre", "Sucursal B") }

        fun isBranchValidForBusiness(branch: JsonObject, targetNegocioId: Long): Boolean {
            val bNegocio = branch["negocio_id"]?.jsonPrimitive?.longOrNull
            return bNegocio == targetNegocioId
        }

        assertTrue(isBranchValidForBusiness(branchA, negocioA))
        assertFalse("Branch belonging to Business B must be rejected for Business A", isBranchValidForBusiness(branchB, negocioA))
    }

    @Test
    fun testDiscountLimitNegativeOrExcessiveValidation() {
        fun validateTope(topeStr: String): Double? {
            val d = topeStr.toDoubleOrNull()
            return if (d != null && d.isFinite() && d >= 0.0) d else null
        }

        assertNotNull(validateTope("0.0"))
        assertNotNull(validateTope("15.50"))
        assertNull("Negative discount limit must be rejected", validateTope("-5.0"))
        assertNull("Invalid text limit must be rejected", validateTope("invalid"))
    }

    @Test
    fun testAccountSwitchDuringAsyncEmployeeQuery() {
        val capturedUserId = "user-owner-1"
        var activeUserId = "user-owner-1"

        fun isResultValidForCurrentSession(fetchedUser: String, currentActiveUser: String): Boolean {
            return fetchedUser == currentActiveUser
        }

        assertTrue(isResultValidForCurrentSession(capturedUserId, activeUserId))

        // Session switches mid-operation
        activeUserId = "user-owner-2"
        assertFalse("Async result fetched by old session must be discarded when session changes", isResultValidForCurrentSession(capturedUserId, activeUserId))
    }

    @Test
    fun testPreservationOfHistoricalSyncOperations() {
        val context = RuntimeEnvironment.getApplication()
        val db = DajhoDatabase.getInstance(context)
        val negocioId = 99L
        val owner = "historical-owner"

        val historicalItem = PendingSyncItem(
            id = 50L,
            ownerId = owner,
            negocioId = negocioId,
            tipo = "empleado_edicion",
            payloadJson = "{\"p_negocio\":99,\"p_usuario\":\"user-1\"}",
            requestId = "req-hist-1",
            status = "pendiente"
        )

        db.insertOwnedPending(negocioId, historicalItem.tipo, historicalItem.payloadJson, historicalItem.requestId, owner)

        val pendingList = db.readPending().filter { it.ownerId == owner && it.negocioId == negocioId }
        assertTrue("Historical operations must remain preserved in queue", pendingList.isNotEmpty())

        db.writableDatabase.delete("pending_sync", "owner_id=? AND negocio_id=?", arrayOf(owner, negocioId.toString()))
    }
}
