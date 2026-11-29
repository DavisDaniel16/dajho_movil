package com.example.dajho

import kotlinx.serialization.json.*

/** Select independent work without discarding rejected rows or bypassing their actual dependencies. */
object SyncQueuePolicy {
    private const val ALL="*"
    private const val FINANCIAL="financial"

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
        for(item in items.filter {it.ownerId==owner && it.negocioId==business}.sortedBy {it.id}) {
            if(isLocalSizePreference(item)) continue
            if(!SizeCatalogRepository.ENABLE_REMOTE_SIZE_SYNC && item.tipo == "guardar_talla_config") continue
            val resources=resources(item)
            val dependsOnBlocked=ALL in blocked || (blocked.isNotEmpty() && ALL in resources) || resources.any {it in blocked}
            val ready=item.status !in setOf("requiere_revision","identidad_pendiente") && item.nextRetry<=now
            if(ready && !dependsOnBlocked) return item
            // Preserve transitive order: a blocked sale also holds its later financial effects.
            blocked.addAll(resources)
        }
        return null
    }

    private fun parse(item:PendingSyncItem):JsonObject? =
        runCatching {ScreenArgs.json.parseToJsonElement(item.payloadJson).jsonObject}.getOrNull()

    private fun resources(item:PendingSyncItem):Set<String> = runCatching {
        val payload=parse(item) ?: return setOf(ALL)
        val data=payload["p_datos"] as? JsonObject ?: payload
        fun id(key:String)=data[key]?.jsonPrimitive?.longOrNull ?: payload[key]?.jsonPrimitive?.longOrNull
        fun variantItems(body:JsonObject):Set<String> {
            val array=(body["p_items"] ?: body["items"]) as? JsonArray ?: return emptySet()
            val ids=array.mapNotNull {it.jsonObject["variante_id"]?.jsonPrimitive?.longOrNull}
            return if(ids.size==array.size && ids.all {it>0}) ids.map {"variant:$it"}.toSet() else setOf(ALL)
        }
        when(item.tipo) {
            "registrar_venta" -> {
                val variants=variantItems(payload)
                if(variants.isEmpty()) setOf(ALL) else variants+FINANCIAL
            }
            "registrar_venta_libre","gasto","registrar_gasto_comercio","abonar_cliente","abonar_proveedor","abono" ->setOf(FINANCIAL)
            "editar_variante","editar_variante_idempotente" ->id("p_variante")?.takeIf {it>0}?.let {setOf("variant:$it")} ?: setOf(ALL)
            "editar_producto","subir_ficha_producto" ->id("p_producto")?.takeIf {it>0}?.let {setOf("product-metadata:$it")} ?: setOf(ALL)
            "crear_producto_offline" ->setOf("new-product:${item.requestId}")
            "guardar_catalogo" ->payload["p_modulo"]?.jsonPrimitive?.contentOrNull?.let {setOf("catalog:$it")} ?: setOf(ALL)
            "guardar_talla_config" -> {
                val t = (payload["p_tipo"] ?: data["p_tipo"])?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                val n = (payload["p_nombre"] ?: data["p_nombre"])?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                if (t.isNotBlank() && n.isNotBlank()) setOf("size-config:$t:$n") else setOf("size-config")
            }
            "compra" ->variantItems(data).takeIf {it.isNotEmpty()}?.plus(FINANCIAL) ?: setOf(ALL)
            "operacion_idempotente" ->when(payload["p_tipo"]?.jsonPrimitive?.contentOrNull) {
                "gasto","abono" ->setOf(FINANCIAL)
                "compra" ->variantItems(data).takeIf {it.isNotEmpty()}?.plus(FINANCIAL) ?: setOf(ALL)
                else ->setOf(ALL)
            }
            "trasladar_stock" ->variantItems(payload).takeIf {it.isNotEmpty()} ?: setOf(ALL)
            "inventario_lote" -> {
                val array=payload["p_datos"] as? JsonArray
                val ids=array?.mapNotNull {it.jsonObject["variante_id"]?.jsonPrimitive?.longOrNull}.orEmpty()
                if(array!=null && ids.size==array.size && ids.isNotEmpty() && ids.all {it>0})
                    ids.map {"variant:$it"}.toSet() else setOf(ALL)
            }
            else ->setOf(ALL) // Unknown contracts remain conservative until inspected.
        }
    }.getOrDefault(setOf(ALL))
}
