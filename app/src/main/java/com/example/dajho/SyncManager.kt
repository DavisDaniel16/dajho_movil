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
        val user=runCatching { SupabaseModule.client.auth.currentUserOrNull()?.id }.getOrNull() ?: BusinessSession.localUserId
        require(!user.isNullOrBlank() && BusinessSession.cachedFor(user)?.any {it.negocio_id==business}==true) {"Vuelve a seleccionar tu negocio antes de guardar"}
        return user
    }
    fun enqueueAndTrySync(context:Context,negocioId:Long,tipo:String,payloadJson:JsonObject,requestId:String=UUID.randomUUID().toString()) {
        val request=payloadJson[if(tipo in setOf("registrar_venta","registrar_venta_libre")) "p_uuid_dispositivo" else "p_solicitud"]?.jsonPrimitive?.contentOrNull ?: requestId
        val noEffects=tipo in setOf("gestion_idempotente","guardar_catalogo","crear_producto_offline","editar_producto","editar_empleado","editar_empleado_operacion","guardar_sucursal_idempotente","actualizar_perfil","trasladar_stock","subir_ficha_producto","guardar_talla_config")
        DajhoDatabase.getInstance(context).insertOwnedPending(negocioId,tipo,payloadJson.toString(),request,ownerFor(negocioId),if(noEffects) "{\"no_local_effects\":true}" else null)
        notifyChanged();triggerSync(context)
    }
    /** Keep a balance snapshot and its receipt reconciliation consistent with queue completion. */
    suspend fun <T> withSyncPaused(block:suspend ()->T):T=mutex.withLock {block()}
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
            db.readPending().filter { it.ownerId == user && it.negocioId == business && SyncQueuePolicy.isLocalSizePreference(it) }.forEach { item ->
                db.completePending(item)
                changed = true
            }
            SyncContract.authenticationRetries(db.readPending(),user,business).forEach {item ->
                // Preserve the UUID, payload, effects and attempt history when authentication recovers.
                db.retryPending(item.id,user,business);changed=true
            }
            var processed=0
            while(processed++<100) {
                val item=SyncQueuePolicy.next(db.readPending(),user,business,System.currentTimeMillis()) ?: break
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
                        // editar_producto returns void; decoding it can fail after its update commits.
                        "editar_producto" ->SupabaseModule.client.postgrest.rpc(request.function,request.parameters)
                        else ->result=SupabaseModule.client.postgrest.rpc(request.function,request.parameters).decodeAs<JsonElement>()
                    }
                    if (item.tipo == "guardar_talla_config") {
                        val resObj = result as? JsonObject
                        val isConflict = resObj?.get("conflicto")?.jsonPrimitive?.booleanOrNull == true
                        val isSuccess = resObj?.get("conflicto")?.jsonPrimitive?.booleanOrNull == false
                        val resBusiness = resObj?.get("negocio_id")?.jsonPrimitive?.longOrNull
                        val serverId = resObj?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val sizeType = resObj?.get("tipo")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val sizeName = resObj?.get("nombre")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val serverVersion = resObj?.get("version")?.jsonPrimitive?.intOrNull

                        if (isConflict) {
                            val serverVer = resObj.get("version_servidor")?.jsonPrimitive?.intOrNull ?: 0
                            db.markSyncFailure(item, "CONFLICTO_VERSION: Servidor en v$serverVer", true)
                            changed = true
                            continue
                        } else if (isSuccess && resBusiness == business && serverId.isNotBlank() && sizeType.isNotBlank() && sizeName.isNotBlank() && serverVersion != null && serverVersion > 0) {
                            db.atomic {
                                val localSizes = SizeCatalogRepository.loadSizes(context, business).toMutableList()
                                val idx = localSizes.indexOfFirst {
                                    it.tipo.equals(sizeType, ignoreCase = true) &&
                                            ClothingFootwearHelper.normalizeTalla(it.nombre).equals(ClothingFootwearHelper.normalizeTalla(sizeName), ignoreCase = true)
                                }
                                if (idx >= 0) {
                                    localSizes[idx] = localSizes[idx].copy(version = serverVersion)
                                    db.saveGestionItems(user, business, "configuracion_tallas", ScreenArgs.json.encodeToString(localSizes))
                                }
                                db.retainSyncedBalanceOperation(item)
                                db.completePending(item)
                            }
                            changed = true
                            continue
                        } else {
                            db.markSyncFailure(item, "RESPUESTA_INVALIDA: Servidor devolvió respuesta incompleta o de otro negocio", true)
                            changed = true
                            continue
                        }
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
                        db.retainSyncedBalanceOperation(item)
                        db.completePending(item)
                    }
                    changed=true
                } catch(e:Exception) {
                    if(e is CancellationException) throw e
                    val status=(e as? io.github.jan.supabase.exceptions.RestException)?.statusCode
                    val local=!started && e is IllegalArgumentException
                    val review=SyncContract.needsReview(status) || e is IllegalArgumentException
                    db.markSyncFailure(item,(if(local) "LOCAL: " else status?.let {"HTTP $it: "}.orEmpty())+e.userMessage(),review)
                    transient=!review;changed=true
                    if(!review) break
                    // A permanent rejection holds only dependent work; independent operations may continue.
                }
            }
            if(changed) {
                if(SessionAccess.localUser()?.id==user) {
                    db.cachedBranches(user,business).forEach {branch ->runCatching {CatalogRepository.refreshBranch(context,business,branch,user)}}
                    runCatching {PayableRepository.load(context,business,user)}
                }
                notifyChanged()
            }
            // Do not keep retrying local preferences or work blocked solely by a manual-review dependency.
            transient || SyncQueuePolicy.next(db.readPending(),user,business,Long.MAX_VALUE)!=null
        }
    }
}
