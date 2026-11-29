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
class Phase452SyncAndOfflineConsistencyTest {

    @Test
    fun testProductEditPendingDoesNotBlockDailySummary() {
        val context = RuntimeEnvironment.getApplication()
        val db = DajhoDatabase.getInstance(context)
        val negocioId = 6L
        val owner = "owner-product-edit"

        // Insert pending product edit item ID 5
        val editPayload = "{\"p_negocio\":6,\"p_producto\":78,\"p_nombre\":\"Hola\",\"p_marca\":\"\",\"p_categoria\":null,\"p_temporada\":null}"
        db.insertOwnedPending(negocioId, "editar_producto", editPayload, "req-prod-78", owner)

        // Save daily summary for date without sales
        db.saveResumenDia(owner, negocioId, "2026-11-25", 0.0, 0.0, 0.0)

        // Daily summary queries successfully for 2026-11-25
        val summary = db.getResumenDia(owner, negocioId, "2026-11-25")
        assertNotNull("Daily summary must load even if product edit is pending", summary)
        assertEquals(0.0, summary!!.ventas, 0.001)

        db.writableDatabase.delete("pending_sync", "owner_id=? AND negocio_id=?", arrayOf(owner, negocioId.toString()))
        db.writableDatabase.delete("resumen_dia", "negocio_id=? AND fecha=?", arrayOf(negocioId.toString(), "2026-11-25"))
    }

    @Test
    fun testSizeConfigPendingDoesNotBlockBalanceOrCashRegister() {
        val pendingSizeConfig = PendingSyncItem(
            id = 10L,
            ownerId = "owner-size",
            negocioId = 6L,
            tipo = "guardar_talla_config",
            payloadJson = "{\"p_negocio\":6,\"p_tipo\":\"ropa\",\"p_nombre\":\"4XL\"}",
            requestId = "req-size-1",
            status = "pendiente"
        )

        val pendingSale = PendingSyncItem(
            id = 11L,
            ownerId = "owner-size",
            negocioId = 6L,
            tipo = "registrar_venta",
            payloadJson = "{\"p_negocio\":6,\"p_uuid_dispositivo\":\"req-sale-1\",\"p_items\":[{\"variante_id\":100}]}",
            requestId = "req-sale-1",
            status = "pendiente"
        )

        val nextItem = SyncQueuePolicy.next(listOf(pendingSizeConfig, pendingSale), "owner-size", 6L, System.currentTimeMillis())
        assertNotNull("Sale or financial sync proceeds independently of pending size config", nextItem)
        assertEquals("registrar_venta", nextItem?.tipo)
    }

    @Test
    fun testPendingSalePreservesLocalFinancialEffects() {
        val context = RuntimeEnvironment.getApplication()
        val db = DajhoDatabase.getInstance(context)
        val negocioId = 6L
        val owner = "owner-financial"

        db.saveResumenDia(owner, negocioId, "2026-11-27", 100.0, 0.0, 0.0)

        // Add local sale amount of $45.0
        db.addVentaLocalAResumen(negocioId, "2026-11-27", 45.0)

        val summary = db.getResumenDia(owner, negocioId, "2026-11-27")
        assertNotNull(summary)
        assertEquals(145.0, summary!!.ventas, 0.001)

        db.writableDatabase.delete("resumen_dia", "negocio_id=? AND fecha=?", arrayOf(negocioId.toString(), "2026-11-27"))
    }

    @Test
    fun testZeroMovementsConfirmedDisplaysZeroWithoutError() {
        val dto = ResumenDiaDto(ventas = 0.0, ayer = 0.0, gastos = 0.0)
        assertEquals(0.0, dto.ventas, 0.001)
        assertEquals(0.0, dto.ayer, 0.001)
        assertEquals(0.0, dto.gastos, 0.001)

        val salesDecimal = Money.decimal(dto.ventas)
        assertEquals("0.00", salesDecimal.toPlainString())
    }

    @Test
    fun testHistoricalProductEditReconciliation() {
        val context = RuntimeEnvironment.getApplication()
        val db = DajhoDatabase.getInstance(context)
        val negocioId = 6L
        val owner = "reconcile-owner"

        // Insert historical item ID 5 in requiere_revision with auth error
        val payload = "{\"p_negocio\":6,\"p_producto\":78,\"p_nombre\":\"Hola\",\"p_marca\":\"\",\"p_categoria\":null,\"p_temporada\":null}"
        val id = db.insertOwnedPending(negocioId, "editar_producto", payload, "req-hist-78", owner)
        db.markSyncFailure(PendingSyncItem(id = id, negocioId = negocioId, tipo = "editar_producto", payloadJson = payload, requestId = "req-hist-78", ownerId = owner), "HTTP 401: Sesión vencida", true)

        val pendingList = db.readPending().filter { it.ownerId == owner && it.negocioId == negocioId }
        assertTrue(pendingList.any { it.id == id && it.requestId == "req-hist-78" })

        // Retriable items include auth errors in requiere_revision for edit operations
        val retriables = SyncContract.authenticationRetries(pendingList, owner, negocioId)
        assertTrue(retriables.any { it.id == id })

        db.writableDatabase.delete("pending_sync", "id=?", arrayOf(id.toString()))
    }
}
