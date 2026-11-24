package com.example.dajho

import org.junit.Assert.*
import org.junit.Test
import kotlinx.serialization.json.*
import java.math.BigDecimal
import java.time.LocalDate

class RetailRulesTest {
    @Test fun marginAndMarkupHaveDifferentDenominators() {
        assertEquals(BigDecimal("100.00"),PriceCalculator.sellingPrice(BigDecimal("60.00"),BigDecimal("40"),true))
        assertEquals(BigDecimal("84.00"),PriceCalculator.sellingPrice(BigDecimal("60.00"),BigDecimal("40"),false))
        assertEquals(BigDecimal("40.00"),PriceCalculator.margin(BigDecimal("60"),BigDecimal("100")))
    }
    @Test fun targetMarginRoundsUpRatherThanUndercharge() {
        assertEquals(BigDecimal("14.29"),PriceCalculator.sellingPrice(BigDecimal.TEN,BigDecimal("30"),true))
        assertTrue(PriceCalculator.margin(BigDecimal.TEN,PriceCalculator.sellingPrice(BigDecimal.TEN,BigDecimal("30"),true))>=BigDecimal("30"))
    }
    @Test fun calculatorRejectsImpossibleMarginAndInvalidPrecision() {
        assertTrue(runCatching {PriceCalculator.sellingPrice(BigDecimal.TEN,BigDecimal("100"),true)}.isFailure)
        assertTrue(runCatching {PriceCalculator.sellingPrice(BigDecimal("1.001"),BigDecimal("20"),false)}.isFailure)
        assertTrue(runCatching {PriceCalculator.sellingPrice(BigDecimal.ZERO,BigDecimal("20"),false)}.isFailure)
    }
    @Test fun branchSaleKeepsIdentityDateAndInternalNoteInsideWrapper() {
        val payload=buildJsonObject {put("p_negocio",7);put("p_uuid_dispositivo","same");put("_sucursal",4);put("_nota","Entregar con caja");put("p_fecha_dispositivo","2026-11-20T12:00:00-05:00")}
        val request=SyncContract.request(PendingSyncItem(1,7,"registrar_venta",payload.toString(),"same",0))
        assertEquals("operacion_sucursal",request.function);assertEquals(4,request.parameters.getValue("p_sucursal").jsonPrimitive.int)
        assertEquals("same",request.parameters.getValue("p_solicitud").jsonPrimitive.content)
        assertEquals("Entregar con caja",request.parameters.getValue("p_datos").jsonObject.getValue("_nota").jsonPrimitive.content)
        assertFalse(request.parameters.getValue("p_datos").jsonObject.containsKey("_sucursal"))
    }
    @Test fun photoDraftNeverBecomesAnUnknownCreateRpcArgument() {
        val payload=buildJsonObject {put("p_negocio",7);put("p_solicitud","same");put("_sucursal",4);put("_ficha",buildJsonObject {put("descripcion","Cuero")});put("p_datos",buildJsonObject {put("p_nombre","Bota")})}
        val request=SyncContract.request(PendingSyncItem(1,7,"crear_producto_offline",payload.toString(),"same",0))
        assertEquals("producto",request.parameters.getValue("p_tipo").jsonPrimitive.content)
        assertEquals(setOf("p_nombre"),request.parameters.getValue("p_datos").jsonObject.keys)
    }
    @Test fun purchaseAndDocumentConversionUseTheSameFrozenBranch() {
        val purchase=buildJsonObject {put("p_negocio",7);put("_sucursal",4);put("p_tipo","compra");put("p_datos",buildJsonObject {put("proveedor",2)})}
        assertEquals("compra",SyncContract.request(PendingSyncItem(1,7,"operacion_idempotente",purchase.toString(),"same",0)).parameters.getValue("p_tipo").jsonPrimitive.content)
        val sale=buildJsonObject {put("p_negocio",7);put("_sucursal",4);put("p_uuid_dispositivo","same");put("_documento","doc")}
        val converted=SyncContract.request(PendingSyncItem(1,7,"registrar_venta",sale.toString(),"same",0))
        assertEquals("venta_documento",converted.parameters.getValue("p_tipo").jsonPrimitive.content)
        assertEquals("doc",converted.parameters.getValue("p_datos").jsonObject.getValue("p_documento").jsonPrimitive.content)
    }
    @Test fun supplierFilterDoesNotDoubleCountSplitIncomeOrIncludeOtherExpenses() {
        val rows=listOf(MovimientoDto(titulo="A",tipo="egreso",monto=7.0,fecha="2026-11-20",proveedor_id=1),MovimientoDto(titulo="B",tipo="egreso",monto=4.0,fecha="2026-11-20",proveedor_id=2),MovimientoDto(titulo="Venta",tipo="ingreso",monto=10.0,fecha="2026-11-20"))
        assertEquals(7.0,OperationalFilters.balance(rows,null,null,null,null,null,null,1).sumOf {it.monto},0.0)
    }
    @Test fun alertsRespectDatesBalancesMinimumAndBranchIdentity() {
        val today=LocalDate.of(2026,11,24)
        val receipts=listOf(DeudaDto(id=1,saldo=4.0,fecha_vencimiento="2026-11-23"),DeudaDto(id=2,saldo=0.0,fecha_vencimiento="2026-11-23"),DeudaDto(id=3,saldo=1.0,fecha_vencimiento="2026-11-26"))
        val payables=listOf(PayableDto(1,7,2,categoria="Mercadería",monto_original=5.0,saldo=3.0,fecha="2026-11-01",vencimiento="2026-11-25"))
        val stock=listOf(VarianteDto(id=1,sucursal_id=3,stock_actual=0),VarianteDto(id=1,sucursal_id=4,stock_actual=2,stock_minimo=2),VarianteDto(id=2,sucursal_id=4,stock_actual=3,stock_minimo=2))
        val result=RetailAlertRules.notices(today,receipts,payables,stock)
        assertEquals(4,result.size);assertEquals(2,result.count {it.kind=="stock"});assertEquals(4,result.map {it.key}.distinct().size)
        assertTrue(result.first().title.contains("vencida"))
    }

    @Test fun stockTwoIsLowEvenWithoutConfiguredMinimum() {
        assertEquals(RetailStockStatus.LOW, RetailStockStatusRules.classify(stock=2, minimum=0))
        assertEquals(RetailStockStatus.AVAILABLE, RetailStockStatusRules.classify(stock=3, minimum=0))
    }
}
