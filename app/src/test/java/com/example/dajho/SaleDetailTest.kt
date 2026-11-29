package com.example.dajho

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class SaleDetailTest {
    @Test fun mixedPaymentMovementIsNeverUsedAsTheSaleTotal() {
        val seed=SaleDetail.fromMovement(MovimientoDto(17,"Venta #17","ingreso",5.0,"2026-11-27","efectivo"))
        assertNull(seed.total)
        val data=SaleDetail.fromJson(ScreenArgs.json.parseToJsonElement("""
            {"id":17,"total":18,"subtotal":20,"descuento_monto":2,"estado":"completada",
             "fecha_dispositivo":"2026-11-27T15:00:00Z","cliente_id":8,"usuario_id":"seller",
             "detalle_venta":[{"cantidad":2,"precio_unitario":10,"variante":{"talla":"M","color":"Negro","producto":{"nombre":"Camiseta"}}}],
             "venta_pago":[{"metodo":"efectivo","monto":5},{"metodo":"qr","monto":13,"referencia":"QR-HISTORICO"}]}
        """).jsonObject,seed)
        assertEquals(18.0,requireNotNull(data.total),0.0)
        assertEquals(20.0,requireNotNull(data.productSubtotal),0.0)
        assertEquals(2.0,requireNotNull(data.discount),0.0)
        val receipt=data.receipt("DAJHO")
        assertTrue(receipt.contains("TOTAL VENTA: $18.00"))
        assertTrue(receipt.contains("Transferencia (QR) · $13.00 · Ref. QR-HISTORICO"))
        assertTrue(receipt.contains("Talla: M · Color: Negro"))
        assertTrue(receipt.contains("10:00")) // UTC -> Ecuador
    }
    @Test fun incompleteHistoryDoesNotInventPricesQuantitiesStateOrCurrentDate() {
        val sale=SaleDetail("Venta histórica",details=listOf(DetalleVentaBalanceDto(variante=VarianteSimpleDto())))
        assertNull(sale.productSubtotal)
        val receipt=sale.receipt("DAJHO")
        assertFalse(receipt.contains("1x"))
        assertFalse(receipt.contains("$0.00"))
        assertFalse(receipt.contains("Completada",true))
        assertFalse(receipt.contains("Fecha:"))
        assertTrue(receipt.contains("TOTAL VENTA: No disponible"))
        assertEquals("",sale.details.single().specifications())
    }
    @Test fun freeSaleAndPersistedLineSubtotalsRemainAvailable() {
        val free=SaleDetail.fromJson(ScreenArgs.json.parseToJsonElement("""
            {"id":18,"total":7,"solicitud":{"concepto":"Ajuste comercial"},"detalle_venta":[]}
        """).jsonObject,SaleDetail("Venta"))
        assertTrue(free.receipt("DAJHO").contains("Ajuste comercial"))
        val line=DetalleVentaBalanceDto(cantidad=3,precio_unitario=0.1)
        assertEquals(0.3,requireNotNull(line.lineSubtotal()),0.0)
        assertEquals(8.0,requireNotNull(line.copy(subtotal=8.0).lineSubtotal()),0.0)
    }
}
