package com.example.dajho

import kotlinx.serialization.json.*
import java.time.LocalDate

/** Record only the account-scoped summaries that this operation will actually change. */
internal fun DajhoDatabase.summaryEffects(owner:String,business:Long,date:String,applied:Boolean,next:Boolean=false):JsonObject =
    buildJsonObject {
        put("summary_owner",owner);put("summary_applied",applied)
        if(applied) {
            put("summary",getResumenDia(owner,business,date)?.let {ScreenArgs.json.encodeToJsonElement(it)} ?: JsonNull)
            put("summary_confirmed",retailCache(owner,business,"daily_summary_confirmed_v1:$date")=="true")
            if(next) {
                val tomorrow=LocalDate.parse(date).plusDays(1).toString()
                put("next_date",tomorrow)
                put("next_summary",getResumenDia(owner,business,tomorrow)?.let {ScreenArgs.json.encodeToJsonElement(it)} ?: JsonNull)
                put("next_confirmed",retailCache(owner,business,"daily_summary_confirmed_v1:$tomorrow")=="true")
            }
        }
    }

internal fun DajhoDatabase.restoreSummaryEffects(owner:String,business:Long,effects:JsonObject) {
    if(effects["summary_applied"]?.jsonPrimitive?.booleanOrNull!=true) return
    require(effects["summary_owner"]?.jsonPrimitive?.contentOrNull==owner) { "El resumen histórico requiere revisión de su cuenta" }
    fun restore(date:String,key:String,confirmedKey:String) {
        val summary=effects[key] as? JsonObject
        if(summary==null) deleteResumenDia(owner,business,date)
        else saveResumenDia(owner,business,date,summary.getValue("ventas").jsonPrimitive.double,
            summary.getValue("ayer").jsonPrimitive.double,summary.getValue("gastos").jsonPrimitive.double,
            effects[confirmedKey]?.jsonPrimitive?.booleanOrNull==true)
    }
    restore(effects.getValue("date").jsonPrimitive.content,"summary","summary_confirmed")
    effects["next_date"]?.jsonPrimitive?.contentOrNull?.let {restore(it,"next_summary","next_confirmed")}
}
