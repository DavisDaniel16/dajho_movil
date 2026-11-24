package com.example.dajho

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.storage.storage
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import io.ktor.http.ContentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*
import java.io.File
import java.security.MessageDigest
import java.util.UUID

@Serializable data class ProductPhoto(val id:String,val localFile:String?=null,val sha256:String?=null,val remotePath:String?=null)
@Serializable data class ProductContent(val descripcion:String="",val visible:Boolean=true,val photos:List<ProductPhoto> = emptyList())
object ProductMediaService {
    private const val BUCKET="dajho-productos"
    private fun sha(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {"%02x".format(it)}
    fun folder(context:Context,owner:String,business:Long):File=File(context.filesDir,"product-media/${sha(owner.toByteArray()).take(20)}/$business").apply {mkdirs()}
    fun cacheFile(context:Context,owner:String,business:Long,path:String)=File(folder(context,owner,business),"cached-${sha(path.toByteArray())}.webp")
    suspend fun importPhoto(context:Context,owner:String,business:Long,uri:Uri):ProductPhoto=withContext(Dispatchers.IO) {
        val directory=folder(context,owner,business);val id=UUID.randomUUID().toString();val source=File(directory,"$id.source");val target=File(directory,"$id.webp")
        try {
            context.contentResolver.openInputStream(uri)?.use {input ->source.outputStream().use {output ->
                val buffer=ByteArray(8192);var total=0
                while(true) {val read=input.read(buffer);if(read<0) break;total+=read;require(total<=20*1024*1024) {"Cada foto debe ocupar menos de 20 MB"};output.write(buffer,0,read)}
            }} ?: error("No se pudo abrir la foto")
            val bounds=BitmapFactory.Options().apply {inJustDecodeBounds=true};BitmapFactory.decodeFile(source.path,bounds)
            require(bounds.outWidth>0 && bounds.outHeight>0 && bounds.outWidth<=50000 && bounds.outHeight<=50000) {"La imagen no es válida"}
            var sample=1;while(bounds.outWidth/sample>1600 || bounds.outHeight/sample>1600) sample*=2
            var bitmap=BitmapFactory.decodeFile(source.path,BitmapFactory.Options().apply {inSampleSize=sample}) ?: error("No se pudo leer la foto")
            val orientation=runCatching {ExifInterface(source.path).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL)}.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            val matrix=Matrix()
            when(orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 ->matrix.setRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 ->matrix.setRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 ->matrix.setRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL ->matrix.setScale(-1f,1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL ->matrix.setScale(1f,-1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {matrix.setRotate(90f);matrix.postScale(-1f,1f)}
                ExifInterface.ORIENTATION_TRANSVERSE -> {matrix.setRotate(270f);matrix.postScale(-1f,1f)}
            }
            if(!matrix.isIdentity) {val rotated=Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height,matrix,true);if(rotated!==bitmap) {bitmap.recycle();bitmap=rotated}}
            try {
                val format=if(android.os.Build.VERSION.SDK_INT>=30) Bitmap.CompressFormat.WEBP_LOSSY else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
                for(quality in listOf(86,72,58,44)) {
                    target.outputStream().use {check(bitmap.compress(format,quality,it)) {"No se pudo preparar la foto"}}
                    if(target.length()<=2097152) break
                }
            } finally {bitmap.recycle()}
            require(target.length() in 1..2097152) {"La foto sigue siendo demasiado grande; selecciona otra"}
            ProductPhoto(id,target.canonicalPath,sha(target.readBytes()))
        } catch(e:Exception) {target.delete();throw e} finally {source.delete()}
    }
    fun validate(context:Context,item:PendingSyncItem) {
        val data=ScreenArgs.json.parseToJsonElement(item.payloadJson).jsonObject
        val content=ScreenArgs.json.decodeFromJsonElement<ProductContent>(data.getValue("_contenido"))
        require(content.photos.size<=3 && content.descripcion.length<=2000) {"Máximo tres fotos y 2000 caracteres de descripción"}
        val parent=folder(context,requireNotNull(item.ownerId),item.negocioId).canonicalFile
        content.photos.forEach {photo ->if(photo.remotePath==null) {
            val file=File(requireNotNull(photo.localFile)).canonicalFile
            require(file.parentFile==parent && file.name=="${photo.id}.webp" && file.isFile && file.length() in 1..2097152 && sha(file.readBytes())==photo.sha256) {"Una foto pendiente ya no está disponible. Cancela esta ficha local y vuelve a seleccionarla"}
        }}
    }
    suspend fun upload(context:Context,item:PendingSyncItem) {
        val data=ScreenArgs.json.parseToJsonElement(item.payloadJson).jsonObject
        val content=ScreenArgs.json.decodeFromJsonElement<ProductContent>(data.getValue("_contenido"))
        val product=data.getValue("p_producto").jsonPrimitive.long
        val paths=mutableListOf<String>()
        for(photo in content.photos) {
            require(SupabaseModule.client.auth.currentUserOrNull()?.id==item.ownerId) {"La sesión cambió; vuelve a sincronizar con la cuenta original"}
            val path=photo.remotePath ?: "${item.negocioId}/$product/${photo.id}.webp"
            if(photo.remotePath==null) {
                val file=File(requireNotNull(photo.localFile));val bytes=withContext(Dispatchers.IO) {file.readBytes()}
                SupabaseModule.client.storage.from(BUCKET).upload(path,bytes,upsert=true)
                withContext(Dispatchers.IO) {cacheFile(context,requireNotNull(item.ownerId),item.negocioId,path).writeBytes(bytes)}
            }
            paths.add(path)
        }
        SupabaseModule.client.postgrest.rpc("guardar_ficha_producto",buildJsonObject {
            put("p_negocio",item.negocioId);put("p_producto",product);put("p_solicitud",item.requestId);put("p_version",data.getValue("p_version"))
            put("p_descripcion",content.descripcion);put("p_visible",content.visible);put("p_imagenes",buildJsonArray {paths.forEach {add(JsonPrimitive(it))}})
        })
    }
    suspend fun image(context:Context,owner:String,business:Long,path:String):File=withContext(Dispatchers.IO) {
        require(path.startsWith("$business/") && path.split('/').size==3) {"Ruta de foto inválida"}
        val file=cacheFile(context,owner,business,path)
        if(!file.exists()) {
            require(context.hasInternetConnection()) {"Foto no disponible sin conexión"}
            val bytes=SupabaseModule.client.storage.from(BUCKET).downloadAuthenticated(path)
            require(bytes.size<=2097152) {"Foto demasiado grande"};file.writeBytes(bytes)
        }
        file
    }
    fun queue(context:Context,business:Long,owner:String,product:Long,version:Int,content:ProductContent,request:String) {
        val payload=payload(business,product,version,content,request)
        DajhoDatabase.getInstance(context).insertOwnedPending(business,"subir_ficha_producto",payload.toString(),request,owner,"{\"no_local_effects\":true}")
        SyncManager.notifyChanged();SyncManager.triggerSync(context)
    }
    fun payload(business:Long,product:Long,version:Int,content:ProductContent,request:String)=buildJsonObject {
        put("p_negocio",business);put("p_producto",product);put("p_solicitud",request);put("p_version",version);put("_contenido",ScreenArgs.json.encodeToJsonElement(content))
    }
}
