package com.example.dajho

import android.app.Application
import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.encodeToString
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.math.BigDecimal
import kotlinx.serialization.json.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class OfflineLoadingRegressionTest {
    private lateinit var db:DajhoDatabase
    private lateinit var context:Context
    private val owner="cache-owner"
    private val business=7L
    private lateinit var name:String
    @Before fun open() {
        context=RuntimeEnvironment.getApplication()
        name="loading-${java.util.UUID.randomUUID()}.db"
        db=DajhoDatabase.forTesting(context,name)
        BusinessSession.restore(owner,NegocioUsuarioDto(business,"propietario",owner))
        BusinessSession.selectSucursal(3,"Matriz")
        db.setCajaEstado(business,true)
    }
    @After fun close() { db.close();context.deleteDatabase(name);BusinessSession.clear() }
    private fun row(branch:Long,stock:Int)=VarianteDto(id=11,sucursal_id=branch,producto_id=1,stock_actual=stock,precio_venta=10.0)
    @Test fun inFlightRefreshCannotEraseOfflineSaleOrContaminateAnotherBranch()=runBlocking {
        db.saveBranchVariants(owner,business,3,listOf(row(3,6)))
        db.saveBranchVariants(owner,business,4,listOf(row(4,9)))
        val baseline=db.branchVariants(owner,business,3)
        val gate=CompletableDeferred<Unit>()
        val first=CompletableDeferred<Unit>()
        val seen=mutableListOf<LoadSnapshot<List<VarianteDto>>>()
        val job=launch {
            cacheFirstLoad(
                local={db.branchVariants(owner,business,3)},
                online={true},
                remote={
                    gate.await()
                    db.acceptCatalogRefresh(owner,business,3,baseline,listOf(row(3,6)))
                }
            ).collect {seen+=it;if(!first.isCompleted) first.complete(Unit)}
        }
        first.await()
        val payload=buildJsonObject {
            put("p_negocio",business);put("_sucursal",3);put("p_uuid_dispositivo","sale");put("p_fecha_dispositivo","2026-11-27T10:00:00-05:00")
            put("p_items",buildJsonArray { add(buildJsonObject {put("variante_id",11);put("cantidad",2)}) })
            put("p_pagos",buildJsonArray { add(buildJsonObject {put("metodo","efectivo");put("monto",20)}) })
        }
        db.saveSaleLocal(business,owner,payload,BigDecimal("20"))
        gate.complete(Unit);job.join()
        assertEquals(4,seen.last().value!!.single().stock_actual)
        assertEquals(9,db.branchVariants(owner,business,4).single().stock_actual)
        assertEquals(1,db.readPending().size)
        assertEquals(20.0,db.getResumenDia(owner,business,"2026-11-27")!!.ventas,0.0)
    }
    @Test fun completedQueueItemStillProtectsStockAgainstAnOlderResponse() {
        db.saveBranchVariants(owner,business,3,listOf(row(3,6)))
        val baseline=db.branchVariants(owner,business,3)
        val payload=buildJsonObject {
            put("p_negocio",business);put("_sucursal",3);put("p_uuid_dispositivo","completed");put("p_fecha_dispositivo","2026-11-27T10:00:00-05:00")
            put("p_items",buildJsonArray {add(buildJsonObject {put("variante_id",11);put("cantidad",2)})})
            put("p_pagos",buildJsonArray {add(buildJsonObject {put("metodo","efectivo");put("monto",20)})})
        }
        db.saveSaleLocal(business,owner,payload,BigDecimal("20"))
        db.completePending(db.readPending().single())
        assertTrue(db.readPending().isEmpty())
        val protected=db.acceptCatalogRefresh(owner,business,3,baseline,listOf(row(3,6)))
        assertEquals(4,protected.single().stock_actual)
        val next=db.acceptCatalogRefresh(owner,business,3,protected,listOf(row(3,3)))
        assertEquals(3,next.single().stock_actual)
    }
    @Test fun delayedResultBelongsToItsOriginalUserBusinessAndBranch() {
        val scope=CatalogRepository.Scope(business,owner,3)
        assertTrue(scope.isCurrent())
        BusinessSession.selectSucursal(4,"Otra")
        assertFalse(scope.isCurrent())
        BusinessSession.restore("different",NegocioUsuarioDto(business,"propietario","different"))
        BusinessSession.selectSucursal(3,"Matriz")
        assertFalse(scope.isCurrent())
        BusinessSession.restore(owner,NegocioUsuarioDto(8,"propietario",owner))
        BusinessSession.selectSucursal(3,"Matriz")
        assertFalse(scope.isCurrent())
    }
    @Test fun saleExportKeepsDiscountTotalAndUnknownValuesWithoutFakeZeros() {
        val sale=SaleDetail("Venta #11",id=11,total=18.0,subtotal=20.0,discount=2.0,
            details=listOf(DetalleVentaBalanceDto(cantidad=2,precio_unitario=10.0),DetalleVentaBalanceDto()))
        val file=ExcelReportExporter.generateSaleDetailXlsx(context,"DAJHO",sale)
        val xml=java.util.zip.ZipFile(file).use { it.getInputStream(it.getEntry("xl/worksheets/sheet1.xml")).bufferedReader().readText() }
        assertTrue(xml.contains("Descuento"));assertTrue(xml.contains("$2.00"))
        assertTrue(xml.contains("TOTAL VENTA"));assertTrue(xml.contains("$18.00"))
        assertFalse(xml.contains("$0.00"))
    }
}
