package com.example.dajho

import kotlinx.serialization.json.*

data class SyncRequest(val function:String,val parameters:JsonObject)
object SyncContract {
    fun request(item:PendingSyncItem):SyncRequest {
        val payload=ScreenArgs.json.parseToJsonElement(item.payloadJson).jsonObject
        require(payload["p_negocio"]?.jsonPrimitive?.longOrNull==item.negocioId) {"La operación pertenece a otro negocio"}
        val clean=JsonObject(payload.filterKeys {it !in setOf("_sucursal","_ficha")})
        val basic=basic(item,clean)
        val branch=payload["_sucursal"]?.jsonPrimitive?.longOrNull ?: return basic
        val kind=when(basic.function) {
            "registrar_venta" ->"venta";"registrar_venta_libre" ->"venta_libre";"registrar_venta_documento" ->"venta_documento"
            "crear_producto_offline" ->"producto";"editar_variante_idempotente" ->"variante"
            "operacion_idempotente" ->if(basic.parameters["p_tipo"]?.jsonPrimitive?.content=="compra") "compra" else return basic
            "inventario_lote" ->"inventario"
            else ->return basic
        }
        val data=when(kind) {
            "producto","variante","compra" ->basic.parameters.getValue("p_datos").jsonObject
            "inventario" ->buildJsonObject {put("modo",basic.parameters.getValue("p_modo"));put("datos",basic.parameters.getValue("p_datos"))}
            else ->basic.parameters
        }
        return SyncRequest("operacion_sucursal",buildJsonObject {put("p_negocio",item.negocioId);put("p_sucursal",branch);put("p_solicitud",item.requestId);put("p_tipo",kind);put("p_datos",JsonObject(data.filterKeys {it!="_sucursal"}))})
    }
    private fun basic(item:PendingSyncItem,payload:JsonObject):SyncRequest {
        if(item.tipo in setOf("gasto","compra","abono","operacion_idempotente")) {
            val type=if(item.tipo=="operacion_idempotente") payload["p_tipo"]?.jsonPrimitive?.content else item.tipo
            require(type in setOf("gasto","compra","abono")) {"Tipo de operación desconocido"}
            val data=payload["p_datos"] as? JsonObject ?: error("Faltan los datos de la operación")
            return SyncRequest("operacion_idempotente",buildJsonObject {put("p_negocio",item.negocioId);put("p_tipo",type);put("p_solicitud",item.requestId);put("p_datos",data)})
        }
        if(item.tipo=="guardar_catalogo") return SyncRequest("gestion_idempotente",buildJsonObject {put("p_negocio",item.negocioId);put("p_solicitud",item.requestId);put("p_operacion","guardar_catalogo");put("p_datos",JsonObject(payload.filterKeys {it!="p_negocio"}))})
        require(item.tipo.matches(Regex("[a-z][a-z0-9_]{1,63}"))) {"Operación inválida"}
        if(item.tipo in setOf("registrar_venta","registrar_venta_libre")) require(payload["p_uuid_dispositivo"]?.jsonPrimitive?.content==item.requestId) {"Identificador de venta inconsistente"}
        if(item.tipo=="registrar_venta_libre") return SyncRequest(item.tipo,JsonObject(payload.filterKeys {it !in setOf("p_items","p_descuento","p_descuento_motivo")}))
        payload["_documento"]?.jsonPrimitive?.contentOrNull?.let {id ->
            require(item.tipo=="registrar_venta") {"Documento inválido"}
            return SyncRequest("registrar_venta_documento",buildJsonObject {put("p_negocio",item.negocioId);put("p_documento",id);put("p_datos",JsonObject(payload.filterKeys {it!="_documento"}))})
        }
        return SyncRequest(item.tipo,payload)
    }
    /** void responses are successful without JSON; empty JSON responses for other RPCs remain errors. */
    internal suspend fun executeResponse(type:String, execute:suspend ()->String):JsonElement? {
        val raw=execute()
        return if(type=="editar_producto") null else ScreenArgs.json.parseToJsonElement(raw)
    }

    /** Historical product edits require explicit remote-state review, even after authentication recovers. */
    fun authenticationRetries(items:List<PendingSyncItem>,owner:String,business:Long):List<PendingSyncItem> =
        items.filter {it.ownerId==owner && it.negocioId==business && it.status=="requiere_revision" && it.lastError?.startsWith("HTTP 401:")==true && it.tipo!="editar_producto" && !SyncQueuePolicy.isLocalSizePreference(it) && it.tipo!="guardar_talla_config"}
    fun retryDelay(attempt:Int):Long=(5_000L*(1L shl attempt.coerceIn(0,8))).coerceAtMost(900_000L)
    // Expired authentication can recover on refresh/sign-in; it does not reject the operation itself.
    fun needsReview(httpStatus:Int?):Boolean=httpStatus!=null && httpStatus in 400..499 && httpStatus !in setOf(401,408,429)
}
