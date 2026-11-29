package com.example.dajho

import android.app.Application
import android.content.Context
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlinx.serialization.json.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class LocalBalanceStorageTest {
    private lateinit var context:Context
    private lateinit var db:DajhoDatabase
    private lateinit var name:String
    @Before fun open() {
        context=RuntimeEnvironment.getApplication()
        name="balance-${java.util.UUID.randomUUID()}.db"
        db=DajhoDatabase.forTesting(context,name)
    }
    @After fun close() {db.close();context.deleteDatabase(name)}
    @Test fun acknowledgedExpenseSurvivesProcessRestartUntilRemoteSnapshotReconcilesIt() {
        val data=buildJsonObject {put("categoria","Arriendo");put("monto",5);put("fecha","2026-11-20");put("metodo","efectivo")}
        db.saveExpenseLocal(7,"a",data,"expense")
        val item=db.readPending().single()
        db.atomic {db.retainSyncedBalanceOperation(item);db.completePending(item)}
        db.close();db=DajhoDatabase.forTesting(context,name)
        assertTrue(db.readPending().isEmpty())
        val retained=db.retainedBalanceOperations("a",7)
        assertEquals(1,retained.size)
        val empty=BalanceSnapshot(BalanceNegocioDto(0.0,0.0,emptyList()))
        val result=LocalBalance.compose(empty,db.readPending(),retained,7,"a")
        assertEquals(5.0,result.egresos,0.0)
        assertTrue(result.movimientos.single().titulo.contains("confirmada"))
        assertTrue(db.retainedBalanceOperations("b",7).isEmpty())
        assertTrue(db.retainedBalanceOperations("a",8).isEmpty())
        db.clearRetainedBalanceOperations("a",7)
        assertTrue(db.retainedBalanceOperations("a",7).isEmpty())
    }
    @Test fun cancelledUnsentExpenseIsNotRetainedAsAnAcknowledgedPayment() {
        val data=buildJsonObject {put("categoria","Arriendo");put("monto",5);put("fecha","2026-11-20");put("metodo","efectivo")}
        val id=db.saveExpenseLocal(7,"a",data,"cancelled")
        db.cancelLocalPending(id,"a",7)
        assertTrue(db.retainedBalanceOperations("a",7).isEmpty())
        val result=LocalBalance.compose(BalanceSnapshot(BalanceNegocioDto(0.0,0.0,emptyList())),db.readPending(),db.retainedBalanceOperations("a",7),7,"a")
        assertEquals(0.0,result.egresos,0.0)
    }
}
