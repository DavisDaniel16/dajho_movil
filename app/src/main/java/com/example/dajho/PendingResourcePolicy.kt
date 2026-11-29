package com.example.dajho

import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import kotlinx.serialization.json.*

enum class PendingResource { SUMMARY, CASH, STOCK, DEBTS, DOCUMENTS, PAYABLES, ALL }

/** The caller captures the account before suspending; null dimensions mean the whole resource. */
data class PendingScope(
    val owner: String,
    val business: Long,
    val resource: PendingResource,
    val branch: Long? = null,
    val entity: Long? = null,
    val date: LocalDate? = null,
    val document: String? = null
)

/** One policy for cache replacement and queue dependencies. Unknown contracts protect existing data. */
object PendingResourcePolicy {
    private val zone = ZoneId.of("America/Guayaquil")
    fun isActive(item: PendingSyncItem): Boolean =
        !item.status.startsWith("resuelta_") && item.status !in setOf("sincronizada", "cancelada")

    fun blocks(items: List<PendingSyncItem>, scope: PendingScope): Boolean {
        require(scope.owner.isNotBlank()) { "Falta la cuenta de la operación" }
        return items.any { item ->
            isActive(item) && item.negocioId == scope.business &&
                (item.ownerId == scope.owner || item.ownerId == null) && affects(item, scope)
        }
    }

    private fun parse(item: PendingSyncItem): JsonObject? =
        runCatching { ScreenArgs.json.parseToJsonElement(item.payloadJson).jsonObject }.getOrNull()

    private fun affects(item: PendingSyncItem, scope: PendingScope): Boolean {
        if (scope.resource == PendingResource.ALL) return true
        val payload = parse(item) ?: return true
        if (SyncQueuePolicy.isLocalSizePreference(item) || item.tipo == "guardar_talla_config") return false
        val data = payload["p_datos"] as? JsonObject ?: payload
        val type = if (item.tipo == "operacion_idempotente") dataType(payload) ?: return true else item.tipo
        val resources = when (type) {
            "registrar_venta", "registrar_venta_libre" -> buildSet {
                add(PendingResource.SUMMARY);add(PendingResource.CASH)
                if(type=="registrar_venta") add(PendingResource.STOCK)
                val payments=payload["p_pagos"] as? JsonArray
                if(payments==null || payments.any {primitive(it as? JsonObject ?: return@any true,"metodo")?.contentOrNull !in setOf("efectivo","transferencia","qr")}) add(PendingResource.DEBTS)
                if(payload.containsKey("_documento")) add(PendingResource.DOCUMENTS)
            }
            "gasto" -> setOf(PendingResource.SUMMARY, PendingResource.CASH)
            "registrar_gasto_comercio" -> if (primitive(data, "pagado")?.booleanOrNull == false)
                setOf(PendingResource.PAYABLES) else setOf(PendingResource.SUMMARY, PendingResource.CASH, PendingResource.PAYABLES)
            "abonar_proveedor" -> setOf(PendingResource.SUMMARY, PendingResource.CASH, PendingResource.PAYABLES)
            "abonar_cliente", "abono" -> setOf(PendingResource.CASH, PendingResource.DEBTS)
            "compra" -> setOf(PendingResource.STOCK, PendingResource.CASH)
            "editar_variante", "editar_variante_idempotente", "trasladar_stock", "inventario_lote" -> setOf(PendingResource.STOCK)
            "crear_producto_offline" -> setOf(PendingResource.STOCK)
            "guardar_documento_comercial" -> setOf(PendingResource.DOCUMENTS)
            "gestion_idempotente" -> if(primitive(payload,"p_operacion")?.contentOrNull=="guardar_catalogo") emptySet() else return true
            "editar_producto", "subir_ficha_producto", "guardar_catalogo",
            "crear_empleado", "editar_empleado", "editar_empleado_operacion",
            "guardar_sucursal_idempotente", "actualizar_perfil" -> emptySet()
            else -> return true
        }
        if (scope.resource !in resources) return false
        if (scope.resource == PendingResource.STOCK && !matchesBranch(payload, scope.branch)) return false
        if (!matchesEntity(type, payload, data, scope)) return false
        if (scope.resource == PendingResource.DOCUMENTS && scope.document != null) {
            val document = primitive(payload, "_documento")?.contentOrNull ?: primitive(payload, "p_documento")?.contentOrNull
            if (document != null && document != scope.document) return false
        }
        if (scope.resource == PendingResource.SUMMARY && scope.date != null) {
            val date = businessDate(payload, data)
            if (date != null && date != scope.date) return false
        }
        return true
    }

    private fun primitive(data: JsonObject, key: String) = data[key] as? JsonPrimitive
    private fun dataType(payload: JsonObject) = primitive(payload, "p_tipo")?.contentOrNull
    private fun matchesBranch(payload: JsonObject, branch: Long?): Boolean {
        if (branch == null) return true
        val branches = listOf("_sucursal", "p_sucursal", "p_origen", "p_destino").mapNotNull { primitive(payload, it)?.longOrNull }
        return branches.isEmpty() || branch in branches
    }

    private fun matchesEntity(type: String, payload: JsonObject, data: JsonObject, scope: PendingScope): Boolean {
        val entity = scope.entity ?: return true
        val known = when (scope.resource) {
            PendingResource.DEBTS -> listOfNotNull(primitive(payload, "p_cliente")?.longOrNull, primitive(data, "cliente_id")?.longOrNull)
            PendingResource.PAYABLES -> listOfNotNull(primitive(payload, "p_cuenta")?.longOrNull)
            PendingResource.STOCK -> {
                val direct = primitive(data, "p_variante")?.longOrNull
                if (direct != null) listOf(direct) else {
                    val rows = (payload["p_items"] ?: data["p_items"] ?: data["items"] ?: if (type == "inventario_lote") payload["p_datos"] else null) as? JsonArray
                    val ids=rows?.mapNotNull { (it as? JsonObject)?.get("variante_id")?.let { id -> (id as? JsonPrimitive)?.longOrNull } }.orEmpty()
                    if(rows!=null && ids.size==rows.size) ids else emptyList()
                }
            }
            else -> emptyList()
        }
        return known.isEmpty() || entity in known
    }

    private fun businessDate(payload: JsonObject, data: JsonObject): LocalDate? = runCatching {
        primitive(payload, "p_fecha_dispositivo")?.contentOrNull?.let {
            return@runCatching OffsetDateTime.parse(it).atZoneSameInstant(zone).toLocalDate()
        }
        (primitive(payload, "p_fecha")?.contentOrNull ?: primitive(data, "fecha")?.contentOrNull)?.let {
            return@runCatching LocalDate.parse(it)
        }
        // Legacy operations without an explicit date may affect any day; do not guess from created_at.
        null
    }.getOrNull()

    /** Keys intentionally include transitive financial ordering, even when a sale affects other stock. */
    fun synchronizationResources(item: PendingSyncItem): Set<String> = runCatching {
        val payload = parse(item) ?: return setOf("*")
        val data = payload["p_datos"] as? JsonObject ?: payload
        fun id(key: String) = primitive(data, key)?.longOrNull ?: primitive(payload, key)?.longOrNull
        fun variantItems(body: JsonObject): Set<String> {
            val array = (body["p_items"] ?: body["items"]) as? JsonArray ?: return emptySet()
            val ids = array.mapNotNull { (it as? JsonObject)?.get("variante_id")?.let { v -> (v as? JsonPrimitive)?.longOrNull } }
            return if (ids.size == array.size && ids.all { it > 0 }) ids.map { "variant:$it" }.toSet() else setOf("*")
        }
        when (item.tipo) {
            "registrar_venta" -> variantItems(payload).takeIf { it.isNotEmpty() }?.plus("financial")?.let { keys ->
                primitive(payload,"_documento")?.contentOrNull?.let {keys+"document:$it"} ?: keys
            } ?: setOf("*")
            "registrar_venta_libre", "gasto", "registrar_gasto_comercio", "abonar_cliente", "abonar_proveedor", "abono" -> setOf("financial")
            "editar_variante", "editar_variante_idempotente" -> id("p_variante")?.takeIf { it > 0 }?.let { setOf("variant:$it") } ?: setOf("*")
            "editar_producto", "subir_ficha_producto" -> id("p_producto")?.takeIf { it > 0 }?.let { setOf("product-metadata:$it") } ?: setOf("*")
            "crear_producto_offline" -> setOf("new-product:${item.requestId}")
            "guardar_documento_comercial" -> primitive(payload, "p_documento")?.contentOrNull?.let { setOf("document:$it") } ?: setOf("*")
            "guardar_catalogo" -> primitive(payload, "p_modulo")?.contentOrNull?.let { setOf("catalog:$it") } ?: setOf("*")
            "guardar_talla_config" -> {
                val type=(primitive(payload,"p_tipo") ?: primitive(data,"p_tipo"))?.contentOrNull.orEmpty().lowercase()
                val name=(primitive(payload,"p_nombre") ?: primitive(data,"p_nombre"))?.contentOrNull.orEmpty().lowercase()
                if(type.isNotBlank() && name.isNotBlank()) setOf("size-config:$type:$name") else setOf("size-config")
            }
            "compra" -> variantItems(data).takeIf { it.isNotEmpty() }?.plus("financial") ?: setOf("*")
            "operacion_idempotente" -> when (dataType(payload)) {
                "gasto", "abono" -> setOf("financial")
                "compra" -> variantItems(data).takeIf { it.isNotEmpty() }?.plus("financial") ?: setOf("*")
                else -> setOf("*")
            }
            "trasladar_stock" -> variantItems(payload).takeIf { it.isNotEmpty() } ?: setOf("*")
            "inventario_lote" -> {
                val array = payload["p_datos"] as? JsonArray
                val ids = array?.mapNotNull { (it as? JsonObject)?.get("variante_id")?.let { v -> (v as? JsonPrimitive)?.longOrNull } }.orEmpty()
                if (array != null && ids.size == array.size && ids.isNotEmpty() && ids.all { it > 0 }) ids.map { "variant:$it" }.toSet() else setOf("*")
            }
            else -> setOf("*")
        }
    }.getOrDefault(setOf("*"))

    fun conflicts(first: PendingSyncItem, second: PendingSyncItem): Boolean {
        if (first.negocioId != second.negocioId || (first.ownerId != null && second.ownerId != null && first.ownerId != second.ownerId)) return false
        val left = synchronizationResources(first)
        val right = synchronizationResources(second)
        return "*" in left || "*" in right || left.any { it in right }
    }
}

fun DajhoDatabase.hasPending(scope: PendingScope): Boolean = PendingResourcePolicy.blocks(readPending(), scope)

/** Legacy tables have no owner column: a refresh must protect effects belonging to every account. */
fun DajhoDatabase.hasSharedPending(business: Long, resource: PendingResource): Boolean = readPending().any { item ->
    PendingResourcePolicy.blocks(listOf(item), PendingScope(item.ownerId?.takeIf {it.isNotBlank()} ?: "<unattributed>", business, resource))
}
