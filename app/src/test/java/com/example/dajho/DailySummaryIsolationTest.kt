package com.example.dajho

import android.app.Application
import android.content.Context
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class DailySummaryIsolationTest {
    private lateinit var context: Context
    private lateinit var db: DajhoDatabase
    private lateinit var name: String
    @Before fun open() {
        context=RuntimeEnvironment.getApplication()
        name="summary-${UUID.randomUUID()}.db"
        db=DajhoDatabase.forTesting(context,name)
    }
    @After fun close() { db.close();context.deleteDatabase(name) }

    @Test fun sameBusinessDoesNotExposeAnotherAccountsSummary() {
        db.saveResumenDia("alice",6,"2026-11-27",145.0,10.0,5.0)
        assertNull(db.getResumenDia("bob",6,"2026-11-27"))
        db.saveResumenDia("bob",6,"2026-11-27",25.0,0.0,0.0)
        assertEquals(145.0,db.getResumenDia("alice",6,"2026-11-27")!!.ventas,0.0)
    }
    @Test fun businessAndDateAreIndependent() {
        db.saveResumenDia("alice",6,"2026-11-27",145.0,10.0,5.0)
        assertNull(db.getResumenDia("alice",7,"2026-11-27"))
        assertNull(db.getResumenDia("alice",6,"2026-11-26"))
    }
    @Test fun unidentifiedLegacyHistoryIsPreservedWithoutAssigningItToAnAccount() {
        db.saveResumenDia(6,"2026-11-27",145.0,0.0,0.0)
        assertNull(db.getResumenDia("alice",6,"2026-11-27"))
        assertEquals(145.0,db.getResumenDia(6,"2026-11-27")!!.ventas,0.0)
    }
    @Test fun previousSQLiteVersionsKeepHistoryAndGainScopedStorage() {
        db.close()
        context.deleteDatabase(name)
        val raw=context.openOrCreateDatabase(name,Context.MODE_PRIVATE,null)
        raw.execSQL("CREATE TABLE resumen_dia (negocio_id INTEGER, fecha TEXT, ventas REAL, ayer REAL, gastos REAL, PRIMARY KEY(negocio_id,fecha))")
        raw.execSQL("INSERT INTO resumen_dia VALUES(6,'2026-11-27',145,0,0)")
        raw.execSQL("CREATE TABLE pending_sync (id INTEGER PRIMARY KEY AUTOINCREMENT, negocio_id INTEGER, tipo TEXT, payload_json TEXT, request_id TEXT, created_at INTEGER)")
        raw.version=1
        raw.close()
        db=DajhoDatabase.forTesting(context,name)
        assertEquals(145.0,db.getResumenDia(6,"2026-11-27")!!.ventas,0.0)
        assertNull(db.getResumenDia("alice",6,"2026-11-27"))
        db.saveResumenDia("alice",6,"2026-11-28",30.0,0.0,0.0)
        assertEquals(30.0,db.getResumenDia("alice",6,"2026-11-28")!!.ventas,0.0)
    }
}
