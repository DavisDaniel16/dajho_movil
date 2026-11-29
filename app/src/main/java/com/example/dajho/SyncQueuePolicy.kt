package com.example.dajho

import kotlinx.serialization.json.*

/** Select independent work without discarding rejected rows or bypassing their actual dependencies. */
object SyncQueuePolicy {
    private const val ALL="*"

    /**
     * Historical size preferences currently have no deployed server module. Old requests stay untouched
     * for explicit reconciliation in Phase 45; selecting work must neither resend nor delete them.
     */
    fun isLocalSizePreference(item:PendingSyncItem):Boolean {
        val payload=parse(item) ?: return false
        val catalog=when(item.tipo) {
            "guardar_catalogo" ->payload
            "gestion_idempotente" ->if((payload["p_operacion"] as? JsonPrimitive)?.contentOrNull=="guardar_catalogo")
                payload["p_datos"] as? JsonObject else null
            else ->null
        }
        return (catalog?.get("p_modulo") as? JsonPrimitive)?.contentOrNull=="configuracion_tallas"
    }

    fun next(items:List<PendingSyncItem>,owner:String,business:Long,now:Long):PendingSyncItem? {
        val blocked=mutableSetOf<String>()
        for(item in items.filter {(it.ownerId==owner || it.ownerId==null) && it.negocioId==business && PendingResourcePolicy.isActive(it)}.sortedBy {it.id}) {
            if(isLocalSizePreference(item)) continue
            if(!SizeCatalogRepository.ENABLE_REMOTE_SIZE_SYNC && item.tipo == "guardar_talla_config") continue
            val resources=PendingResourcePolicy.synchronizationResources(item)
            val dependsOnBlocked=ALL in blocked || (blocked.isNotEmpty() && ALL in resources) || resources.any {it in blocked}
            val ready=item.ownerId==owner && item.status !in setOf("requiere_revision","identidad_pendiente") && item.nextRetry<=now
            if(ready && !dependsOnBlocked) return item
            // Preserve transitive order: a blocked sale also holds its later financial effects.
            blocked.addAll(resources)
        }
        return null
    }

    private fun parse(item:PendingSyncItem):JsonObject? =
        runCatching {ScreenArgs.json.parseToJsonElement(item.payloadJson).jsonObject}.getOrNull()


}
