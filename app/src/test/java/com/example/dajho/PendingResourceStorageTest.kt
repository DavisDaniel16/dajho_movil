package com.example.dajho

import android.app.Application
import android.content.Context
import kotlinx.serialization.json.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PendingResourceStorageTest {
    private lateinit var db: DajhoDatabase
    private lateinit var context: Context
    private lateinit var name: String
    private val owner = "resource-owner"
    private val business = 6L

    @Before fun open() {
        context = RuntimeEnvironment.getApplication()
        name = "resources.db"
        db = DajhoDatabase.forTesting(context, name)
        for(branch in listOf(132L, 133L)) {
            db.saveBranchVariants(owner, business, branch, listOf(VarianteDto(id=11, producto_id=78,
                stock_actual=10, stock_total=20, sku="TEST-11", sucursal_id=branch)))
        }
    }

    @After fun close() {
        db.close()
        context.deleteDatabase(name)
    }

    private fun transfer() = buildJsonObject {
        put("p_negocio", business);put("p_origen", 132);put("p_destino", 133);put("p_solicitud", "transfer")
        put("p_items", buildJsonArray { add(buildJsonObject {put("variante_id", 11);put("cantidad", 2)}) })
    }

    @Test fun pendingMetadataDoesNotPreventAnIndependentTransferOrChangeItsEffects() {
        db.insertOwnedPending(business, "editar_producto", """{"p_negocio":6,"p_producto":78,"p_nombre":"Hola"}""", "metadata", owner)
        db.saveTransferLocal(business, owner, transfer(), "transfer")
        assertEquals(8, db.branchVariants(owner, business, 132).single().stock_actual)
        assertEquals(12, db.branchVariants(owner, business, 133).single().stock_actual)
        assertEquals(2, db.readPending().size)
        // The original metadata row remains available for explicit historical reconciliation.
        assertEquals("metadata", db.readPending().first().requestId)
    }

    @Test fun aStockDependencyKeepsTransferAtomicAndPreservesExistingQueueRows() {
        db.insertOwnedPending(business, "registrar_venta", """{"p_negocio":6,"_sucursal":132,"p_items":[{"variante_id":11}]}""", "sale", owner)
        assertTrue(runCatching { db.saveTransferLocal(business, owner, transfer(), "transfer") }.isFailure)
        assertEquals(10, db.branchVariants(owner, business, 132).single().stock_actual)
        assertEquals(10, db.branchVariants(owner, business, 133).single().stock_actual)
        assertEquals("sale", db.readPending().single().requestId)
    }

    @Test fun resolvedHistoricalRowsStayStoredWithoutBlockingUnrelatedRefreshesOrQueue() {
        val id=db.insertOwnedPending(business, "editar_producto", """{"p_negocio":6,"p_producto":78}""", "resolved", owner)
        db.writableDatabase.execSQL("UPDATE pending_sync SET state='resuelta_estado_satisfecho' WHERE id=?", arrayOf(id))
        assertFalse(db.hasPending(PendingScope(owner,business,PendingResource.ALL)))
        assertNull(SyncQueuePolicy.next(db.readPending(),owner,business,Long.MAX_VALUE))
        assertEquals(id, db.readPending().single().id)
    }

    @Test fun sharedDebtRefreshProtectsAnotherAccountsOfflineEffects() {
        db.saveDeudas("other-owner",business,listOf(DeudaDto(id=-50,cliente_id=5,monto_original=20.0,saldo=20.0)))
        db.insertOwnedPending(business,"registrar_venta", """{"p_negocio":6,"p_cliente":5,"p_items":[{"variante_id":11}],"p_pagos":[{"metodo":"fiado","monto":20}]}""","other-sale","other-owner")
        assertFalse(db.hasPending(PendingScope(owner,business,PendingResource.DEBTS)))
        assertTrue(db.hasSharedPending(business,PendingResource.DEBTS))
        assertTrue(db.hasSharedPending(business,PendingResource.CASH))
        db.saveDeudas(owner,business,emptyList())
        assertEquals(-50L,db.getDeudas(business).single().id)
    }

    @Test fun documentGuardUsesTheActualDocumentInsteadOfUnrelatedCatalogWork() {
        db.insertOwnedPending(business, "editar_producto", """{"p_producto":78}""", "metadata", owner)
        assertFalse(db.documentPending("document-1",business,owner))
        db.insertOwnedPending(business, "guardar_documento_comercial", """{"p_documento":"document-1"}""", "document", owner)
        assertTrue(db.documentPending("document-1",business,owner))
        assertFalse(db.documentPending("document-2",business,owner))
        assertFalse(db.documentPending("document-1",business,"another-owner"))
    }
}
