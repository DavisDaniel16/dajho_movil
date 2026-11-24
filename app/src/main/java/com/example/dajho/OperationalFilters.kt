package com.example.dajho

import java.time.LocalDate

object OperationalFilters {
    fun balance(rows:List<MovimientoDto>,from:String?,to:String?,method:String?,kind:String?,user:String?,client:Long?,supplier:Long?=null):List<MovimientoDto> = rows.filter {
        val date=it.fecha.take(10)
        (from==null || date>=from) && (to==null || date<=to) &&
            (method==null || it.metodo?.split(", ")?.contains(method)==true) &&
            (kind==null || it.tipo==kind) && (user==null || it.usuario_id==user) && (client==null || it.cliente_id==client) && (supplier==null || it.proveedor_id==supplier)
    }
    fun debts(rows:List<DeudaDto>,query:String,aging:Int,today:LocalDate=LocalDate.now()):List<DeudaDto> = rows.filter {
        val due=it.fecha_vencimiento?.let {date ->runCatching {LocalDate.parse(date)}.getOrNull()}
        (it.saldo ?: 0.0)>0 && listOfNotNull(it.cliente?.nombre,it.cliente?.telefono).joinToString(" ").contains(query.trim(),ignoreCase=true) &&
            when(aging) {1 -> due!=null && due<today;2 ->due!=null && due>=today && due<=today.plusDays(7);3 ->due==null;else ->true}
    }.sortedBy {it.fecha_vencimiento ?: "9999"}
}
