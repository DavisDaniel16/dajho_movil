package com.example.dajho

import android.app.Application
import android.content.Context
import java.math.BigDecimal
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
@Config(sdk=[34],application=Application::class)
class SummaryCancellationTest {
    private lateinit var db:DajhoDatabase
    private lateinit var context:Context
    private val owner="cancel-owner"
    private val business=6L
    private val day=RetailDates.today().toString()
    private val tomorrow=java.time.LocalDate.parse(day).plusDays(1).toString()

    @Before fun open() {
        context=RuntimeEnvironment.getApplication()
        db=DajhoDatabase.forTesting(context,"cancel.db")
        db.setCajaEstado(business,true)
        db.saveBranchVariants(owner,business,132,listOf(VarianteDto(id=11,producto_id=78,sku="T-11",
            stock_actual=10,stock_total=10,precio_costo=5.0,precio_venta=10.0,precio_minimo=7.0,sucursal_id=132)))
    }

    @After fun close() {db.close();context.deleteDatabase("cancel.db")}

    private fun confirmed(value:Double)=db.saveResumenDia(owner,business,day,value,0.0,0.0,confirmed=true)
    private fun assertFreshSummary() {
        assertEquals(200.0,db.getResumenDia(owner,business,day)!!.ventas,0.0)
        assertEquals("true",db.retailCache(owner,business,"daily_summary_confirmed_v1:$day"))
    }

    @Test fun cancelVariantKeepsFreshSummary() {
        val id=db.saveVariantEditLocal(business,owner,buildJsonObject {
            put("_sucursal",132);put("p_variante",11);put("p_stock_esperado",10);put("p_stock",10)
            put("p_costo",6);put("p_precio",12);put("p_minimo",7)
        },"variant")
        confirmed(200.0)
        db.cancelLocalPending(id,owner,business)
        assertFreshSummary()
    }

    @Test fun cancelCustomerPaymentKeepsFreshSummary() {
        db.saveDeudas(owner,business,listOf(DeudaDto(id=1,cliente_id=5,monto_original=100.0,saldo=100.0,estado="pendiente")))
        val id=db.saveCustomerPaymentLocal(business,owner,buildJsonObject {
            put("p_negocio",business);put("p_cliente",5);put("p_monto",10);put("p_metodo","transferencia")
        },"payment")
        confirmed(200.0)
        db.cancelLocalPending(id,owner,business)
        assertFreshSummary()
        assertEquals(100.0,db.getDeudas(business).single().saldo!!,0.0)
    }

    @Test fun cancelUnpaidExpenseKeepsFreshSummary() {
        val id=db.saveRetailExpense(business,owner,buildJsonObject {
            put("monto",25);put("fecha",day);put("pagado",false);put("proveedor_id",99);put("categoria","Mercadería")
        },"unpaid")
        confirmed(200.0)
        db.cancelLocalPending(id,owner,business)
        assertFreshSummary()
    }

    @Test fun cancelSaleRestoresNextDayComparison() {
        db.saveResumenDia(owner,business,day,100.0,0.0,0.0,confirmed=true)
        db.saveResumenDia(owner,business,tomorrow,20.0,100.0,0.0,confirmed=true)
        val id=db.saveSaleLocal(business,owner,buildJsonObject {
            put("p_negocio",business);put("_sucursal",132);put("p_uuid_dispositivo","sale")
            put("p_fecha_dispositivo","${day}T12:00:00-05:00")
            put("p_items",buildJsonArray {add(buildJsonObject {put("variante_id",11);put("cantidad",1)})})
            put("p_pagos",buildJsonArray {add(buildJsonObject {put("metodo","efectivo");put("monto",10)})})
        },BigDecimal("10"))
        assertEquals(110.0,db.getResumenDia(owner,business,tomorrow)!!.ayer,0.0)
        db.cancelLocalPending(id,owner,business)
        assertEquals(100.0,db.getResumenDia(owner,business,day)!!.ventas,0.0)
        assertEquals(100.0,db.getResumenDia(owner,business,tomorrow)!!.ayer,0.0)
        assertEquals("true",db.retailCache(owner,business,"daily_summary_confirmed_v1:$tomorrow"))
    }
}
