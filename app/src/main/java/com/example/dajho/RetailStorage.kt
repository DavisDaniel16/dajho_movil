package com.example.dajho

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*

internal fun configureRetailStorage(db:SQLiteDatabase) {
    db.execSQL("CREATE TABLE IF NOT EXISTS branch_variants(owner_id TEXT NOT NULL,negocio_id INTEGER NOT NULL,sucursal_id INTEGER NOT NULL,variante_id INTEGER NOT NULL,raw_json TEXT NOT NULL,PRIMARY KEY(owner_id,negocio_id,sucursal_id,variante_id))")
    db.execSQL("CREATE TABLE IF NOT EXISTS branch_cache(owner_id TEXT NOT NULL,negocio_id INTEGER NOT NULL,sucursal_id INTEGER NOT NULL,updated_at INTEGER NOT NULL,PRIMARY KEY(owner_id,negocio_id,sucursal_id))")
    db.execSQL("CREATE TABLE IF NOT EXISTS retail_cache(owner_id TEXT NOT NULL,negocio_id INTEGER NOT NULL,kind TEXT NOT NULL,raw_json TEXT NOT NULL,updated_at INTEGER NOT NULL,PRIMARY KEY(owner_id,negocio_id,kind))")
    db.execSQL("CREATE TABLE IF NOT EXISTS delivered_notice(owner_id TEXT NOT NULL,negocio_id INTEGER NOT NULL,notice_key TEXT NOT NULL,created_at INTEGER NOT NULL,PRIMARY KEY(owner_id,negocio_id,notice_key))")
}

fun DajhoDatabase.retailCache(owner:String,business:Long,kind:String):String?=readableDatabase.rawQuery("SELECT raw_json FROM retail_cache WHERE owner_id=? AND negocio_id=? AND kind=?",arrayOf(owner,business.toString(),kind)).use {if(it.moveToFirst()) it.getString(0) else null}
fun DajhoDatabase.saveRetailCache(owner:String,business:Long,kind:String,value:String) {
    check(writableDatabase.insertWithOnConflict("retail_cache",null,ContentValues().apply {put("owner_id",owner);put("negocio_id",business);put("kind",kind);put("raw_json",value);put("updated_at",System.currentTimeMillis())},SQLiteDatabase.CONFLICT_REPLACE)!=-1L)
}
fun DajhoDatabase.branchVariants(owner:String,business:Long,branch:Long,query:String=""):List<VarianteDto> {
    val result=mutableListOf<VarianteDto>()
    readableDatabase.rawQuery("SELECT raw_json FROM branch_variants WHERE owner_id=? AND negocio_id=? AND sucursal_id=? ORDER BY variante_id",arrayOf(owner,business.toString(),branch.toString())).use {c ->while(c.moveToNext()) result.add(ScreenArgs.json.decodeFromString(c.getString(0)))}
    val q=query.trim();return result.filter {q.isEmpty() || listOfNotNull(it.sku,it.codigo_barras,it.producto?.nombre,it.talla,it.color).any {value ->value.contains(q,true)}}
}
fun DajhoDatabase.hasBranchCache(owner:String,business:Long,branch:Long):Boolean=readableDatabase.rawQuery("SELECT 1 FROM branch_cache WHERE owner_id=? AND negocio_id=? AND sucursal_id=?",arrayOf(owner,business.toString(),branch.toString())).use {it.moveToFirst()}
fun DajhoDatabase.cachedBranches(owner:String,business:Long):List<Long> {
    val ids=mutableListOf<Long>();readableDatabase.rawQuery("SELECT sucursal_id FROM branch_cache WHERE owner_id=? AND negocio_id=?",arrayOf(owner,business.toString())).use {while(it.moveToNext()) ids.add(it.getLong(0))};return ids
}
fun DajhoDatabase.hasBranchPending(owner:String,business:Long,branch:Long):Boolean=readPending().any {item ->
    item.negocioId==business && (item.ownerId==owner || item.ownerId==null) && item.tipo in setOf("registrar_venta","registrar_venta_libre","editar_variante_idempotente","editar_variante","compra","crear_producto_offline","inventario_lote","trasladar_stock") && runCatching {
        val value=ScreenArgs.json.parseToJsonElement(item.payloadJson).jsonObject
        val scope=value["_sucursal"]?.jsonPrimitive?.longOrNull
        scope==null || scope==branch || value["p_origen"]?.jsonPrimitive?.longOrNull==branch || value["p_destino"]?.jsonPrimitive?.longOrNull==branch
    }.getOrDefault(true)
}
fun DajhoDatabase.saveBranchVariants(owner:String,business:Long,branch:Long,rows:List<VarianteDto>) {
    atomic {
        if(hasBranchPending(owner,business,branch)) return@atomic
        writableDatabase.delete("branch_variants","owner_id=? AND negocio_id=? AND sucursal_id=?",arrayOf(owner,business.toString(),branch.toString()))
        rows.forEach {require(it.sucursal_id==branch) {"El catálogo pertenece a otra sucursal"};writeBranchVariant(owner,business,branch,it)}
        writableDatabase.insertWithOnConflict("branch_cache",null,ContentValues().apply {put("owner_id",owner);put("negocio_id",business);put("sucursal_id",branch);put("updated_at",System.currentTimeMillis())},SQLiteDatabase.CONFLICT_REPLACE)
    }
}
/** Ignore responses whose request started before a local stock change, even if its queue item already completed. */
internal fun DajhoDatabase.acceptCatalogRefresh(
    owner: String, business: Long, branch: Long, baseline: List<VarianteDto>,
    remote: List<VarianteDto>, query: String = ""
): List<VarianteDto> = atomic {
    val current=branchVariants(owner,business,branch)
    if(hasBranchPending(owner,business,branch) || current!=baseline) branchVariants(owner,business,branch,query)
    else if(query.isBlank()) {
        saveBranchVariants(owner,business,branch,remote)
        branchVariants(owner,business,branch)
    } else remote
}

internal fun DajhoDatabase.writeBranchVariant(owner:String,business:Long,branch:Long,variant:VarianteDto) {
    require(variant.id!=null && variant.sucursal_id==branch)
    check(writableDatabase.insertWithOnConflict("branch_variants",null,ContentValues().apply {put("owner_id",owner);put("negocio_id",business);put("sucursal_id",branch);put("variante_id",variant.id);put("raw_json",ScreenArgs.json.encodeToString(variant))},SQLiteDatabase.CONFLICT_REPLACE)!=-1L)
}
internal fun DajhoDatabase.operationVariants(owner:String,business:Long,payload:JsonObject):List<VarianteDto> = payload["_sucursal"]?.jsonPrimitive?.longOrNull?.let {branchVariants(owner,business,it)} ?: getLegacyVariantes(business)
internal fun DajhoDatabase.writeOperationVariant(owner:String,business:Long,variant:VarianteDto) {
    if(variant.sucursal_id!=null) writeBranchVariant(owner,business,variant.sucursal_id,variant)
    else check(writableDatabase.update("variantes",ContentValues().apply {put("stock_actual",variant.stock_actual);put("precio_costo",variant.precio_costo);put("precio_venta",variant.precio_venta);put("raw_json",ScreenArgs.json.encodeToString(variant))},"id=? AND negocio_id=?",arrayOf(variant.id.toString(),business.toString()))==1)
}

@kotlinx.serialization.Serializable
data class SupplierPayment(val id:Long?=null,val monto:Double=0.0,val metodo:String="",val referencia:String?=null,val fecha:String="")
@kotlinx.serialization.Serializable
data class PayableDto(val id:Long,val negocio_id:Long,val proveedor_id:Long,val proveedor_nombre:String="Proveedor",val proveedor_telefono:String?=null,val categoria:String,val concepto:String?=null,val monto_original:Double,val saldo:Double,val fecha:String,val vencimiento:String?=null,val estado:String="pendiente",val pagos:List<SupplierPayment> = emptyList())
fun DajhoDatabase.payables(owner:String,business:Long):List<PayableDto> = retailCache(owner,business,"payables")?.let {ScreenArgs.json.decodeFromString(it)} ?: emptyList()
fun DajhoDatabase.savePayables(owner:String,business:Long,rows:List<PayableDto>)=saveRetailCache(owner,business,"payables",ScreenArgs.json.encodeToString(rows))
