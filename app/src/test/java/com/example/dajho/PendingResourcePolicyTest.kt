package com.example.dajho

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class PendingResourcePolicyTest {
    private val owner = "owner"
    private val business = 6L
    private val date = LocalDate.parse("2026-11-29")
    private fun item(type: String, payload: String, state: String = "pendiente", account: String? = owner, shop: Long = business) =
        PendingSyncItem(1, shop, type, payload, "request", ownerId = account, status = state)
    private fun blocked(row: PendingSyncItem, resource: PendingResource, branch: Long? = null, entity: Long? = null, day: LocalDate? = null) =
        PendingResourcePolicy.blocks(listOf(row), PendingScope(owner, business, resource, branch, entity, day))

    @Test fun productMetadataDoesNotBlockIndependentFinancialOrStockReads() {
        val row = item("editar_producto", """{"p_negocio":6,"p_producto":78,"p_nombre":"Hola"}""", "requiere_revision")
        listOf(PendingResource.SUMMARY, PendingResource.CASH, PendingResource.STOCK, PendingResource.DEBTS, PendingResource.PAYABLES, PendingResource.DOCUMENTS).forEach {
            assertFalse(it.name, blocked(row, it))
        }
    }

    @Test fun salesKeepTheirEffectsInRetryAndReviewAndRespectBusinessDate() {
        for (state in listOf("pendiente", "enviando", "reintento", "requiere_revision")) {
            val row = item("registrar_venta", """{"p_negocio":6,"_sucursal":132,"p_fecha_dispositivo":"2026-11-30T02:30:00Z","p_items":[{"variante_id":11}],"p_pagos":[{"metodo":"fiado","monto":10}]}""", state)
            assertTrue(blocked(row, PendingResource.SUMMARY, day = date))
            assertFalse(blocked(row, PendingResource.SUMMARY, day = date.minusDays(1)))
            assertTrue(blocked(row, PendingResource.STOCK, branch = 132, entity = 11))
            assertFalse(blocked(row, PendingResource.STOCK, branch = 133, entity = 11))
            assertFalse(blocked(row, PendingResource.STOCK, branch = 132, entity = 12))
            assertTrue(blocked(row, PendingResource.DEBTS))
        }
    }

    @Test fun nestedExpenseAffectsOnlyFinancialResourcesAndItsDate() {
        val row = item("gasto", """{"p_negocio":6,"p_datos":{"fecha":"2026-11-29","monto":12}}""")
        assertTrue(blocked(row, PendingResource.SUMMARY, day = date))
        assertFalse(blocked(row, PendingResource.SUMMARY, day = date.minusDays(1)))
        assertTrue(blocked(row, PendingResource.CASH))
        assertFalse(blocked(row, PendingResource.STOCK))
        assertFalse(blocked(row, PendingResource.DOCUMENTS))
    }

    @Test fun customerPaymentsDoNotBecomeSalesAndUnpaidExpensesDoNotBecomeExpenses() {
        assertFalse(blocked(item("abonar_cliente", """{"p_negocio":6,"p_cliente":3,"p_monto":10}"""), PendingResource.SUMMARY))
        assertTrue(blocked(item("abonar_cliente", """{"p_negocio":6,"p_cliente":3,"p_monto":10}"""), PendingResource.DEBTS, entity = 3))
        assertFalse(blocked(item("abonar_cliente", """{"p_negocio":6,"p_cliente":3,"p_monto":10}"""), PendingResource.DEBTS, entity = 4))
        val unpaid = item("registrar_gasto_comercio", """{"p_negocio":6,"p_datos":{"monto":10,"pagado":false,"fecha":"2026-11-29"}}""")
        assertFalse(blocked(unpaid, PendingResource.SUMMARY))
        assertTrue(blocked(unpaid, PendingResource.PAYABLES))
    }

    @Test fun accountsAndBusinessesAreIndependentButUnownedHistoricalEffectsRemainProtected() {
        val payload = """{"p_negocio":6,"p_items":[{"variante_id":11}]}"""
        assertFalse(blocked(item("registrar_venta", payload, account = "other"), PendingResource.SUMMARY))
        assertFalse(blocked(item("registrar_venta", payload, shop = 7), PendingResource.SUMMARY))
        assertTrue(blocked(item("registrar_venta", payload, state = "identidad_pendiente", account = null), PendingResource.SUMMARY))
    }

    @Test fun unknownMalformedContractsAreConservativeAndSizePreferencesStayLocal() {
        assertTrue(blocked(item("unknown_future", "{}"), PendingResource.STOCK))
        assertTrue(blocked(item("gasto", "broken"), PendingResource.SUMMARY))
        assertFalse(blocked(item("guardar_talla_config", """{"p_tipo":"ropa","p_nombre":"XL"}"""), PendingResource.CASH))
        assertFalse(blocked(item("guardar_catalogo", """{"p_modulo":"configuracion_tallas"}"""), PendingResource.STOCK))
    }

    @Test fun queueKeepsDependenciesWhileAllowingIndependentWork() {
        val edit = item("editar_variante_idempotente", """{"p_datos":{"p_variante":11}}""", "requiere_revision")
        val dependent = item("registrar_venta", """{"p_items":[{"variante_id":11}]}""").copy(id = 2)
        val independent = item("editar_producto", """{"p_producto":78}""").copy(id = 3)
        assertEquals(3L, SyncQueuePolicy.next(listOf(edit, dependent, independent), owner, business, 0)?.id)
    }
}
