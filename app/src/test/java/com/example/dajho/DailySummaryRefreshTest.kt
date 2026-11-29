package com.example.dajho

import android.app.Application
import android.content.Context
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class DailySummaryRefreshTest {
    private lateinit var context: Context
    private lateinit var db: DajhoDatabase
    private lateinit var name: String
    private val owner="alice"
    private val date=LocalDate.parse("2026-11-27")
    @Before fun open() {
        context=RuntimeEnvironment.getApplication()
        name="summary-refresh-${UUID.randomUUID()}.db"
        db=DajhoDatabase.forTesting(context,name)
    }
    @After fun close() {db.close();context.deleteDatabase(name)}
    private fun pending(type:String="registrar_venta",day:String=date.toString(),status:String="pendiente"):PendingSyncItem {
        val request=UUID.randomUUID().toString()
        val payload=if(type=="gasto") buildJsonObject {
            put("p_negocio",6);put("p_datos",buildJsonObject {put("fecha",day);put("monto",5)})
        } else buildJsonObject {
            put("p_negocio",6);put("p_uuid_dispositivo",request);put("p_fecha_dispositivo","${day}T13:00:00-05:00")
            put("p_pagos",buildJsonArray {add(buildJsonObject {put("metodo","fiado");put("monto",45)})})
        }
        val id=db.insertOwnedPending(6,type,payload.toString(),request,owner)
        val item=db.readPending().single {it.id==id}
        if(status!="pendiente") db.markSyncFailure(item,"HTTP 500: prueba",status=="requiere_revision")
        return db.readPending().single {it.id==id}
    }
    private suspend fun refresh(confirmed:Set<String> = emptySet(), current:()->Boolean={true}, remote:suspend ()->ResumenDiaDto={ResumenDiaDto(100.0,20.0,0.0)}) =
        DailySummaryRepository.refresh(db,owner,6,date,current,{confirmed},remote)

    @Test fun metadataPendingDoesNotBlockDateWithoutCache()=runBlocking {
        db.insertOwnedPending(6,"editar_producto","{\"p_negocio\":6,\"p_producto\":78}","metadata",owner)
        assertEquals(100.0,refresh().summary.ventas,0.0)
    }
    @Test fun unrelatedDatesDoNotBlockConfirmedSummary()=runBlocking {
        pending(day="2026-11-20")
        assertTrue(refresh().confirmed)
    }
    @Test fun confirmedSaleWhoseLocalAckWasLostIsNeverAddedTwice()=runBlocking {
        val item=pending()
        db.saveResumenDia(owner,6,date.toString(),145.0,0.0,0.0)
        val value=refresh(setOf(item.requestId)){ResumenDiaDto(145.0,0.0,0.0)}
        assertEquals(145.0,value.summary.ventas,0.0)
        assertTrue(value.confirmed)
    }
    @Test fun retryAndReviewKeepLegitimateLocalEffects()=runBlocking {
        for(status in listOf("reintento","requiere_revision")) {
            db.writableDatabase.delete("pending_sync",null,null)
            pending(status=status)
            db.saveResumenDia(owner,6,date.toString(),145.0,20.0,0.0)
            val value=refresh()
            assertEquals(145.0,value.summary.ventas,0.0)
            assertFalse(value.confirmed)
        }
    }
    @Test fun nestedExpenseIsPreservedWithoutInterpretingItAsZero()=runBlocking {
        pending(type="gasto")
        db.saveResumenDia(owner,6,date.toString(),100.0,20.0,5.0)
        assertEquals(5.0,refresh().summary.gastos,0.0)
    }
    @Test fun previousDaysPendingSaleProtectsComparison()=runBlocking {
        pending(day="2026-11-26")
        db.saveResumenDia(owner,6,"2026-11-26",45.0,0.0,0.0)
        db.saveResumenDia(owner,6,date.toString(),100.0,0.0,0.0)
        val value=refresh()
        assertFalse(value.confirmed)
        assertEquals(45.0,value.summary.ayer,0.0)
    }
    @Test fun pendingWithoutOwnedCacheDoesNotInventConfirmedZero()=runBlocking {
        pending()
        assertTrue(runCatching {refresh()}.isFailure)
        assertNull(db.getResumenDia(owner,6,date.toString()))
    }
    @Test fun validZeroResponseIsConfirmed()=runBlocking {
        val value=refresh {ResumenDiaDto(0.0,0.0,0.0)}
        assertTrue(value.confirmed)
        assertEquals(0.0,value.summary.ventas,0.0)
    }
    @Test fun remoteFailureWithoutCacheDoesNotCreateZero()=runBlocking {
        assertTrue(runCatching {refresh {throw java.net.SocketTimeoutException()}}.isFailure)
        assertNull(db.getResumenDia(owner,6,date.toString()))
    }
    @Test fun accountChangedDuringRemoteReadDoesNotPersistAnything()=runBlocking {
        var active=true
        try {refresh(current={active}) {active=false;ResumenDiaDto(100.0,0.0,0.0)};fail("must cancel")}
        catch(expected:CancellationException) {}
        assertNull(db.getResumenDia(owner,6,date.toString()))
    }
    @Test fun localOperationDuringReadPreventsReplacingItsEffects()=runBlocking {
        db.saveResumenDia(owner,6,date.toString(),100.0,0.0,0.0)
        val value=refresh {
            pending()
            db.saveResumenDia(owner,6,date.toString(),145.0,0.0,0.0)
            ResumenDiaDto(100.0,0.0,0.0)
        }
        assertEquals(145.0,value.summary.ventas,0.0)
        assertFalse(value.confirmed)
    }
}
