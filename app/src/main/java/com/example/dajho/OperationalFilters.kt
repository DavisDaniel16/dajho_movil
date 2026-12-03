package com.example.dajho

import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.math.BigDecimal

object OperationalFilters {
    val debtLabels=listOf("Pendientes","Vencidas","Vencen en 7 días","Sin vencimiento","Pagadas","Todas")
    fun validatePeriod(from:String?,to:String?) {
        val start=from?.let(LocalDate::parse);val end=to?.let(LocalDate::parse)
        require(start==null || end==null || start<=end) { "La fecha inicial debe ser anterior o igual a la final" }
    }
    private fun businessDate(raw:String):LocalDate? = runCatching {
        if(raw.length==10) LocalDate.parse(raw)
        else OffsetDateTime.parse(raw).atZoneSameInstant(ZoneId.of("America/Guayaquil")).toLocalDate()
    }.getOrNull()
    fun balance(rows:List<MovimientoDto>,from:String?,to:String?,method:String?,kind:String?,user:String?,client:Long?,supplier:Long?=null):List<MovimientoDto> {
        validatePeriod(from,to)
        return rows.filter {
            val date=businessDate(it.fecha)?.toString()
            ((from==null && to==null) || date!=null) &&
                (from==null || date!!>=from) && (to==null || date!!<=to) &&
                (method==null || it.metodo?.split(",")?.map(String::trim)?.contains(method)==true) &&
                (kind==null || it.tipo==kind) && (user==null || it.usuario_id==user) &&
                (client==null || it.cliente_id==client) && (supplier==null || it.proveedor_id==supplier)
        }
    }
    /** Totals derive from exactly the displayed receipt movements; fiado is never converted into cash here. */
    fun balanceTotals(rows:List<MovimientoDto>):BalanceNegocioDto {
        fun total(kind:String)=rows.filter {it.tipo==kind}.fold(BigDecimal.ZERO) {sum,row ->sum+Money.decimal(row.monto)}.toDouble()
        return BalanceNegocioDto(total("ingreso"),total("egreso"),rows)
    }
    private fun matchesDebt(balance:Double,state:String?,due:LocalDate?,aging:Int,today:LocalDate):Boolean {
        val cancelled=state in setOf("anulado","anulada","cancelado","cancelada")
        val pending=balance>0 && !cancelled && state !in setOf("pagado","pagada")
        return when(aging) {
            0 ->pending
            1 ->pending && due!=null && due<today
            2 ->pending && due!=null && due>=today && due<=today.plusDays(7)
            3 ->pending && due==null
            4 ->!cancelled && balance==0.0
            5 ->true
            else ->error("Filtro de vencimiento inválido")
        }
    }
    fun debts(rows:List<DeudaDto>,query:String,aging:Int,today:LocalDate=RetailDates.today()):List<DeudaDto> = rows.filter {
        val due=it.fecha_vencimiento?.let {date ->runCatching {LocalDate.parse(date)}.getOrNull()}
        listOfNotNull(it.cliente?.nombre,it.cliente?.telefono).joinToString(" ").contains(query.trim(),ignoreCase=true) &&
            matchesDebt(it.saldo ?: 0.0,it.estado,due,aging,today)
    }.sortedBy {it.fecha_vencimiento ?: "9999"}
    fun payables(rows:List<PayableDto>,query:String,aging:Int,today:LocalDate=RetailDates.today()):List<PayableDto> = rows.filter {
        val due=it.vencimiento?.let {date ->runCatching {LocalDate.parse(date)}.getOrNull()}
        listOfNotNull(it.proveedor_nombre,it.concepto,it.categoria).joinToString(" ").contains(query.trim(),ignoreCase=true) &&
            matchesDebt(it.saldo,it.estado,due,aging,today)
    }.sortedWith(compareBy<PayableDto> {it.vencimiento ?: "9999"}.thenBy {it.proveedor_nombre})
}
