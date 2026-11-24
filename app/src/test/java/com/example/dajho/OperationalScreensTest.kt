package com.example.dajho

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import kotlinx.serialization.json.*

class OperationalScreensTest {
    @Test fun importParsesQuotedUnicodeAndRejectsDuplicateAndExistingSku() {
        val csv=InventoryCsv.HEADER+"\n\"Café, premium\",CAF-1,Marca,1.25,2.50,1.75,10,2\n"
        val rows=InventoryCsv.parse(csv,emptySet());assertEquals("Café, premium",rows.single().nombre)
        assertEquals("1.25",rows.single().costo)
        assertTrue(runCatching {InventoryCsv.parse(csv,setOf("caf-1"))}.isFailure)
        assertTrue(runCatching {InventoryCsv.parse(csv+"Otro,CAF-1,Marca,1,2,1,1,1",emptySet())}.isFailure)
    }
    @Test fun malformedOrUnsafeImportIsRejectedBeforeAnyWrite() {
        listOf("x,y\n1,2",InventoryCsv.HEADER+"\n\"Sin cierre",InventoryCsv.HEADER+"\nA,1,M,3,2,1,1,1",InventoryCsv.HEADER+"\nA,1,M,1.001,2,1,1,1",InventoryCsv.HEADER+"\nA,1,M,1,2,1,-1,1").forEach {
            assertTrue(it,runCatching {InventoryCsv.parse(it,emptySet())}.isFailure)
        }
    }
    @Test fun balanceDatesInclusiveAndMixedMethodsDoNotInflateTotals() {
        val rows=listOf(MovimientoDto(1,"Venta","ingreso",5.0,"2026-11-01",metodo="efectivo",usuario_id="a",cliente_id=2),MovimientoDto(1,"Venta","ingreso",7.0,"2026-11-01",metodo="qr",usuario_id="a",cliente_id=2),MovimientoDto(null,"Gasto","egreso",3.0,"2026-11-02",metodo="qr",usuario_id="b"))
        assertEquals(7.0,OperationalFilters.balance(rows,"2026-11-01","2026-11-01","qr","ingreso","a",2).sumOf {it.monto},0.0)
        assertEquals(2,OperationalFilters.balance(rows,null,null,"qr",null,null,null).size)
        assertTrue(OperationalFilters.balance(rows,"2026-11-03",null,null,null,null,null).isEmpty())
    }
    @Test fun debtAgingHandlesBoundariesNoDateAndSearch() {
        val today=LocalDate.of(2026,11,23)
        val rows=listOf(DeudaDto(id=1,saldo=2.0,fecha_vencimiento="2026-11-22",cliente=ClienteSimpleDto(nombre="María")),DeudaDto(id=2,saldo=3.0,fecha_vencimiento="2026-11-23"),DeudaDto(id=3,saldo=4.0,fecha_vencimiento="2026-11-30"),DeudaDto(id=4,saldo=5.0),DeudaDto(id=5,saldo=0.0))
        assertEquals(listOf(1L),OperationalFilters.debts(rows,"maría",1,today).map {it.id})
        assertEquals(listOf(2L,3L),OperationalFilters.debts(rows,"",2,today).map {it.id})
        assertEquals(listOf(4L),OperationalFilters.debts(rows,"",3,today).map {it.id})
    }
    @Test fun documentsCalculateDecimalTotalsAndConversionKeepsSaleIdentity() {
        val data=DocumentData(listOf(DocumentLine(2,"Producto","SKU",3,"0.10")))
        assertEquals("0.30",data.total().toPlainString())
        val payload=buildJsonObject {put("p_negocio",7);put("p_uuid_dispositivo","same");put("_documento","doc");put("p_items",JsonArray(emptyList()))}
        val request=SyncContract.request(PendingSyncItem(1,7,"registrar_venta",payload.toString(),"same",0))
        assertEquals("registrar_venta_documento",request.function)
        assertEquals("same",request.parameters.getValue("p_datos").jsonObject.getValue("p_uuid_dispositivo").jsonPrimitive.content)
        assertFalse(request.parameters.getValue("p_datos").jsonObject.containsKey("_documento"))
    }
    @Test fun freeSaleSendsNoFakeProductOrDiscountParameter() {
        val payload=buildJsonObject {put("p_negocio",7);put("p_uuid_dispositivo","same");put("p_concepto","Servicio");put("p_monto",10);put("p_descuento",0);put("p_descuento_motivo",JsonNull);put("p_items",JsonArray(emptyList()))}
        val request=SyncContract.request(PendingSyncItem(1,7,"registrar_venta_libre",payload.toString(),"same",0))
        assertEquals("registrar_venta_libre",request.function);assertFalse(request.parameters.containsKey("p_items"));assertFalse(request.parameters.containsKey("p_descuento"))
    }
}
