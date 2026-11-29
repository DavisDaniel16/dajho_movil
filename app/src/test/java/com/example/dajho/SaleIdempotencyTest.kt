package com.example.dajho

import android.app.Application
import android.content.Context
import java.math.BigDecimal
import java.util.UUID
import kotlinx.serialization.json.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class SaleIdempotencyTest {
    private lateinit var context:Context
    private lateinit var db:DajhoDatabase
    private lateinit var name:String
    private val owner="sale-owner"
    private val business=7L
    private val request="7a7d3187-f497-421e-8edf-63f82b28264c"
    private val date="2026-11-20"

    @Before fun open() {
        context=RuntimeEnvironment.getApplication()
        name="sale-idempotency-${UUID.randomUUID()}.db"
        db=DajhoDatabase.forTesting(context,name)
        BusinessSession.clear()
        db.setCajaEstado(business,true)
        db.saveBranchVariants(owner,business,3,listOf(VarianteDto(id=11,producto_id=1,
            sku="BOT-38-NEG",stock_actual=6,stock_total=6,precio_costo=5.0,
            precio_venta=10.0,sucursal_id=3)))
    }

    @After fun close() {
        db.close()
        context.deleteDatabase(name)
        BusinessSession.clear()
    }

    private fun sale(quantity:Int=2)=buildJsonObject {
        put("p_negocio",business)
        put("_sucursal",3)
        put("p_uuid_dispositivo",request)
        put("p_fecha_dispositivo","${date}T12:00:00-05:00")
        put("p_cliente",1)
        put("p_items",buildJsonArray {add(buildJsonObject {put("variante_id",11);put("cantidad",quantity)})})
        put("p_pagos",buildJsonArray {add(buildJsonObject {put("metodo","fiado");put("monto",quantity*10)})})
    }

    @Test fun confirmedSaleRetriedAfterReopeningDoesNotRepeatStockDebtOrTotals() {
        val id=db.saveSaleLocal(business,owner,sale(),BigDecimal("20"))
        db.completePending(db.readPending().single())
        db.close()
        db=DajhoDatabase.forTesting(context,name)

        assertEquals(id,db.saveSaleLocal(business,owner,sale(),BigDecimal("20")))
        assertTrue(db.readPending().isEmpty())
        assertEquals(4,db.branchVariants(owner,business,3).single().stock_actual)
        assertEquals(20.0,db.getResumenDia(owner,business,date)!!.ventas,0.0)
        assertEquals(20.0,db.getDeudas(business).single().saldo!!,0.0)
    }

    @Test fun confirmedUuidCannotBeReusedWithChangedSaleData() {
        db.saveSaleLocal(business,owner,sale(),BigDecimal("20"))
        db.completePending(db.readPending().single())
        assertTrue(runCatching {db.saveSaleLocal(business,owner,sale(1),BigDecimal("10"))}.isFailure)
        assertTrue(db.readPending().isEmpty())
        assertEquals(4,db.branchVariants(owner,business,3).single().stock_actual)
        assertEquals(20.0,db.getResumenDia(owner,business,date)!!.ventas,0.0)
    }

    @Test fun confirmingAnOlderPendingSaleBackfillsItsDurableIdentity() {
        val id=db.saveSaleLocal(business,owner,sale(),BigDecimal("20"))
        // Simulate a queue row created before durable sale identities were introduced.
        db.writableDatabase.delete("retail_cache","owner_id=? AND negocio_id=? AND kind=?",
            arrayOf(owner,business.toString(),"sale_applied:$request"))
        db.completePending(db.readPending().single())
        assertEquals(id,db.saveSaleLocal(business,owner,sale(),BigDecimal("20")))
        assertTrue(db.readPending().isEmpty())
        assertEquals(4,db.branchVariants(owner,business,3).single().stock_actual)
    }

    @Test fun durableSaleIdentityIsScopedToItsOwner() {
        db.saveSaleLocal(business,owner,sale(),BigDecimal("20"))
        db.completePending(db.readPending().single())
        val other="other-owner"
        db.saveBranchVariants(other,business,3,listOf(VarianteDto(id=11,producto_id=1,
            sku="BOT-38-NEG",stock_actual=6,stock_total=6,precio_costo=5.0,
            precio_venta=10.0,sucursal_id=3)))
        db.saveSaleLocal(business,other,sale(),BigDecimal("20"))
        assertEquals(other,db.readPending().single().ownerId)
        assertEquals(4,db.branchVariants(other,business,3).single().stock_actual)
        assertEquals(4,db.branchVariants(owner,business,3).single().stock_actual)
    }

    @Test fun explicitlyCancelledUnsentSaleCanBeSavedAgainWithItsEffectsAppliedOnce() {
        val id=db.saveSaleLocal(business,owner,sale(),BigDecimal("20"))
        db.cancelLocalPending(id,owner,business)
        assertEquals(6,db.branchVariants(owner,business,3).single().stock_actual)
        assertTrue(db.getDeudas(business).isEmpty())

        db.saveSaleLocal(business,owner,sale(),BigDecimal("20"))
        assertEquals(1,db.readPending().size)
        assertEquals(4,db.branchVariants(owner,business,3).single().stock_actual)
        assertEquals(20.0,db.getResumenDia(owner,business,date)!!.ventas,0.0)
        assertEquals(20.0,db.getDeudas(business).single().saldo!!,0.0)
    }
}
