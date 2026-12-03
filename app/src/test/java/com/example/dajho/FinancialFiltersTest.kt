package com.example.dajho

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class FinancialFiltersTest {
    private val day=LocalDate.of(2026,11,29)
    private fun movement(date:String="2026-11-29",method:String="efectivo",kind:String="ingreso",amount:Double=10.0)=
        MovimientoDto(titulo="Movimiento",tipo=kind,monto=amount,fecha=date,metodo=method,usuario_id="owner",cliente_id=5,proveedor_id=7)
    @Test fun dateFiltersUseBusinessTimezoneAndInclusiveBounds() {
        val row=movement(date="2026-11-30T02:00:00Z")
        assertEquals(listOf(row),OperationalFilters.balance(listOf(row),"2026-11-29","2026-11-29",null,null,null,null))
    }
    @Test fun invalidPeriodIsRejectedRatherThanPresentedAsAnEmptyBalance() {
        assertTrue(runCatching {OperationalFilters.balance(emptyList(),"2026-11-30","2026-11-29",null,null,null,null)}.isFailure)
    }
    @Test fun balanceCombinesAllDimensionsAndTotalsOnlyMatchingCashMovements() {
        val selected=movement()
        val rows=listOf(selected,movement(method="qr"),movement(kind="egreso",amount=3.0))
        val filtered=OperationalFilters.balance(rows,"2026-11-29","2026-11-29","efectivo","ingreso","owner",5,7)
        assertEquals(listOf(selected),filtered)
        assertTrue(OperationalFilters.balance(rows,null,null,null,null,"other",null).isEmpty())
        val total=OperationalFilters.balanceTotals(filtered)
        assertEquals(10.0,total.ingresos,0.0);assertEquals(0.0,total.egresos,0.0)
        val all=OperationalFilters.balanceTotals(rows)
        assertEquals(20.0,all.ingresos,0.0);assertEquals(3.0,all.egresos,0.0)
    }
    @Test fun eachDimensionFiltersIndependentlyAndEmptyTotalsAreZero() {
        val first=movement().copy(usuario_id="owner",cliente_id=5,proveedor_id=7)
        val second=movement("2026-11-28","qr","egreso",3.0).copy(usuario_id="employee",cliente_id=6,proveedor_id=8)
        val rows=listOf(first,second)
        assertEquals(listOf(first),OperationalFilters.balance(rows,"2026-11-29",null,null,null,null,null))
        assertEquals(listOf(second),OperationalFilters.balance(rows,null,"2026-11-28",null,null,null,null))
        assertEquals(listOf(second),OperationalFilters.balance(rows,null,null,"qr",null,null,null))
        assertEquals(listOf(second),OperationalFilters.balance(rows,null,null,null,"egreso",null,null))
        assertEquals(listOf(second),OperationalFilters.balance(rows,null,null,null,null,"employee",null))
        assertEquals(listOf(second),OperationalFilters.balance(rows,null,null,null,null,null,6))
        assertEquals(listOf(second),OperationalFilters.balance(rows,null,null,null,null,null,null,8))
        val none=OperationalFilters.balance(rows,null,null,null,null,null,999)
        val total=OperationalFilters.balanceTotals(none)
        assertTrue(none.isEmpty())
        assertEquals(0.0,total.ingresos,0.0)
        assertEquals(0.0,total.egresos,0.0)
    }
    @Test fun clearingReturnsAllRowsWithoutChangingTheirAmounts() {
        val rows=listOf(movement(),movement(method="qr"))
        assertEquals(rows,OperationalFilters.balance(rows,null,null,null,null,null,null))
    }
    private fun debt(id:Long,due:String?,balance:Double=10.0,state:String="pendiente")=
        DeudaDto(id=id,cliente_id=id,saldo=balance,estado=state,fecha_vencimiento=due,cliente=ClienteSimpleDto(id,"Cliente","123"))
    @Test fun receivablesExcludePaidOrCancelledFromPendingAgingAndCombineSearch() {
        val overdue=debt(1,"2026-11-28")
        val paid=debt(2,"2026-11-28",0.0,"pagado")
        val cancelled=debt(3,null,10.0,"anulado")
        assertEquals(listOf(overdue),OperationalFilters.debts(listOf(overdue,paid,cancelled),"Cliente",1,day))
        assertEquals(listOf(paid),OperationalFilters.debts(listOf(overdue,paid,cancelled),"123",4,day))
        assertTrue(OperationalFilters.debts(listOf(overdue),"missing",0,day).isEmpty())
    }
    @Test fun payablesClassifyOverdueTodaySevenDaysUndatedAndPaid() {
        fun row(id:Long,due:String?,balance:Double=10.0,state:String="pendiente")=
            PayableDto(id,6,7,proveedor_nombre="Proveedor",categoria="Mercadería",monto_original=10.0,saldo=balance,fecha="2026-11-20",vencimiento=due,estado=state)
        val overdue=row(1,"2026-11-28");val today=row(2,"2026-11-29");val seventh=row(3,"2026-12-06");val eighth=row(4,"2026-12-07")
        val undated=row(5,null);val paid=row(6,"2026-11-28",0.0,"pagado")
        val rows=listOf(overdue,today,seventh,eighth,undated,paid)
        assertEquals(listOf(overdue),OperationalFilters.payables(rows,"Proveedor",1,day))
        assertEquals(listOf(today,seventh),OperationalFilters.payables(rows,"",2,day))
        assertEquals(listOf(undated),OperationalFilters.payables(rows,"",3,day))
        assertEquals(listOf(paid),OperationalFilters.payables(rows,"",4,day))
        assertEquals(6,OperationalFilters.payables(rows,"",5,day).size)
    }
}
