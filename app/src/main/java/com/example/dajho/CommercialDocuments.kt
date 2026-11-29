package com.example.dajho

import android.content.ContentValues
import android.content.Context
import io.github.jan.supabase.postgrest.from
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*
import java.math.BigDecimal

@Serializable
data class DocumentLine(val variante_id:Long,val nombre:String,val sku:String,val cantidad:Int,val precio:String) {
    fun total():BigDecimal=Money.amount(precio)*cantidad.toBigDecimal()
}
@Serializable
data class DocumentData(val items:List<DocumentLine>,val cliente_id:Long?=null,val cliente_nombre:String?=null,val vencimiento:String?=null,val nota:String="") {
    fun total():BigDecimal=items.fold(BigDecimal.ZERO) {sum,line ->sum+line.total()}.setScale(2)
}
@Serializable
data class CommercialDocument(val id:String,val negocio_id:Long,val usuario_id:String,val tipo:String,val estado:String,val datos:DocumentData,val version:Int=0,val venta_id:Long?=null)

fun DajhoDatabase.localDocuments(business:Long,owner:String):List<CommercialDocument> {
    val result=mutableListOf<CommercialDocument>()
    readableDatabase.query("documentos_locales",arrayOf("payload"),"negocio_id=? AND owner_id=?",arrayOf(business.toString(),owner),null,null,"updated_at DESC").use {cursor ->
        while(cursor.moveToNext()) result.add(ScreenArgs.json.decodeFromString(cursor.getString(0)))
    }
    return result
}
fun DajhoDatabase.cacheDocument(document:CommercialDocument,owner:String) {
    val result=writableDatabase.insertWithOnConflict("documentos_locales",null,ContentValues().apply {
        put("id",document.id);put("owner_id",owner);put("negocio_id",document.negocio_id);put("tipo",document.tipo);put("estado",document.estado)
        put("payload",ScreenArgs.json.encodeToString(document));put("updated_at",System.currentTimeMillis())
    },android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
    check(result!=-1L) {"No se pudo guardar el documento"}
}
fun DajhoDatabase.documentPending(id:String,business:Long,owner:String):Boolean=readPending().any {
    it.ownerId==owner && it.negocioId==business && (runCatching {
        val p=ScreenArgs.json.parseToJsonElement(it.payloadJson).jsonObject
        p["p_documento"]?.jsonPrimitive?.contentOrNull==id || p["_documento"]?.jsonPrimitive?.contentOrNull==id
    }.getOrDefault(false))
}
object CommercialDocuments {
    suspend fun load(context:Context,business:Long,owner:String):List<CommercialDocument> {
        val db=DajhoDatabase.getInstance(context)
        if(context.hasInternetConnection() && !db.hasLocalPending(business)) {
            val remote=SupabaseModule.client.from("documento_comercial").select {filter {eq("negocio_id",business)};limit(1000)}.decodeList<CommercialDocument>()
            require(SyncManager.ownerFor(business)==owner) { "La cuenta cambió" }
            db.atomic {
                if(db.hasLocalPending(business)) return@atomic
                db.saveRetailCache(owner,business,"documents_loaded","true")
                db.writableDatabase.delete("documentos_locales","negocio_id=? AND owner_id=?",arrayOf(business.toString(),owner))
                remote.forEach {db.cacheDocument(it,owner)}
            }
        }
        return db.localDocuments(business,owner)
    }
    fun save(context:Context,document:CommercialDocument,owner:String,request:String) {
        DajhoDatabase.getInstance(context).saveDocumentLocal(document,owner,request)
        SyncManager.notifyChanged();SyncManager.triggerSync(context)
    }
}

fun DajhoDatabase.saveDocumentLocal(document:CommercialDocument,owner:String,request:String) {
        require(document.datos.items.isNotEmpty() && document.datos.items.size<=100) {"Agrega de 1 a 100 productos"}
        require(document.datos.items.map {it.variante_id}.distinct().size==document.datos.items.size) {"No repitas productos"}
        document.datos.items.forEach {require(it.cantidad>0 && Money.amount(it.precio).signum()>0) {"Revisa las cantidades y precios"}}
        atomic {
            require(!documentPending(document.id,document.negocio_id,owner)) {"Sincroniza primero el cambio anterior de este documento"}
            val payload=buildJsonObject {
                put("p_negocio",document.negocio_id);put("p_documento",document.id);put("p_solicitud",request);put("p_version",document.version)
                put("p_tipo",document.tipo);put("p_estado",document.estado);put("p_datos",ScreenArgs.json.encodeToJsonElement(document.datos))
            }
            val previous=localDocuments(document.negocio_id,owner).firstOrNull {it.id==document.id}
            val effects=buildJsonObject {put("document_id",document.id);put("previous_document",previous?.let {ScreenArgs.json.encodeToJsonElement(it)} ?: JsonNull)}
            insertOwnedPending(document.negocio_id,"guardar_documento_comercial",payload.toString(),request,owner,effects.toString())
            cacheDocument(document.copy(version=document.version+1),owner)
        }
}
