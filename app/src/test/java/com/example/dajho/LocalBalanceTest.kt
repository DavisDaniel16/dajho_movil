package com.example.dajho

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class LocalBalanceTest {
    private val base = BalanceSnapshot(BalanceNegocioDto(100.0, 10.0, listOf(
        MovimientoDto(titulo="Venta remota", tipo="ingreso", monto=100.0, fecha="2026-11-20"),
        MovimientoDto(titulo="Gasto remoto", tipo="egreso", monto=10.0, fecha="2026-11-20")
    )))
    private fun sale(request:String="sale", owner:String="a", business:Long=7) = PendingSyncItem(
        id=1, negocioId=business, ownerId=owner, tipo="registrar_venta", requestId=request,
        payloadJson=buildJsonObject {
            put("p_uuid_dispositivo",request);put("p_fecha_dispositivo","2026-11-21T01:00:00Z");put("p_cliente",3)
            put("p_pagos",buildJsonArray {
                add(buildJsonObject {put("metodo","efectivo");put("monto",20)})
                add(buildJsonObject {put("metodo","fiado");put("monto",30)})
            })
        }.toString()
    )
    private fun expense(request:String, paid:Boolean) = PendingSyncItem(
        negocioId=7, ownerId="a", tipo="registrar_gasto_comercio", requestId=request,
        payloadJson=buildJsonObject {put("p_datos",buildJsonObject {
            put("categoria","Mercadería");put("fecha","2026-11-20");put("monto",5);put("pagado",paid);put("metodo","efectivo");put("proveedor_id",8)
        })}.toString()
    )
    @Test fun pendingSaleAddsOnlyCollectedPaymentsAndKeepsBusinessLocalDate() {
        val result=LocalBalance.compose(base,listOf(sale()),emptyList(),7,"a")
        assertEquals(120.0,result.ingresos,0.0)
        val local=result.movimientos.single {it.titulo.contains("pendiente")}
        assertEquals("2026-11-20",local.fecha);assertEquals("efectivo",local.metodo);assertEquals(3L,local.cliente_id)
    }
    @Test fun unpaidSupplierDebtDoesNotCountAsExpense() {
        val result=LocalBalance.compose(base,listOf(expense("paid",true),expense("credit",false)),emptyList(),7,"a")
        assertEquals(15.0,result.egresos,0.0)
    }
    @Test fun confirmedRequestAndRetriedRequestAreNeverAddedTwice() {
        val result=LocalBalance.compose(base.copy(confirmedRequests=setOf("sale")),listOf(sale()),listOf(sale()),7,"a")
        assertEquals(100.0,result.ingresos,0.0)
    }
    @Test fun acknowledgedLocalOperationSurvivesUntilFreshRemoteSnapshot() {
        val result=LocalBalance.compose(base,emptyList(),listOf(sale()),7,"a")
        assertEquals(120.0,result.ingresos,0.0)
        assertEquals(120.0,LocalBalance.compose(base,listOf(sale()),listOf(sale()),7,"a").ingresos,0.0)
    }
    @Test fun otherOwnersAndBusinessesCannotChangeDisplayedBalance() {
        val result=LocalBalance.compose(base,listOf(sale(owner="b"),sale(business=8)),emptyList(),7,"a")
        assertEquals(100.0,result.ingresos,0.0)
    }
    @Test fun cancelledUnsentOperationDisappearsFromBalance() {
        val result=LocalBalance.compose(base,emptyList(),emptyList(),7,"a")
        assertEquals(100.0,result.ingresos,0.0);assertEquals(10.0,result.egresos,0.0)
    }
}
