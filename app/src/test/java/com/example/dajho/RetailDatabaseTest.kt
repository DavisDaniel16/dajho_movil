package com.example.dajho

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlinx.serialization.json.*
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class RetailDatabaseTest {
    private lateinit var context:Context;private lateinit var db:DajhoDatabase;private lateinit var name:String
    private val business=7L;private val owner="owner-a";private val date="2026-11-20"
    @Before fun open() {context=RuntimeEnvironment.getApplication();name="retail-${java.util.UUID.randomUUID()}.db";db=DajhoDatabase.forTesting(context,name);BusinessSession.clear();db.setCajaEstado(business,true)}
    @After fun close() {db.close();context.deleteDatabase(name);BusinessSession.clear()}
    private fun row(branch:Long,stock:Int)=VarianteDto(id=11,producto_id=1,sku="BOT-38-NEG",talla="38",color="Negro",stock_actual=stock,stock_total=10,precio_costo=5.0,precio_venta=10.0,sucursal_id=branch)
    private fun unpaid(amount:Int=50)=buildJsonObject {put("categoria","Mercadería");put("monto",amount);put("fecha",date);put("pagado",false);put("proveedor_id",2)}
    private fun payment(amount:Int,request:String="payment")=buildJsonObject {put("p_negocio",business);put("p_solicitud",request);put("p_cuenta",1);put("p_monto",amount);put("p_metodo","efectivo");put("p_fecha",date)}
    private fun seedDebt() {db.savePayables(owner,business,listOf(PayableDto(1,business,2,categoria="Mercadería",monto_original=50.0,saldo=50.0,fecha="2026-11-01")))}
    private fun sale()=buildJsonObject {put("p_negocio",business);put("_sucursal",3);put("p_uuid_dispositivo","sale");put("p_fecha_dispositivo","${date}T12:00:00-05:00");put("p_items",buildJsonArray {add(buildJsonObject {put("variante_id",11);put("cantidad",2)})});put("p_pagos",buildJsonArray {add(buildJsonObject {put("metodo","efectivo");put("monto",20)})})}
    @Test fun branchCacheNeverLeaksAcrossBusinessOwnerOrLocation() {
        db.saveBranchVariants(owner,business,3,listOf(row(3,6)));db.saveBranchVariants(owner,business,4,listOf(row(4,4)))
        assertEquals(6,db.branchVariants(owner,business,3).single().stock_actual);assertEquals(4,db.branchVariants(owner,business,4).single().stock_actual)
        assertTrue(db.branchVariants("owner-b",business,3).isEmpty());assertTrue(db.branchVariants(owner,8,3).isEmpty())
        db.saveBranchVariants(owner,business,3,listOf(row(3,5)));assertEquals(5,db.branchVariants(owner,business,3).single().stock_actual)
    }
    @Test fun saleChangesOnlyItsFrozenBranchAndRetryHasNoSecondEffect() {
        db.saveBranchVariants(owner,business,3,listOf(row(3,6)));db.saveBranchVariants(owner,business,4,listOf(row(4,4)))
        val first=db.saveSaleLocal(business,owner,sale(),BigDecimal("20"));assertEquals(first,db.saveSaleLocal(business,owner,sale(),BigDecimal("20")))
        assertEquals(4,db.branchVariants(owner,business,3).single().stock_actual);assertEquals(4,db.branchVariants(owner,business,4).single().stock_actual);assertEquals(20.0,db.getResumenDia(owner,business,date)!!.ventas,0.0)
        db.cancelLocalPending(first,owner,business);assertEquals(6,db.branchVariants(owner,business,3).single().stock_actual);assertNull(db.getResumenDia(owner,business,date));assertTrue(db.readPending().isEmpty())
    }
    @Test fun insufficientStockRollsBackQueueAndDailyTotalsTogether() {
        db.saveBranchVariants(owner,business,3,listOf(row(3,1)))
        assertTrue(runCatching {db.saveSaleLocal(business,owner,sale(),BigDecimal("20"))}.isFailure)
        assertEquals(1,db.branchVariants(owner,business,3).single().stock_actual);assertTrue(db.readPending().isEmpty());assertNull(db.getResumenDia(owner,business,date))
    }
    @Test fun pendingBranchCannotBeOverwrittenByServerRefresh() {
        db.saveBranchVariants(owner,business,3,listOf(row(3,6)));db.saveSaleLocal(business,owner,sale(),BigDecimal("20"));db.saveBranchVariants(owner,business,3,listOf(row(3,6)))
        assertEquals(4,db.branchVariants(owner,business,3).single().stock_actual)
    }
    @Test fun debtDoesNotCreateExpenseUntilPaymentAndUnsentCancellationRestoresIt() {
        val id=db.saveRetailExpense(business,owner,unpaid(),"debt");assertEquals(id,db.saveRetailExpense(business,owner,unpaid(),"debt"));assertNull(db.getResumenDia(owner,business,date));assertEquals(50.0,db.payables(owner,business).single().saldo,0.0)
        db.cancelLocalPending(id,owner,business);assertTrue(db.payables(owner,business).isEmpty());assertTrue(db.readPending().isEmpty())
    }
    @Test fun partialSupplierPaymentUpdatesExpenseAndBalanceExactlyOnce() {
        seedDebt();val id=db.saveSupplierPayment(business,owner,payment(20),"payment");assertEquals(id,db.saveSupplierPayment(business,owner,payment(20),"payment"));assertEquals(30.0,db.payables(owner,business).single().saldo,0.0);assertEquals(1,db.payables(owner,business).single().pagos.size);assertEquals(20.0,db.getResumenDia(owner,business,date)!!.gastos,0.0)
        db.cancelLocalPending(id,owner,business);assertEquals(50.0,db.payables(owner,business).single().saldo,0.0);assertTrue(db.payables(owner,business).single().pagos.isEmpty());assertNull(db.getResumenDia(owner,business,date))
    }
    @Test fun overpaymentOrClosedCashCannotPartiallyModifySupplierAccount() {
        seedDebt();assertTrue(runCatching {db.saveSupplierPayment(business,owner,payment(51),"payment")}.isFailure)
        db.setCajaEstado(business,false);assertTrue(runCatching {db.saveSupplierPayment(business,owner,payment(20),"payment")}.isFailure)
        assertEquals(50.0,db.payables(owner,business).single().saldo,0.0);assertTrue(db.readPending().isEmpty());assertNull(db.getResumenDia(owner,business,date))
    }
    @Test fun uncertainNetworkRequestCannotBeCancelledAndLoseItsLocalEffects() {
        seedDebt();val id=db.saveSupplierPayment(business,owner,payment(20),"payment");val item=db.readPending().single();assertTrue(db.markSyncStarted(item));db.markSyncFailure(item,"Timeout",false)
        assertTrue(runCatching {db.cancelLocalPending(id,owner,business)}.isFailure);assertEquals(30.0,db.payables(owner,business).single().saldo,0.0);assertEquals(1,db.readPending().size)
    }
    @Test fun transferPreservesGlobalStockAndCancelsBothBranchEffects() {
        db.saveBranchVariants(owner,business,3,listOf(row(3,6)));db.saveBranchVariants(owner,business,4,listOf(row(4,4)))
        val transfer=buildJsonObject {put("p_negocio",business);put("p_origen",3);put("p_destino",4);put("p_solicitud","transfer");put("p_motivo","Reposición");put("p_items",buildJsonArray {add(buildJsonObject {put("variante_id",11);put("cantidad",2)})})}
        val id=db.saveTransferLocal(business,owner,transfer,"transfer");assertEquals(id,db.saveTransferLocal(business,owner,transfer,"transfer"));assertEquals(4,db.branchVariants(owner,business,3).single().stock_actual);assertEquals(6,db.branchVariants(owner,business,4).single().stock_actual);assertEquals(10,db.branchVariants(owner,business,3).single().stock_total)
        db.cancelLocalPending(id,owner,business);assertEquals(6,db.branchVariants(owner,business,3).single().stock_actual);assertEquals(4,db.branchVariants(owner,business,4).single().stock_actual)
    }
    @Test fun databaseUpgradeKeepsExistingQueueAndBusinessRecords() {
        seedDebt();val id=db.saveRetailExpense(business,owner,unpaid(),"debt");db.writableDatabase.version=2;db.close();db=DajhoDatabase.forTesting(context,name)
        assertEquals(3,db.readableDatabase.version);assertEquals(id,db.readPending().single().id);assertTrue(db.isCajaAbierta(business));assertEquals(2,db.payables(owner,business).size)
    }
    @Test fun actualVersionTwoUpgradeCreatesRetailTablesAndKeepsLegacyExpense() {
        val id=db.saveExpenseLocal(business,owner,buildJsonObject {put("categoria","Arriendo");put("monto",5);put("fecha",date);put("metodo","efectivo")},"legacy")
        // Version 2 stored summaries without an account. Reproduce that schema faithfully.
        db.saveResumenDia(business,date,0.0,0.0,5.0)
        listOf("branch_variants","branch_cache","retail_cache","delivered_notice").forEach {db.writableDatabase.execSQL("DROP TABLE $it")}
        db.writableDatabase.version=2;db.close();db=DajhoDatabase.forTesting(context,name)
        assertEquals(id,db.readPending().single().id);assertEquals(5.0,db.getResumenDia(business,date)!!.gastos,0.0)
        assertNull(db.getResumenDia(owner,business,date))
        db.saveBranchVariants(owner,business,3,listOf(row(3,6)));assertEquals(6,db.branchVariants(owner,business,3).single().stock_actual)
    }
    @Test fun sharedCatalogContainsOnlyVisibleProductsAndNoCostPrices() {
        val visible=row(3,6).copy(precio_costo=123.45,producto=ProductoSimpleDto(nombre="Botín visible",descripcion="Cuero suave"))
        val hidden=row(3,4).copy(producto=ProductoSimpleDto(nombre="Producto oculto",visible_catalogo=false))
        val file=ExcelReportExporter.generateCatalogReportXlsx(context,"DAJHO",listOf(visible,hidden))
        val sheet=java.util.zip.ZipFile(file).use {zip ->zip.getInputStream(zip.getEntry("xl/worksheets/sheet1.xml")).bufferedReader().readText()}
        assertTrue(sheet.contains("Botín visible"));assertTrue(sheet.contains("Cuero suave"));assertFalse(sheet.contains("Producto oculto"));assertFalse(sheet.contains("Precio Costo"));assertFalse(sheet.contains("123.45"))
    }

}
