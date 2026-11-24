package com.example.dajho

import android.content.Context
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import java.util.UUID

object SyncManager {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val mutex=Mutex()
    private val revision=MutableStateFlow(0L)
    val changes=revision.asStateFlow()
    fun ownerFor(business:Long):String {
        val user=SupabaseModule.client.auth.currentUserOrNull()?.id ?: BusinessSession.localUserId
        require(!user.isNullOrBlank() && BusinessSession.cachedFor(user)?.any {it.negocio_id==business}==true) {"Vuelve a seleccionar tu negocio antes de guardar"}
        return user
    }
    fun enqueueAndTrySync(context:Context,negocioId:Long,tipo:String,payloadJson:JsonObject,requestId:String=UUID.randomUUID().toString()) {
        val request=payloadJson[if(tipo in setOf("registrar_venta","registrar_venta_libre")) "p_uuid_dispositivo" else "p_solicitud"]?.jsonPrimitive?.contentOrNull ?: requestId
        val noEffects=tipo in setOf("gestion_idempotente","guardar_catalogo","crear_producto_offline","editar_producto","editar_empleado","editar_empleado_operacion","guardar_sucursal_idempotente","actualizar_perfil","trasladar_stock","subir_ficha_producto")
        DajhoDatabase.getInstance(context).insertOwnedPending(negocioId,tipo,payloadJson.toString(),request,ownerFor(negocioId),if(noEffects) "{\"no_local_effects\":true}" else null)
        notifyChanged();triggerSync(context)
    }
    fun notifyChanged() {revision.update {it+1}}
    fun triggerSync(context:Context) {
        RetailBackground.schedulePending(context.applicationContext)
        scope.launch {try {syncPending(context.applicationContext)} catch(e:Exception) {if(e is CancellationException) throw e;android.util.Log.e("SyncManager",e.userMessage())}}
    }
    suspend fun syncPending(context:Context) {
        val user=SessionAccess.localUser()?.id ?: return
        val business=BusinessSession.current(context)?.negocio_id ?: return
        syncBusiness(context,user,business)
    }
    /** A worker supplies its own immutable business scope; it never switches the visible business or branch. */
    suspend fun syncBusiness(context:Context,user:String,business:Long):Boolean {
        if(!context.hasInternetConnection() || SessionAccess.localUser()?.id!=user) return false
        val memberships=BusinessSession.memberships(context)
        if(memberships.none {it.negocio_id==business}) return false
        return mutex.withLock {
            val db=DajhoDatabase.getInstance(context);var changed=false;var transient=false
            var processed=0
            while(processed++<100) {
                val item=db.readPending().firstOrNull {it.ownerId==user && it.negocioId==business} ?: break
                if(item.status in setOf("requiere_revision","identidad_pendiente")) break
                if(item.nextRetry>System.currentTimeMillis()) {transient=true;break}
                if(!context.hasInternetConnection() || SessionAccess.localUser()?.id!=user) {transient=true;break}
                var started=false
                try {
                    val request=SyncContract.request(item)
                    if(item.tipo=="subir_ficha_producto") ProductMediaService.validate(context,item)
                    if(!db.markSyncStarted(item)) continue
                    started=true
                    var result:JsonElement?=null
                    when(item.tipo) {
                        "subir_ficha_producto" ->ProductMediaService.upload(context,item)
                        "crear_empleado" ->EmployeeService.create(request.parameters)
                        else ->result=SupabaseModule.client.postgrest.rpc(request.function,request.parameters).decodeAs<JsonElement>()
                    }
                    db.atomic {
                        if(item.tipo=="crear_producto_offline") {
                            val original=ScreenArgs.json.parseToJsonElement(item.payloadJson).jsonObject
                            val content=original["_ficha"] as? JsonObject
                            if(content!=null) {
                                val product=result?.jsonObject?.get("producto_id")?.jsonPrimitive?.longOrNull ?: error("El servidor no devolvió el producto creado")
                                val next=UUID.nameUUIDFromBytes((item.requestId+":ficha").toByteArray()).toString()
                                val draft=ScreenArgs.json.decodeFromJsonElement<ProductContent>(content)
                                if(draft.photos.isNotEmpty() || draft.descripcion.isNotBlank() || !draft.visible) {
                                    db.insertOwnedPending(business,"subir_ficha_producto",ProductMediaService.payload(business,product,0,draft,next).toString(),next,user,"{\"no_local_effects\":true}")
                                }
                            }
                        }
                        db.completePending(item)
                    }
                    changed=true
                } catch(e:Exception) {
                    if(e is CancellationException) throw e
                    val status=(e as? io.github.jan.supabase.exceptions.RestException)?.statusCode
                    val local=!started && e is IllegalArgumentException
                    val review=SyncContract.needsReview(status) || e is IllegalArgumentException
                    db.markSyncFailure(item,(if(local) "LOCAL: " else status?.let {"HTTP $it: "}.orEmpty())+e.userMessage(),review)
                    transient=!review;changed=true;break
                }
            }
            if(changed) {
                if(SessionAccess.localUser()?.id==user) {
                    db.cachedBranches(user,business).forEach {branch ->runCatching {CatalogRepository.refreshBranch(context,business,branch,user)}}
                    runCatching {PayableRepository.load(context,business,user)}
                }
                notifyChanged()
            }
            transient || db.readPending().any {it.ownerId==user && it.negocioId==business && it.status !in setOf("requiere_revision","identidad_pendiente")}
        }
    }
}
