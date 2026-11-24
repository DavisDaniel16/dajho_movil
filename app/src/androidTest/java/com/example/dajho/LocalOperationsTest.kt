package com.example.dajho

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.database.sqlite.SQLiteDatabase
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import kotlinx.serialization.json.*
import java.math.BigDecimal

@RunWith(AndroidJUnit4::class)
class LocalOperationsTest {
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db:DajhoDatabase
    private lateinit var name:String
    @Before fun prepare() {
        name="flow-test-${java.util.UUID.randomUUID()}.db";db=DajhoDatabase.forTesting(context,name)
        db.saveVariantes(7,listOf(VarianteDto(id=9,producto_id=1,sku="TEST",stock_actual=10,precio_venta=10.0)))
        db.setCajaEstado(7,true)
        db.saveDeudas(7,listOf(DeudaDto(id=3,cliente_id=5,monto_original=50.0,saldo=50.0,estado="pendiente")))
    }
    @After fun cleanup() {db.close();context.deleteDatabase(name)}
    private fun sale(request:String=java.util.UUID.randomUUID().toString(),fiado:Boolean=false)=buildJsonObject {
        put("p_negocio",7);put("p_uuid_dispositivo",request);put("p_fecha_dispositivo","2026-11-23T12:00:00-05:00")
        put("p_cliente",if(fiado) 5 else null)
        put("p_items",buildJsonArray {add(buildJsonObject {put("variante_id",9);put("cantidad",2)})})
        put("p_pagos",buildJsonArray {add(buildJsonObject {put("metodo",if(fiado) "fiado" else "efectivo");put("monto",20);if(fiado)put("modalidad","sin_fecha")})})
    }
    @Test fun saleAndRetryApplyStockAndDailyTotalOnce() {
        val payload=sale();val first=db.saveSaleLocal(7,"account-A",payload,BigDecimal("20.00"))
        assertEquals(first,db.saveSaleLocal(7,"account-A",payload,BigDecimal("20.00")))
        assertEquals(8,db.getVariantes(7).single().stock_actual)
        assertEquals(20.0,db.getResumenDia(7,"2026-11-23")!!.ventas,0.001)
        assertEquals(1,db.getPendingSyncItems().size);assertEquals("account-A",db.getPendingSyncItems().single().ownerId)
    }
    @Test fun failedSummaryWriteRollsBackQueueAndStock() {
        db.writableDatabase.execSQL("CREATE TRIGGER reject_summary BEFORE INSERT ON resumen_dia BEGIN SELECT RAISE(ABORT,'injected failure'); END")
        assertTrue(runCatching {db.saveSaleLocal(7,"account-A",sale(),BigDecimal("20.00"))}.isFailure)
        assertEquals(10,db.getVariantes(7).single().stock_actual);assertTrue(db.getPendingSyncItems().isEmpty())
        assertNull(db.getResumenDia(7,"2026-11-23"))
    }
    @Test fun failedDebtWriteRollsBackStockSummaryAndQueue() {
        db.writableDatabase.execSQL("CREATE TRIGGER reject_debt BEFORE INSERT ON deudas BEGIN SELECT RAISE(ABORT,'injected failure'); END")
        assertTrue(runCatching {db.saveSaleLocal(7,"account-A",sale(fiado=true),BigDecimal("20.00"))}.isFailure)
        assertEquals(10,db.getVariantes(7).single().stock_actual);assertTrue(db.getPendingSyncItems().isEmpty())
        assertNull(db.getResumenDia(7,"2026-11-23"));assertEquals(1,db.getDeudas(7).size)
    }
    @Test fun expenseUsesChosenDateAndDoesNotDoubleApplyRetry() {
        val data=buildJsonObject {put("fecha","2026-10-15");put("categoria","Arriendo");put("monto","10.05")}
        db.saveExpenseLocal(7,"account-A",data,"expense-1");db.saveExpenseLocal(7,"account-A",data,"expense-1")
        assertEquals(10.05,db.getResumenDia(7,"2026-10-15")!!.gastos,0.001);assertNull(db.getResumenDia(7,"2026-11-23"))
    }
    @Test fun customerPaymentRetryChangesBalanceOnlyOnceAndRejectsOverpayment() {
        val payload=buildJsonObject {put("p_negocio",7);put("p_cliente",5);put("p_monto","20.00");put("p_metodo","efectivo")}
        db.saveCustomerPaymentLocal(7,"account-A",payload,"payment-1");db.saveCustomerPaymentLocal(7,"account-A",payload,"payment-1")
        assertEquals(30.0,db.getDeudas(7).single().saldo!!,0.001)
        assertTrue(runCatching {db.saveCustomerPaymentLocal(7,"account-A",JsonObject(payload+ ("p_monto" to JsonPrimitive("31.00"))),"payment-2")}.isFailure)
        assertEquals(1,db.getPendingSyncItems().size)
    }
    @Test fun remoteRefreshCannotErasePendingStockOrDebt() {
        db.saveSaleLocal(7,"account-A",sale(fiado=true),BigDecimal("20.00"))
        db.saveVariantes(7,listOf(VarianteDto(id=9,stock_actual=99)));db.saveDeudas(7,emptyList())
        assertEquals(8,db.getVariantes(7).single().stock_actual);assertEquals(2,db.getDeudas(7).size)
    }
    @Test fun legacyMigrationPreservesUnknownOperationsInsteadOfDroppingThem() {
        db.close()
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path,null,SQLiteDatabase.OPEN_READWRITE).use { old ->
            old.execSQL("DROP TABLE pending_sync")
            old.execSQL("CREATE TABLE pending_sync(id INTEGER PRIMARY KEY,negocio_id INTEGER,tipo TEXT,payload_json TEXT,request_id TEXT,created_at INTEGER)")
            old.execSQL("INSERT INTO pending_sync VALUES(1,7,'gasto','{}','legacy',1)");old.version=1
        }
        db=DajhoDatabase.forTesting(context,name)
        assertEquals(10,db.getVariantes(7).single().stock_actual)
        val item=db.getPendingSyncItems().single();assertNull(item.ownerId);assertEquals("identidad_pendiente",item.status)
    }
    @Test fun uncertainRetryCannotBeCancelledAsIfServerNeverCommitted() {
        val payload=sale();db.saveSaleLocal(7,"account-A",payload,BigDecimal("20.00"))
        val item=db.getPendingSyncItems().single();db.markSyncFailure(item,"HTTP 400: Rejected",true)
        val second=db.getPendingSyncItems().single();db.markSyncFailure(second,"HTTP 400: Rejected after network error",true)
        assertTrue(runCatching {db.cancelLocalPending(item.id,"account-A",7)}.isFailure)
        assertEquals(8,db.getVariantes(7).single().stock_actual)
    }
    @Test fun unsentCancellationRestoresEffectsAndCannotBeSentFromStaleSnapshot() {
        db.saveSaleLocal(7,"account-A",sale(),BigDecimal("20.00"))
        val snapshot=db.getPendingSyncItems().single()
        db.cancelLocalPending(snapshot.id,"account-A",7)
        assertEquals(10,db.getVariantes(7).single().stock_actual)
        assertTrue(db.getPendingSyncItems().isEmpty())
        assertFalse(db.markSyncStarted(snapshot))
    }
    @Test fun claimIsExclusiveAndPreventsCancellationAfterSendStarted() {
        db.saveSaleLocal(7,"account-A",sale(),BigDecimal("20.00"))
        val snapshot=db.getPendingSyncItems().single()
        assertTrue(db.markSyncStarted(snapshot));assertFalse(db.markSyncStarted(snapshot))
        assertTrue(runCatching {db.cancelLocalPending(snapshot.id,"account-A",7)}.isFailure)
    }
    @Test fun freeSaleRecordsRevenueWithoutChangingStock() {
        val payload=JsonObject(sale().toMutableMap().apply {put("p_items",JsonArray(emptyList()));put("p_concepto",JsonPrimitive("Servicio"));put("p_monto",JsonPrimitive(20))})
        db.saveSaleLocal(7,"account-A",payload,BigDecimal("20.00"))
        assertEquals(10,db.getVariantes(7).single().stock_actual)
        assertEquals("registrar_venta_libre",db.getPendingSyncItems().single().tipo)
        assertEquals(20.0,db.getResumenDia(7,"2026-11-23")!!.ventas,0.0)
    }
    private fun document()=CommercialDocument(java.util.UUID.randomUUID().toString(),7,"account-A","cotizacion","borrador",DocumentData(listOf(DocumentLine(9,"Producto","TEST",1,"10.00"))))
    @Test fun documentAndQueueCommitTogetherAndCanBeCancelledBeforeSend() {
        val document=document();db.saveDocumentLocal(document,"account-A",java.util.UUID.randomUUID().toString())
        assertEquals(1,db.localDocuments(7,"account-A").single().version)
        assertTrue(db.localDocuments(7,"account-B").isEmpty());assertTrue(db.localDocuments(8,"account-A").isEmpty())
        assertEquals(10,db.getVariantes(7).single().stock_actual)
        db.cancelLocalPending(db.getPendingSyncItems().single().id,"account-A",7)
        assertTrue(db.localDocuments(7,"account-A").isEmpty());assertTrue(db.getPendingSyncItems().isEmpty())
    }
    @Test fun failedDocumentWriteDoesNotLeaveAnOrphanQueueOperation() {
        db.writableDatabase.execSQL("CREATE TRIGGER reject_document BEFORE INSERT ON documentos_locales BEGIN SELECT RAISE(ABORT,'injected failure'); END")
        assertTrue(runCatching {db.saveDocumentLocal(document(),"account-A",java.util.UUID.randomUUID().toString())}.isFailure)
        assertTrue(db.localDocuments(7,"account-A").isEmpty());assertTrue(db.getPendingSyncItems().isEmpty())
    }
    @Test fun variantEditAndQueueAreAtomicAndCancellationRestoresPricesAndStock() {
        val data=buildJsonObject {put("p_variante",9);put("p_stock_esperado",10);put("p_stock",12);put("p_costo",2);put("p_precio",5);put("p_minimo",3);put("p_stock_minimo",4)}
        db.saveVariantEditLocal(7,"account-A",data,"variant-1");db.saveVariantEditLocal(7,"account-A",data,"variant-1")
        assertEquals(12,db.getVariantes(7).single().stock_actual);assertEquals(5.0,db.getVariantes(7).single().precio_venta!!,0.0)
        db.cancelLocalPending(db.getPendingSyncItems().single().id,"account-A",7)
        assertEquals(10,db.getVariantes(7).single().stock_actual);assertEquals(10.0,db.getVariantes(7).single().precio_venta!!,0.0)
    }
}
