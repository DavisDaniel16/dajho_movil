package com.example.dajho

import android.content.Context
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import java.time.Instant

data class ReportQuery(
    val period: ReportPeriod, val employee: String? = null,
    val product: Long? = null, val method: String? = null
)
@Serializable data class ReportSnapshot(
    val current: BusinessReport, val previous: BusinessReport? = null, val generatedAt: String
)
data class LoadedReport(val snapshot: ReportSnapshot, val offline: Boolean)

class BusinessReportRepository(private val context: Context) {
    suspend fun cached(business: Long, query: ReportQuery): LoadedReport? = withContext(Dispatchers.IO) {
        val account=SyncManager.ownerFor(business)
        val key="reporte_v1_${account}_${query.period.start}_${query.period.end}_${query.employee}_${query.product}_${query.method}"
        DajhoDatabase.getInstance(context).getGestionItems(business,key)?.let {
            LoadedReport(ScreenArgs.json.decodeFromString<ReportSnapshot>(it),!context.hasInternetConnection())
        }
    }

    suspend fun load(business: Long, query: ReportQuery): LoadedReport = withContext(Dispatchers.IO) {
        val account = SyncManager.ownerFor(business)
        val db = DajhoDatabase.getInstance(context)
        val key = "reporte_v1_${account}_${query.period.start}_${query.period.end}_${query.employee}_${query.product}_${query.method}"
        if (!context.hasInternetConnection()) {
            val cached = db.getGestionItems(business, key)
                ?: error("No hay un reporte guardado para estos filtros. Conéctate para generarlo.")
            return@withContext LoadedReport(ScreenArgs.json.decodeFromString<ReportSnapshot>(cached), true)
        }
        suspend fun fetch(period: ReportPeriod): BusinessReport =
            SupabaseModule.client.postgrest.rpc("reporte_negocio", buildJsonObject {
                put("p_negocio", business)
                period.start?.let { put("p_desde", it.toString()) }
                period.end?.let { put("p_hasta", it.toString()) }
                query.employee?.let { put("p_usuario", it) }
                query.product?.let { put("p_producto", it) }
                query.method?.let { put("p_metodo", it) }
            }).decodeAs<BusinessReport>()
        val snapshot = coroutineScope {
            val current = async { fetch(query.period) }
            val previous = query.period.previous()?.let { async { fetch(it) } }
            ReportSnapshot(current.await(), previous?.await(), Instant.now().toString())
        }
        require(SyncManager.ownerFor(business)==account) { "La cuenta cambió" }
        db.saveGestionItems(business, key, ScreenArgs.json.encodeToString(snapshot))
        LoadedReport(snapshot, false)
    }
}
