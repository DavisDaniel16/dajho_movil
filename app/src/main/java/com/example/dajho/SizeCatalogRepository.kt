package com.example.dajho

import android.content.Context
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import java.util.UUID

@Serializable
data class TallaConfigItem(
    val id: String = UUID.randomUUID().toString(),
    val negocio_id: Long,
    val tipo: String, // "ropa" or "calzado"
    val nombre: String,
    val activo: Boolean = true,
    val orden: Int = 0,
    val version: Int = 0 // 0 for unconfirmed local items, 1..N for server-confirmed items
)

object SizeCatalogRepository {

    /**
     * Centralized Feature Flag for Remote Size Sync.
     * Set to FALSE by default until the remote Supabase migration (20261203_configuracion_tallas.sql)
     * is authorized and deployed on the remote backend.
     */
    @Volatile
    var ENABLE_REMOTE_SIZE_SYNC: Boolean = false

    val DEFAULT_ROPA = listOf("XS", "S", "M", "L", "XL", "XXL", "Única")
    val DEFAULT_CALZADO = (34..45).map { it.toString() }

    private val standardApparelOrder = mapOf(
        "XS" to 1, "S" to 2, "M" to 3, "L" to 4, "XL" to 5,
        "XXL" to 6, "2XL" to 6, "3XL" to 7, "4XL" to 8, "5XL" to 9,
        "ÚNICA" to 100, "UNICA" to 100, "SIN TALLA" to 101
    )

    val sizeComparator = Comparator<TallaConfigItem> { t1, t2 ->
        val n1 = ClothingFootwearHelper.normalizeTalla(t1.nombre)
        val n2 = ClothingFootwearHelper.normalizeTalla(t2.nombre)

        val num1 = n1.replace(',', '.').toDoubleOrNull()
        val num2 = n2.replace(',', '.').toDoubleOrNull()

        if (num1 != null && num2 != null) {
            num1.compareTo(num2)
        } else {
            val ord1 = standardApparelOrder[n1.uppercase()] ?: 50
            val ord2 = standardApparelOrder[n2.uppercase()] ?: 50
            if (ord1 != ord2) {
                ord1.compareTo(ord2)
            } else {
                n1.compareTo(n2, ignoreCase = true)
            }
        }
    }

    fun getActiveSizes(context: Context, negocioId: Long, isCalzado: Boolean): List<String> {
        val tipoFiltro = if (isCalzado) "calzado" else "ropa"
        val all = loadSizes(context, negocioId)
        val activeItems = all.filter { it.tipo.equals(tipoFiltro, ignoreCase = true) && it.activo }
        return activeItems.sortedWith(sizeComparator)
            .map { ClothingFootwearHelper.normalizeTalla(it.nombre) }
            .distinct()
    }

    fun loadSizesForUser(context: Context, userId: String, negocioId: Long): List<TallaConfigItem> {
        if (userId.isBlank()) {
            return buildDefaultSizes(negocioId)
        }
        val db = DajhoDatabase.getInstance(context)
        val cachedJson = db.getGestionItems(userId, negocioId, "configuracion_tallas")

        var list: List<TallaConfigItem> = if (cachedJson != null) {
            try {
                val array = ScreenArgs.json.parseToJsonElement(cachedJson).jsonArray
                array.map { ScreenArgs.json.decodeFromJsonElement(TallaConfigItem.serializer(), it) }
            } catch (_: Exception) {
                buildDefaultSizes(negocioId)
            }
        } else {
            buildDefaultSizes(negocioId)
        }

        // Discover custom sizes present in local catalog variants for this negocio & user
        val catalogJson = db.getGestionItems(userId, negocioId, "catalogo")
        if (catalogJson != null) {
            runCatching {
                val element = ScreenArgs.json.parseToJsonElement(catalogJson)
                val variants = if (element is JsonArray) {
                    element.mapNotNull { runCatching { ScreenArgs.json.decodeFromJsonElement(VarianteDto.serializer(), it) }.getOrNull() }
                } else emptyList()

                val existingNames = list.map { ClothingFootwearHelper.normalizeTalla(it.nombre).lowercase() }.toSet()
                val extraItems = mutableListOf<TallaConfigItem>()

                variants.forEach { v ->
                    val rawTalla = v.talla.orEmpty().trim()
                    if (rawTalla.isNotBlank()) {
                        val norm = ClothingFootwearHelper.normalizeTalla(rawTalla)
                        if (norm.lowercase() !in existingNames && extraItems.none { it.nombre.equals(norm, ignoreCase = true) }) {
                            val isNum = norm.replace(',', '.').toDoubleOrNull() != null
                            val tipo = if (isNum) "calzado" else "ropa"
                            // Do not add "Única" or "Sin talla" to footwear catalog
                            if (!(tipo == "calzado" && (norm.equals("Única", ignoreCase = true) || norm.equals("Sin talla", ignoreCase = true)))) {
                                extraItems.add(TallaConfigItem(negocio_id = negocioId, tipo = tipo, nombre = norm, activo = true, orden = 999, version = 0))
                            }
                        }
                    }
                }
                if (extraItems.isNotEmpty()) {
                    list = list + extraItems
                }
            }
        }

        // Deduplicate by normalized (tipo + nombre)
        val deduped = mutableListOf<TallaConfigItem>()
        list.forEach { item ->
            val norm = ClothingFootwearHelper.normalizeTalla(item.nombre)
            val normalizedItem = item.copy(nombre = norm)
            val idx = deduped.indexOfFirst { it.tipo.lowercase() == normalizedItem.tipo.lowercase() && it.nombre.equals(norm, ignoreCase = true) }
            if (idx < 0) {
                deduped.add(normalizedItem)
            } else {
                val existing = deduped[idx]
                if (normalizedItem.version > existing.version || (normalizedItem.activo && !existing.activo)) {
                    deduped[idx] = normalizedItem
                }
            }
        }

        if (cachedJson == null) {
            db.saveGestionItems(userId, negocioId, "configuracion_tallas", ScreenArgs.json.encodeToString(deduped))
        }

        return deduped
    }

    fun loadSizes(context: Context, negocioId: Long): List<TallaConfigItem> {
        val userId = BusinessSession.localUserId.orEmpty()
        return loadSizesForUser(context, userId, negocioId)
    }

    suspend fun refreshRemote(context: Context, negocioId: Long): List<TallaConfigItem> {
        val capturedUserId = SessionAccess.localUser()?.id ?: BusinessSession.localUserId
        if (capturedUserId.isNullOrBlank()) {
            return emptyList()
        }

        // If remote size sync feature flag is disabled, return local sizes immediately without network RPC calls
        if (!ENABLE_REMOTE_SIZE_SYNC) {
            return loadSizesForUser(context, capturedUserId, negocioId)
        }

        val db = DajhoDatabase.getInstance(context)

        if (context.hasInternetConnection()) {
            try {
                val remoteList = SupabaseModule.client.postgrest.rpc(
                    "obtener_tallas_config",
                    buildJsonObject { put("p_negocio", negocioId) }
                ).decodeAs<List<TallaConfigItem>>()

                val currentUserId = SessionAccess.localUser()?.id ?: BusinessSession.localUserId
                if (currentUserId != capturedUserId) {
                    // Session changed mid-operation; discard remote result to prevent cross-account leakage
                    return emptyList()
                }

                if (remoteList.isNotEmpty()) {
                    val localList = loadSizesForUser(context, capturedUserId, negocioId)
                    val merged = mergeSizes(context, negocioId, capturedUserId, localList, remoteList)
                    val jsonStr = ScreenArgs.json.encodeToString(merged)
                    db.saveGestionItems(capturedUserId, negocioId, "configuracion_tallas", jsonStr)
                    return merged
                }
            } catch (_: Exception) {
                // Remote RPC not yet deployed or temporary network issue; retain local
            }
        }
        return loadSizesForUser(context, capturedUserId, negocioId)
    }

    private fun mergeSizes(
        context: Context,
        negocioId: Long,
        ownerId: String,
        local: List<TallaConfigItem>,
        remote: List<TallaConfigItem>
    ): List<TallaConfigItem> {
        val db = DajhoDatabase.getInstance(context)
        val pendingTypes = db.readPending().filter {
            it.ownerId == ownerId && it.negocioId == negocioId && it.tipo == "guardar_talla_config"
        }.mapNotNull { p ->
            runCatching {
                val payload = ScreenArgs.json.parseToJsonElement(p.payloadJson).jsonObject
                val t = payload["p_tipo"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                val n = payload["p_nombre"]?.jsonPrimitive?.contentOrNull.orEmpty()
                "$t:${ClothingFootwearHelper.normalizeTalla(n).lowercase()}"
            }.getOrNull()
        }.toSet()

        val map = local.associateBy { "${it.tipo.lowercase()}:${ClothingFootwearHelper.normalizeTalla(it.nombre).lowercase()}" }.toMutableMap()
        remote.forEach { rem ->
            val key = "${rem.tipo.lowercase()}:${ClothingFootwearHelper.normalizeTalla(rem.nombre).lowercase()}"
            val loc = map[key]
            if (loc == null) {
                map[key] = rem
            } else {
                val hasPending = key in pendingTypes
                map[key] = loc.copy(
                    id = rem.id,
                    version = rem.version,
                    activo = if (hasPending) loc.activo else (if (rem.version > loc.version) rem.activo else loc.activo)
                )
            }
        }
        return map.values.toList()
    }

    fun saveSizes(
        context: Context,
        negocioId: Long,
        items: List<TallaConfigItem>,
        ownerId: String,
        syncItems: List<TallaConfigItem> = emptyList()
    ) {
        require(BusinessSession.localUserId == ownerId) {"La cuenta cambió; vuelve a abrir la configuración"}
        require(BusinessSession.cachedFor(ownerId)?.any {it.negocio_id == negocioId && it.rol == "propietario"} == true) {"Solo el propietario puede configurar tallas"}
        require(items.all {it.negocio_id == negocioId && it.tipo in setOf("ropa", "calzado") && it.nombre.isNotBlank()}) {"Revisa el negocio y el tipo de las tallas"}

        val db = DajhoDatabase.getInstance(context)
        val jsonStr = ScreenArgs.json.encodeToString(items)

        db.atomic {
            db.saveGestionItems(ownerId, negocioId, "configuracion_tallas", jsonStr)

            if (ENABLE_REMOTE_SIZE_SYNC) {
                val pendingList = db.readPending().filter {
                    it.ownerId == ownerId && it.negocioId == negocioId && it.tipo == "guardar_talla_config" && it.status == "pendiente" && it.attempts == 0
                }

                syncItems.forEach { item ->
                    val normName = ClothingFootwearHelper.normalizeTalla(item.nombre)
                    val existingPending = pendingList.firstOrNull { p ->
                        runCatching {
                            val payload = ScreenArgs.json.parseToJsonElement(p.payloadJson).jsonObject
                            val pTipo = payload["p_tipo"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                            val pNombre = payload["p_nombre"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            pTipo == item.tipo.lowercase() && ClothingFootwearHelper.normalizeTalla(pNombre).equals(normName, ignoreCase = true)
                        }.getOrDefault(false)
                    }

                    var updated = false
                    if (existingPending != null) {
                        val updatedPayload = buildJsonObject {
                            put("p_negocio", negocioId)
                            put("p_solicitud", existingPending.requestId)
                            put("p_tipo", item.tipo.lowercase())
                            put("p_nombre", normName)
                            put("p_activo", item.activo)
                            put("p_orden", item.orden)
                            put("p_version", item.version)
                        }
                        val rows = db.updatePendingPayload(existingPending.id, ownerId, negocioId, "guardar_talla_config", updatedPayload.toString())
                        if (rows > 0) {
                            updated = true
                        }
                    }

                    if (!updated) {
                        val requestId = UUID.randomUUID().toString()
                        val payload = buildJsonObject {
                            put("p_negocio", negocioId)
                            put("p_solicitud", requestId)
                            put("p_tipo", item.tipo.lowercase())
                            put("p_nombre", normName)
                            put("p_activo", item.activo)
                            put("p_orden", item.orden)
                            put("p_version", item.version)
                        }
                        db.insertOwnedPending(negocioId, "guardar_talla_config", payload.toString(), requestId, ownerId, "{\"no_local_effects\":true}")
                    }
                }
            }
        }

        if (ENABLE_REMOTE_SIZE_SYNC && syncItems.isNotEmpty()) {
            SyncManager.notifyChanged()
            SyncManager.triggerSync(context)
        }
    }

    fun addSize(context: Context, negocioId: Long, tipo: String, nombreInput: String, ownerId: String): Boolean {
        val norm = ClothingFootwearHelper.normalizeTalla(nombreInput)
        val valRes = ProductValidator.validateTalla(norm)
        if (valRes is ProductValidator.ValidationResult.Error) return false

        val tipoNorm = tipo.lowercase()
        if (tipoNorm == "calzado" && (norm.equals("Única", ignoreCase = true) || norm.equals("Sin talla", ignoreCase = true))) {
            return false
        }

        val current = loadSizesForUser(context, ownerId, negocioId).toMutableList()
        val modifiedItem: TallaConfigItem

        if (current.any { it.tipo.lowercase() == tipoNorm && it.nombre.equals(norm, ignoreCase = true) }) {
            val index = current.indexOfFirst { it.tipo.lowercase() == tipoNorm && it.nombre.equals(norm, ignoreCase = true) }
            val existing = current[index]
            modifiedItem = existing.copy(activo = true)
            current[index] = modifiedItem
        } else {
            modifiedItem = TallaConfigItem(
                negocio_id = negocioId,
                tipo = tipoNorm,
                nombre = norm,
                activo = true,
                orden = current.size + 1,
                version = 0
            )
            current.add(modifiedItem)
        }

        saveSizes(context, negocioId, current, ownerId, syncItems = listOf(modifiedItem))
        return true
    }

    fun toggleSizeActive(context: Context, negocioId: Long, itemId: String, active: Boolean, ownerId: String) {
        val current = loadSizesForUser(context, ownerId, negocioId).toMutableList()
        val index = current.indexOfFirst { it.id == itemId }
        if (index >= 0) {
            val existing = current[index]
            val modifiedItem = existing.copy(activo = active)
            current[index] = modifiedItem
            saveSizes(context, negocioId, current, ownerId, syncItems = listOf(modifiedItem))
        }
    }

    fun setAllActive(context: Context, negocioId: Long, tipo: String, active: Boolean, ownerId: String) {
        val current = loadSizesForUser(context, ownerId, negocioId).toMutableList()
        val tipoNorm = tipo.lowercase()
        val modifiedItems = mutableListOf<TallaConfigItem>()

        val updated = current.map { item ->
            if (item.tipo.lowercase() == tipoNorm && item.activo != active) {
                val modified = item.copy(activo = active)
                modifiedItems.add(modified)
                modified
            } else {
                item
            }
        }
        saveSizes(context, negocioId, updated, ownerId, syncItems = modifiedItems)
    }

    private fun buildDefaultSizes(negocioId: Long): List<TallaConfigItem> {
        val list = mutableListOf<TallaConfigItem>()
        var order = 1
        DEFAULT_ROPA.forEach {
            list.add(TallaConfigItem(negocio_id = negocioId, tipo = "ropa", nombre = ClothingFootwearHelper.normalizeTalla(it), activo = true, orden = order++, version = 0))
        }
        DEFAULT_CALZADO.forEach {
            list.add(TallaConfigItem(negocio_id = negocioId, tipo = "calzado", nombre = ClothingFootwearHelper.normalizeTalla(it), activo = true, orden = order++, version = 0))
        }
        return list
    }
}
