package com.example.dajho

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

internal fun configureOperationalStorage(db: SQLiteDatabase) {
    val columns = mutableSetOf<String>()
    db.rawQuery("PRAGMA table_info(pending_sync)", null).use { c -> while(c.moveToNext()) columns.add(c.getString(1)) }
    listOf("owner_id TEXT", "state TEXT NOT NULL DEFAULT 'pendiente'", "last_error TEXT",
        "attempts INTEGER NOT NULL DEFAULT 0", "next_retry INTEGER NOT NULL DEFAULT 0", "effects_json TEXT").forEach { column ->
        if (column.substringBefore(' ') !in columns) db.execSQL("ALTER TABLE pending_sync ADD COLUMN $column")
    }
    db.execSQL("UPDATE pending_sync SET state='identidad_pendiente' WHERE owner_id IS NULL")
    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS pending_identity ON pending_sync(owner_id, negocio_id, request_id) WHERE owner_id IS NOT NULL")
    db.execSQL("CREATE TABLE IF NOT EXISTS documentos_locales (id TEXT PRIMARY KEY, owner_id TEXT NOT NULL, negocio_id INTEGER NOT NULL, tipo TEXT NOT NULL, estado TEXT NOT NULL, payload TEXT NOT NULL, updated_at INTEGER NOT NULL)")
}

internal inline fun <T> DajhoDatabase.atomic(action: () -> T): T {
    val db = writableDatabase
    db.beginTransaction()
    return try { val value=action(); db.setTransactionSuccessful(); value } finally { db.endTransaction() }
}

internal fun DajhoDatabase.readPending(): List<PendingSyncItem> {
    val result=mutableListOf<PendingSyncItem>()
    readableDatabase.query("pending_sync", null, null, null, null, null, "id ASC").use { c ->
        fun text(name:String)=c.getString(c.getColumnIndexOrThrow(name))
        fun number(name:String)=c.getLong(c.getColumnIndexOrThrow(name))
        while(c.moveToNext()) result.add(PendingSyncItem(number("id"),number("negocio_id"),text("tipo"),text("payload_json"),text("request_id"),number("created_at"),text("owner_id"),text("state"),text("last_error"),number("attempts").toInt(),number("next_retry")))
    }
    return result
}

internal fun DajhoDatabase.insertOwnedPending(business:Long,type:String,payload:String,request:String,owner:String?,effects:String?=null):Long {
    require(request.isNotBlank()) { "Falta el identificador de la operación" }
    readPending().firstOrNull { it.negocioId==business && it.ownerId==owner && it.requestId==request }?.let {
        require(it.tipo==type && ScreenArgs.json.parseToJsonElement(it.payloadJson)==ScreenArgs.json.parseToJsonElement(payload)) { "El identificador ya corresponde a otra operación" }
        return it.id
    }
    val values=ContentValues().apply {
        put("negocio_id",business); put("tipo",type); put("payload_json",payload); put("request_id",request)
        put("created_at",System.currentTimeMillis()); put("owner_id",owner)
        put("state",if(owner==null) "identidad_pendiente" else "pendiente"); put("effects_json",effects)
    }
    return writableDatabase.insertOrThrow("pending_sync",null,values)
}

fun DajhoDatabase.hasLocalPending(business:Long):Boolean = hasPending(PendingScope(BusinessSession.localUserId ?: "<legacy>", business, PendingResource.ALL))

fun DajhoDatabase.markSyncFailure(item:PendingSyncItem,message:String,review:Boolean) {
    writableDatabase.update("pending_sync",ContentValues().apply {
        put("state",if(review) "requiere_revision" else "reintento")
        put("last_error",message.take(1000)); put("attempts",item.attempts+1)
        put("next_retry",if(review) Long.MAX_VALUE else System.currentTimeMillis()+SyncContract.retryDelay(item.attempts))
    },"id=? AND owner_id=?",arrayOf(item.id.toString(),requireNotNull(item.ownerId)))
}

fun DajhoDatabase.markSyncStarted(item:PendingSyncItem):Boolean {
    return writableDatabase.update("pending_sync",ContentValues().apply {
        put("state","enviando");put("attempts",item.attempts+1);put("next_retry",System.currentTimeMillis()+60_000L)
    },"id=? AND owner_id=? AND negocio_id=? AND attempts=? AND state=?",arrayOf(item.id.toString(),requireNotNull(item.ownerId),item.negocioId.toString(),item.attempts.toString(),item.status))==1
}

fun DajhoDatabase.retryPending(id:Long,owner:String,business:Long) {
    writableDatabase.update("pending_sync",ContentValues().apply {put("state","pendiente");put("next_retry",0L)},
        "id=? AND owner_id=? AND negocio_id=?",arrayOf(id.toString(),owner,business.toString()))
}

private fun DajhoDatabase.rememberSaleIdentity(owner:String,business:Long,request:String,id:Long,payload:JsonObject) {
    val key="sale_applied:$request"
    val existing=retailCache(owner,business,key)?.let {ScreenArgs.json.parseToJsonElement(it).jsonObject}
    require(existing==null || existing["payload"]==payload) {"La venta ya guardada tiene otros datos"}
    if(existing==null) saveRetailCache(owner,business,key,buildJsonObject {put("id",id);put("payload",payload)}.toString())
}

/** A confirmed sale retains its identity after leaving the queue, including across process restarts. */
fun DajhoDatabase.completePending(item:PendingSyncItem,retainSaleIdentity:Boolean=true) {
    val owner=requireNotNull(item.ownerId)
    if(item.tipo in setOf("registrar_venta","registrar_venta_libre")) {
        if(retainSaleIdentity) rememberSaleIdentity(owner,item.negocioId,item.requestId,item.id,ScreenArgs.json.parseToJsonElement(item.payloadJson).jsonObject)
        else writableDatabase.delete("retail_cache","owner_id=? AND negocio_id=? AND kind=?",arrayOf(owner,item.negocioId.toString(),"sale_applied:${item.requestId}"))
    }
    writableDatabase.delete("pending_sync","id=? AND owner_id=? AND negocio_id=?",arrayOf(item.id.toString(),owner,item.negocioId.toString()))
}

private fun JsonObject.money(key:String)=Money.amount(this[key]?.jsonPrimitive?.content ?: "0")
private fun today()=LocalDate.now(ZoneId.of("America/Guayaquil")).toString()

/** Queue row, stock, debt and daily totals commit together; retrying the same request has no second effect. */
fun DajhoDatabase.saveSaleLocal(business:Long,owner:String,payload:JsonObject,total:BigDecimal):Long = atomic {
    val request=payload.getValue("p_uuid_dispositivo").jsonPrimitive.content
    retailCache(owner,business,"sale_applied:$request")?.let {raw ->
        val applied=ScreenArgs.json.parseToJsonElement(raw).jsonObject
        require(applied["payload"]==payload) {"La venta ya guardada tiene otros datos"}
        return@atomic applied.getValue("id").jsonPrimitive.long
    }
    readPending().firstOrNull { it.negocioId==business && it.ownerId==owner && it.requestId==request }?.let {
        require(ScreenArgs.json.parseToJsonElement(it.payloadJson)==payload) {"La venta ya guardada tiene otros datos"}
        rememberSaleIdentity(owner,business,request,it.id,payload)
        return@atomic it.id
    }
    require(isCajaAbierta(business)) {"Confirma que la caja está abierta antes de vender"}
    require(total.signum()>0) {"El total debe ser mayor que cero"}
    val items=payload.getValue("p_items").jsonArray
    val cache=operationVariants(owner,business,payload).associateBy {it.id}
    val quantities=items.groupBy {it.jsonObject.getValue("variante_id").jsonPrimitive.long}.mapValues { (_,rows) -> rows.sumOf {it.jsonObject.getValue("cantidad").jsonPrimitive.int} }
    quantities.forEach { (id,quantity) -> require(quantity>0 && quantity <= (cache[id]?.stock_actual ?: -1)) {"No hay stock local suficiente para ${cache[id]?.sku ?: id}"} }
    val date=OffsetDateTime.parse(payload.getValue("p_fecha_dispositivo").jsonPrimitive.content).atZoneSameInstant(ZoneId.of("America/Guayaquil")).toLocalDate().toString()
    val client=payload["p_cliente"]?.jsonPrimitive?.longOrNull
    val effects=snapshot(business,date,quantities.keys,client,owner,payload,summaryApplied=true,nextSummary=true)
    val type=if(payload.containsKey("p_concepto")) "registrar_venta_libre" else "registrar_venta"
    val id=insertOwnedPending(business,type,payload.toString(),request,owner,effects.toString())
    quantities.forEach { (variant,quantity) ->
        val row=cache.getValue(variant)
        writeOperationVariant(owner,business,row.copy(stock_actual=requireNotNull(row.stock_actual)-quantity,stock_total=row.stock_total?.minus(quantity)))
    }
    addVentaLocalAResumen(owner,business,date,total.toDouble())
    val debt=payload.getValue("p_pagos").jsonArray.filter {it.jsonObject["metodo"]?.jsonPrimitive?.content=="fiado"}.fold(BigDecimal.ZERO) { sum,p -> sum+p.jsonObject.money("monto") }
    if(debt.signum()>0) {
        require(client!=null) {"El fiado requiere cliente"}
        val customer=getClientes(business).firstOrNull {it.id==client}
        val dateDue=payload.getValue("p_pagos").jsonArray.first {it.jsonObject["metodo"]?.jsonPrimitive?.content=="fiado"}.jsonObject["fecha_vencimiento"]?.jsonPrimitive?.contentOrNull
        val dto=DeudaDto(id=-id,cliente_id=client,venta_id=-id,monto_original=debt.toDouble(),saldo=debt.toDouble(),estado="pendiente",fecha_vencimiento=dateDue,cliente=ClienteSimpleDto(client,customer?.nombre,customer?.telefono))
        writableDatabase.insertOrThrow("deudas",null,ContentValues().apply {put("id",-id);put("negocio_id",business);put("cliente_id",client);put("monto_original",debt.toDouble());put("saldo",debt.toDouble());put("estado","pendiente");put("raw_json",ScreenArgs.json.encodeToString(dto))})
    }
    rememberSaleIdentity(owner,business,request,id,payload)
    id
}

fun DajhoDatabase.saveExpenseLocal(business:Long,owner:String,data:JsonObject,request:String):Long = atomic {
    val payload=buildJsonObject {put("p_negocio",business);put("p_tipo","gasto");put("p_solicitud",request);put("p_datos",data)}
    readPending().firstOrNull {it.negocioId==business && it.ownerId==owner && it.requestId==request}?.let {
        require(ScreenArgs.json.parseToJsonElement(it.payloadJson)==payload) {"Este gasto ya tiene otros datos"};return@atomic it.id
    }
    val date=data["fecha"]?.jsonPrimitive?.content ?: today()
    LocalDate.parse(date)
    val amount=data.money("monto");require(amount.signum()>0) {"El monto debe ser positivo"}
    val id=insertOwnedPending(business,"gasto",payload.toString(),request,owner,snapshot(business,date,emptySet(),null,owner,summaryApplied=true).toString())
    addGastoLocalAResumen(owner,business,date,amount.toDouble())
    id
}

fun DajhoDatabase.saveCustomerPaymentLocal(business:Long,owner:String,payload:JsonObject,request:String):Long = atomic {
    readPending().firstOrNull {it.negocioId==business && it.ownerId==owner && it.requestId==request}?.let {
        require(ScreenArgs.json.parseToJsonElement(it.payloadJson)==payload) {"Este abono ya tiene otros datos"};return@atomic it.id
    }
    val client=payload.getValue("p_cliente").jsonPrimitive.long
    val amount=payload.money("p_monto")
    val balance=getDeudas(business).filter {it.cliente_id==client}.fold(BigDecimal.ZERO) {sum,d -> sum+Money.decimal(d.saldo ?: 0.0)}
    require(amount.signum()>0 && amount<=balance) {"El abono no puede superar el saldo local disponible"}
    val method=payload["p_metodo"]?.jsonPrimitive?.content
    if(method=="efectivo") require(isCajaAbierta(business)) {"Confirma la apertura de caja para cobrar efectivo"}
    val id=insertOwnedPending(business,"abonar_cliente",payload.toString(),request,owner,snapshot(business,today(),emptySet(),client,owner).toString())
    abonarDeudaClienteLocally(business,client,amount.toDouble())
    id
}

private fun DajhoDatabase.snapshot(business:Long,date:String,variantIds:Set<Long>,client:Long?,owner:String,payload:JsonObject?=null,summaryApplied:Boolean=false,nextSummary:Boolean=false):JsonObject = buildJsonObject {
    put("date",date);put("client",client)
    put("variants",ScreenArgs.json.encodeToJsonElement((if(payload!=null) operationVariants(owner,business,payload) else getVariantes(business)).filter {it.id in variantIds}))
    put("debts",ScreenArgs.json.encodeToJsonElement(getDeudas(business).filter {it.cliente_id==client && client!=null}))
    summaryEffects(owner,business,date,summaryApplied,nextSummary).forEach { (key,value) -> put(key,value) }
}

fun DajhoDatabase.saveVariantEditLocal(business:Long,owner:String,data:JsonObject,request:String):Long=atomic {
    val payload=buildJsonObject {put("p_negocio",business);put("p_solicitud",request);put("p_datos",data);data["_sucursal"]?.let {put("_sucursal",it)}}
    readPending().firstOrNull {it.negocioId==business && it.ownerId==owner && it.requestId==request}?.let {
        require(ScreenArgs.json.parseToJsonElement(it.payloadJson)==payload) {"Esta edición ya tiene otros datos"};return@atomic it.id
    }
    val variantId=data.getValue("p_variante").jsonPrimitive.long
    val variant=operationVariants(owner,business,payload).firstOrNull {it.id==variantId} ?: error("Actualiza el inventario antes de editar")
    val expected=data.getValue("p_stock_esperado").jsonPrimitive.int
    val stock=data.getValue("p_stock").jsonPrimitive.int
    val cost=data.money("p_costo");val price=data.money("p_precio")
    val minimum=data["p_minimo"]?.jsonPrimitive?.content?.let {Money.amount(it)} ?: Money.decimal(variant.precio_minimo ?: cost.toDouble())
    val stockMin=data["p_stock_minimo"]?.jsonPrimitive?.int ?: variant.stock_minimo ?: 0
    require(stock>=0 && cost.signum()>0 && price>=minimum && minimum>=cost && stockMin>=0) {"Revisa precios, mínimo y existencias"}
    require(stock==expected || variant.stock_actual==expected) {"El stock cambió; vuelve a abrir el producto"}
    val id=insertOwnedPending(business,"editar_variante_idempotente",payload.toString(),request,owner,snapshot(business,today(),setOf(variantId),null,owner,payload).toString())
    val updated=variant.copy(stock_total=variant.stock_total?.plus(if(stock==expected) 0 else stock-(variant.stock_actual ?: expected)),stock_actual=if(stock==expected) variant.stock_actual else stock,precio_costo=cost.toDouble(),precio_venta=price.toDouble(),precio_minimo=minimum.toDouble(),stock_minimo=stockMin)
    writeOperationVariant(owner,business,updated)
    id
}

/** Explicit cancellation is restricted to the latest local operation to preserve dependent effects. */
fun DajhoDatabase.cancelLocalPending(id:Long,owner:String,business:Long) = atomic {
    val queue=readPending().filter {it.ownerId==owner && it.negocioId==business}
    val item=queue.firstOrNull {it.id==id} ?: error("Operación no disponible")
    val unsent=item.attempts==0 && item.status=="pendiente"
    val rejected=item.status=="requiere_revision" && item.attempts==1 && (item.lastError?.startsWith("HTTP 4")==true || item.lastError?.startsWith("LOCAL: ")==true)
    require(unsent || rejected) {"Un intento anterior pudo haberse confirmado. Verifica el servidor antes de cancelar"}
    require(readPending().none {it.negocioId==business && it.id>id}) {"Resuelve primero las operaciones posteriores del mismo negocio"}
    val raw=readableDatabase.rawQuery("SELECT effects_json FROM pending_sync WHERE id=?",arrayOf(id.toString())).use {if(it.moveToFirst()) it.getString(0) else null}
    require(raw!=null) {"Esta operación antigua requiere revisión manual; no se eliminarán sus datos"}
    val effects=ScreenArgs.json.parseToJsonElement(raw).jsonObject
    val financialSummary = item.tipo in setOf("registrar_venta","registrar_venta_libre","gasto","abonar_proveedor") ||
        (item.tipo=="registrar_gasto_comercio" && ScreenArgs.json.parseToJsonElement(item.payloadJson).jsonObject["p_datos"]?.jsonObject?.get("pagado")?.jsonPrimitive?.booleanOrNull!=false)
    require(!financialSummary || effects["summary_owner"]?.jsonPrimitive?.contentOrNull==owner) {
        "Esta operación financiera histórica requiere revisión; se conservan todos sus efectos"
    }
    if(effects["retail_effects"]?.jsonPrimitive?.booleanOrNull==true) {restoreRetailEffects(owner,business,effects);completePending(item,retainSaleIdentity=false);return@atomic}
    if(effects["no_local_effects"]?.jsonPrimitive?.booleanOrNull==true) {completePending(item,retainSaleIdentity=false);return@atomic}
    effects["document_id"]?.jsonPrimitive?.contentOrNull?.let {documentId ->
        val previous=effects["previous_document"] as? JsonObject
        if(previous==null) writableDatabase.delete("documentos_locales","id=? AND negocio_id=? AND owner_id=?",arrayOf(documentId,business.toString(),owner))
        else cacheDocument(ScreenArgs.json.decodeFromJsonElement<CommercialDocument>(previous),owner)
        completePending(item,retainSaleIdentity=false);return@atomic
    }
    effects.getValue("variants").jsonArray.forEach { element ->
        val variant=ScreenArgs.json.decodeFromJsonElement<VarianteDto>(element)
        writeOperationVariant(owner,business,variant)
    }
    effects["client"]?.jsonPrimitive?.longOrNull?.let { client ->
        writableDatabase.delete("deudas","negocio_id=? AND cliente_id=?",arrayOf(business.toString(),client.toString()))
        effects.getValue("debts").jsonArray.forEach {element ->
            val d=ScreenArgs.json.decodeFromJsonElement<DeudaDto>(element)
            writableDatabase.insertOrThrow("deudas",null,ContentValues().apply {put("id",d.id);put("negocio_id",business);put("cliente_id",client);put("monto_original",d.monto_original);put("saldo",d.saldo);put("estado",d.estado);put("raw_json",element.toString())})
        }
    }
    if(effects["transfer_effects"]?.jsonPrimitive?.booleanOrNull==true) {completePending(item,retainSaleIdentity=false);return@atomic}
    restoreSummaryEffects(owner,business,effects)
    completePending(item,retainSaleIdentity=false)
}
