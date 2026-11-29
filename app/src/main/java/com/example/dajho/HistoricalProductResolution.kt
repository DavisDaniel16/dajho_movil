package com.example.dajho

import android.content.ContentValues
import android.content.Context
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import java.time.Instant

internal data class HistoricalProductReview(
    val item: PendingSyncItem,
    val remote: JsonObject?,
    val effectsJson: String?,
    val inspectedAt: Long,
    val differences: List<String>,
    val blockers: List<String>,
    val newerRemoteEvidence: Boolean,
    val scopeVersion: Long? = null
) {
    val canResolve: Boolean get() = differences.isEmpty() && blockers.isEmpty()
    val explanation: String get() = buildString {
        append("La coincidencia del estado actual no demuestra que esta solicitud histórica se ejecutó. ")
        append("La resolución solo registra que el estado solicitado está satisfecho al comprobarlo.")
        if (newerRemoteEvidence) append(" Existe una actualización posterior a la creación local; su fecha no acredita quién la realizó.")
        else append(" No hay evidencia suficiente para atribuir cambios posteriores a esta solicitud.")
    }
}

/** Resolve the observed state explicitly; never infer receipt of a non-idempotent void RPC. */
internal object HistoricalProductResolution {
    const val RESOLVED_STATE = "resuelta_estado_satisfecho"

    fun assess(
        item: PendingSyncItem,
        owner: String,
        business: Long,
        membership: JsonObject?,
        remote: JsonObject?,
        pending: List<PendingSyncItem>,
        effectsJson: String?,
        inspectedAt: Long = System.currentTimeMillis()
    ): HistoricalProductReview {
        val blockers = mutableListOf<String>()
        val differences = mutableListOf<String>()
        if (item.ownerId != owner || item.negocioId != business || owner.isBlank())
            blockers += "La operación pertenece a otra cuenta o negocio."
        if (item.tipo != "editar_producto" || item.status != "requiere_revision")
            blockers += "Esta operación no admite la resolución de estado histórico."
        val authorized = runCatching {
            membership?.get("usuario_id")?.jsonPrimitive?.contentOrNull == owner &&
                membership["negocio_id"]?.jsonPrimitive?.longOrNull == business &&
                membership["rol"]?.jsonPrimitive?.contentOrNull == "propietario" &&
                membership["activo"]?.jsonPrimitive?.booleanOrNull == true
        }.getOrDefault(false)
        if (!authorized) blockers += "Se requiere una membresía remota activa de propietario."
        // Older editar_producto rows have no effects_json. Its verified RPC only edits metadata.
        if (effectsJson != null && runCatching {
                ScreenArgs.json.parseToJsonElement(effectsJson).jsonObject == buildJsonObject { put("no_local_effects", true) }
            }.getOrDefault(false).not()) blockers += "Los efectos locales requieren revisión manual."
        if (pending.any { it.id != item.id && PendingResourcePolicy.isActive(it) && PendingResourcePolicy.conflicts(item, it) })
            blockers += "Hay otras operaciones que dependen de este mismo recurso."

        var newerEvidence = false
        try {
            val payload = ScreenArgs.json.parseToJsonElement(item.payloadJson).jsonObject
            require(payload.getValue("p_negocio").jsonPrimitive.long == business)
            val product = payload.getValue("p_producto").jsonPrimitive.long
            require(product > 0)
            require(remote != null && remote.getValue("id").jsonPrimitive.long == product &&
                remote.getValue("negocio_id").jsonPrimitive.long == business)
            fun text(data: JsonObject, key: String): String? {
                val value = data.getValue(key)
                if (value == JsonNull) return null
                return value.jsonPrimitive.content.trim(' ').ifEmpty { null }
            }
            fun id(data: JsonObject, key: String): Long? {
                val value = data.getValue(key)
                return if (value == JsonNull) null else value.jsonPrimitive.long
            }
            require(text(payload, "p_nombre") != null)
            if (text(payload, "p_nombre") != text(remote, "nombre")) differences += "nombre"
            if (text(payload, "p_marca") != text(remote, "marca")) differences += "marca"
            if (id(payload, "p_categoria") != id(remote, "categoria_id")) differences += "categoría"
            if (id(payload, "p_temporada") != id(remote, "temporada_id")) differences += "temporada"
            newerEvidence = remote["updated_at"]?.jsonPrimitive?.contentOrNull?.let {
                runCatching { Instant.parse(it).toEpochMilli() > item.createdAt }.getOrDefault(false)
            } ?: false
        } catch (_: Exception) {
            blockers += "Faltan datos verificables del producto o el formato de la solicitud es inválido."
        }
        return HistoricalProductReview(item, remote, effectsJson, inspectedAt, differences, blockers, newerEvidence)
    }

    /** Retain the row and the original error/payload. Resolved rows are terminal for queue selection. */
    fun persist(db: DajhoDatabase, review: HistoricalProductReview, owner: String, business: Long) = db.atomic {
        require(review.canResolve && review.item.ownerId == owner && review.item.negocioId == business) { "La revisión no permite resolver esta operación." }
        val original = db.readPending().firstOrNull { it.id == review.item.id }
        require(original == review.item) { "La operación cambió. Comprueba de nuevo su estado." }
        val effects = db.readableDatabase.rawQuery(
            "SELECT effects_json FROM pending_sync WHERE id=? AND owner_id=? AND negocio_id=?",
            arrayOf(original.id.toString(), owner, business.toString())
        ).use { if (it.moveToFirst()) it.getString(0) else null }
        require(effects == review.effectsJson) { "Los efectos locales cambiaron. Comprueba de nuevo." }
        require(db.readPending().none { it.id != original.id && PendingResourcePolicy.isActive(it) && PendingResourcePolicy.conflicts(original, it) }) {
            "Hay nuevas operaciones dependientes. Revisa su orden antes de resolver."
        }
        db.saveRetailCache(owner, business, "product_resolution:${original.id}", buildJsonObject {
            put("resolution", RESOLVED_STATE); put("actor", owner); put("negocio_id", business)
            put("observed_at", review.inspectedAt); put("resolved_at", System.currentTimeMillis())
            put("execution_proven", false); put("explanation", review.explanation)
            put("remote", review.remote ?: JsonNull)
            put("original", buildJsonObject {
                put("id", original.id); put("owner_id", original.ownerId); put("negocio_id", original.negocioId)
                put("tipo", original.tipo); put("payload_json", original.payloadJson); put("request_id", original.requestId)
                put("created_at", original.createdAt); put("state", original.status); put("last_error", original.lastError)
                put("attempts", original.attempts); put("next_retry", original.nextRetry); put("effects_json", effects)
            })
        }.toString())
        check(db.writableDatabase.update("pending_sync", ContentValues().apply {
            put("state", RESOLVED_STATE)
        }, "id=? AND owner_id=? AND negocio_id=? AND state='requiere_revision'",
            arrayOf(original.id.toString(), owner, business.toString())) == 1)
    }
}

internal object HistoricalProductResolutionService {
    private suspend fun requireScope(owner: String, business: Long, expectedVersion: Long) {
        if (SessionAccess.localUser()?.id != owner || BusinessSession.localUserId != owner ||
            BusinessSession.selectedId != business || BusinessSession.scopeVersion != expectedVersion) {
            throw CancellationException("La cuenta o el negocio cambió. Vuelve a abrir la revisión.")
        }
    }

    suspend fun inspect(context: Context, item: PendingSyncItem, owner: String, business: Long): HistoricalProductReview =
        SyncManager.withSyncPaused { read(context, item, owner, business) }

    private suspend fun read(context: Context, item: PendingSyncItem, owner: String, business: Long): HistoricalProductReview = withContext(Dispatchers.IO) {
        val version = BusinessSession.scopeVersion
        requireScope(owner, business, version)
        require(context.hasInternetConnection()) { "Conéctate para verificar la autorización y el producto remoto." }
        val db = DajhoDatabase.getInstance(context)
        require(db.readPending().firstOrNull { it.id == item.id } == item) { "La operación cambió. Vuelve a abrir la revisión." }
        val membership = SupabaseModule.client.from("negocio_usuario").select(Columns.raw("usuario_id,negocio_id,rol,activo")) {
            filter { eq("usuario_id", owner); eq("negocio_id", business); eq("activo", true) }
        }.decodeList<JsonObject>().singleOrNull()
        requireScope(owner, business, version)
        val productId = ScreenArgs.json.parseToJsonElement(item.payloadJson).jsonObject.getValue("p_producto").jsonPrimitive.long
        val product = SupabaseModule.client.from("producto").select {
            filter { eq("id", productId); eq("negocio_id", business) }
        }.decodeList<JsonObject>().singleOrNull()?.let { row ->
            JsonObject(row.filterKeys { it in setOf("id", "negocio_id", "nombre", "marca", "categoria_id", "temporada_id", "updated_at") })
        }
        requireScope(owner, business, version)
        val effects = db.readableDatabase.rawQuery("SELECT effects_json FROM pending_sync WHERE id=? AND owner_id=? AND negocio_id=?",
            arrayOf(item.id.toString(), owner, business.toString())).use { if (it.moveToFirst()) it.getString(0) else null }
        HistoricalProductResolution.assess(item, owner, business, membership, product, db.readPending(), effects).copy(scopeVersion = version)
    }

    suspend fun resolve(context: Context, preview: HistoricalProductReview, owner: String, business: Long) =
        SyncManager.withSyncPaused {
            val version = preview.scopeVersion ?: throw CancellationException("Vuelve a comprobar el estado remoto de la operación.")
            requireScope(owner, business, version)
            val fresh = read(context, preview.item, owner, business)
            requireScope(owner, business, version)
            if (fresh.scopeVersion != version) throw CancellationException("La cuenta o el negocio cambió durante la revisión.")
            require(fresh.remote == preview.remote && fresh.canResolve) { "El estado remoto cambió o hay un conflicto. Comprueba de nuevo." }
            withContext(Dispatchers.IO) {
                requireScope(owner, business, version)
                HistoricalProductResolution.persist(DajhoDatabase.getInstance(context), fresh, owner, business)
            }
            SyncManager.notifyChanged()
        }
}
