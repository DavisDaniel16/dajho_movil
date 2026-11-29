package com.example.dajho

import android.content.Context
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*
import java.util.UUID

internal data class BalanceDisplay(val balance: BalanceNegocioDto, val localOnly: Boolean, val hasLocal: Boolean)

/** Server base and local effects are kept separately so reconnects cannot add the same UUID twice. */
internal object BalanceRepository {
    private const val SNAPSHOT = "balance_snapshot_v1"
    @Serializable private data class Receipt(val solicitud: String)
    @Serializable private data class SaleReceipt(val uuid_dispositivo: String)

    suspend fun load(context: Context, business: Long, owner: String): BalanceDisplay = SyncManager.withSyncPaused {
        val db = DajhoDatabase.getInstance(context)
        var snapshot = db.retailCache(owner, business, SNAPSHOT)?.let { ScreenArgs.json.decodeFromString<BalanceSnapshot>(it) }
        if (context.hasInternetConnection()) {
            try {
                val pending = db.readPending().filter { it.ownerId == owner && it.negocioId == business && LocalBalance.isMonetary(it) }
                val confirmed = confirmedRequests(business, owner, pending)
                val base = SupabaseModule.client.postgrest.rpc("balance_comercio", buildJsonObject { put("p_negocio", business) }).decodeAs<BalanceNegocioDto>()
                require(SyncManager.ownerFor(business) == owner) { "La cuenta cambió" }
                snapshot = BalanceSnapshot(base, confirmed)
                db.atomic {
                    db.saveRetailCache(owner, business, SNAPSHOT, ScreenArgs.json.encodeToString(requireNotNull(snapshot)))
                    db.clearRetainedBalanceOperations(owner, business)
                }
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                android.util.Log.w("BalanceRepository", "Se conserva el balance local: " + error.userMessage())
            }
        }
        val pending = db.readPending().filter { it.ownerId == owner && it.negocioId == business && LocalBalance.isMonetary(it) }
        val retained = db.retainedBalanceOperations(owner, business)
        val confirmed = snapshot?.confirmedRequests.orEmpty()
        val hasLocal = (pending + retained).any { it.requestId !in confirmed }
        require(snapshot != null || hasLocal) { "Conéctate una vez para cargar el balance de este negocio" }
        BalanceDisplay(
            LocalBalance.compose(snapshot ?: BalanceSnapshot(BalanceNegocioDto(0.0, 0.0, emptyList())), pending, retained, business, owner),
            localOnly=snapshot == null, hasLocal=hasLocal
        )
    }

    internal fun cached(context: Context, business: Long, owner: String): BalanceDisplay? {
        val db = DajhoDatabase.getInstance(context)
        return db.atomic {
            val snapshot = db.retailCache(owner, business, SNAPSHOT)?.let { ScreenArgs.json.decodeFromString<BalanceSnapshot>(it) }
            val pending = db.readPending().filter { it.ownerId == owner && it.negocioId == business && LocalBalance.isMonetary(it) }
            val retained = db.retainedBalanceOperations(owner, business)
            val hasLocal = (pending + retained).any { it.requestId !in snapshot?.confirmedRequests.orEmpty() }
            if (snapshot == null && !hasLocal) null
            else BalanceDisplay(LocalBalance.compose(snapshot ?: BalanceSnapshot(BalanceNegocioDto(0.0,0.0,emptyList())),
                pending, retained, business, owner), localOnly=snapshot==null, hasLocal=hasLocal)
        }
    }

    /** These SELECTs use the signed-in client and existing RLS. No operations are sent by this reader. */
    private suspend fun confirmedRequests(business: Long, owner: String, pending: List<PendingSyncItem>): Set<String> {
        val valid = pending.filter { runCatching { UUID.fromString(it.requestId) }.isSuccess }
        val result = mutableSetOf<String>()
        valid.filter { it.tipo in setOf("registrar_venta", "registrar_venta_libre") }.map { it.requestId }.distinct().chunked(100).forEach { requests ->
            result += SupabaseModule.client.from("venta").select(Columns.raw("uuid_dispositivo")) {
                filter { eq("negocio_id", business); eq("usuario_id", owner); isIn("uuid_dispositivo", requests) }
            }.decodeList<SaleReceipt>().map { it.uuid_dispositivo }
        }
        valid.filter { it.tipo !in setOf("registrar_venta", "registrar_venta_libre") }.map { it.requestId }.distinct().chunked(100).forEach { requests ->
            result += SupabaseModule.client.from("solicitud_operacion").select(Columns.raw("solicitud")) {
                filter { eq("negocio_id", business); eq("usuario_id", owner); isIn("solicitud", requests) }
            }.decodeList<Receipt>().map { it.solicitud }
        }
        return result
    }
}
