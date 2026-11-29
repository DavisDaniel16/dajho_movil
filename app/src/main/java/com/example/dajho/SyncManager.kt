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
    data class SizeValidationResult(
        val isValid: Boolean,
        val isConflict: Boolean,
        val serverVersion: Int = 0,
        val reason: String = ""
    )

    fun validateSizeConfigResponse(item: PendingSyncItem, result: JsonElement?): SizeValidationResult {
        val resObj = result as? JsonObject
            ?: return SizeValidationResult(isValid = false, isConflict = false, reason = "Respuesta no es un objeto JSON válido")

        val isConflict = resObj["conflicto"]?.jsonPrimitive?.booleanOrNull == true
        if (isConflict) {
            val serverVer = resObj["version_servidor"]?.jsonPrimitive?.intOrNull ?: 0
            return SizeValidationResult(isValid = false, isConflict = true, serverVersion = serverVer, reason = "CONFLICTO_VERSION: Servidor en v$serverVer")
        }

        val isSuccess = resObj["conflicto"]?.jsonPrimitive?.booleanOrNull == false
        val resBusiness = resObj["negocio_id"]?.jsonPrimitive?.longOrNull
        val serverId = resObj["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val sizeType = resObj["tipo"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val sizeName = resObj["nombre"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val serverActive = resObj["activo"]?.jsonPrimitive?.booleanOrNull
        val serverVersion = resObj["version"]?.jsonPrimitive?.intOrNull

        val payload = runCatching { ScreenArgs.json.parseToJsonElement(item.payloadJson).jsonObject }.getOrNull()
            ?: return SizeValidationResult(isValid = false, isConflict = false, reason = "Payload local corrupto")

        val reqType = payload["p_tipo"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val reqName = payload["p_nombre"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val reqActive = payload["p_activo"]?.jsonPrimitive?.booleanOrNull
        val reqVersion = payload["p_version"]?.jsonPrimitive?.intOrNull ?: 0

        val expectedVersion = if (reqVersion == 0) 1 else (reqVersion + 1)

        if (!isSuccess) return SizeValidationResult(isValid = false, isConflict = false, reason = "Respuesta de servidor no indica éxito")
        if (resBusiness != item.negocioId) return SizeValidationResult(isValid = false, isConflict = false, reason = "Negocio devuelto ($resBusiness) difiere de la solicitud (${item.negocioId})")
        if (serverId.isBlank()) return SizeValidationResult(isValid = false, isConflict = false, reason = "ID devuelto es nulo o vacío")
        if (!sizeType.equals(reqType, ignoreCase = true)) return SizeValidationResult(isValid = false, isConflict = false, reason = "Tipo devuelto ($sizeType) no coincide con solicitud ($reqType)")
        if (!ClothingFootwearHelper.normalizeTalla(sizeName).equals(ClothingFootwearHelper.normalizeTalla(reqName), ignoreCase = true)) return SizeValidationResult(isValid = false, isConflict = false, reason = "Nombre devuelto ($sizeName) no coincide con solicitud ($reqName)")
        if (serverActive != reqActive) return SizeValidationResult(isValid = false, isConflict = false, reason = "Estado activo devuelto ($serverActive) no coincide con solicitud ($reqActive)")
        if (serverVersion != expectedVersion) return SizeValidationResult(isValid = false, isConflict = false, reason = "Versión devuelta ($serverVersion) no coincide con versión esperada ($expectedVersion)")

        return SizeValidationResult(isValid = true, isConflict = false, serverVersion = serverVersion)
    }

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
        scope.launch {try {syncPending(context.applicationContext)} catch(e:Exception) {if(e is CancellationException) throw e;logTechnicalFailure("SyncManager","triggerSync",e)}}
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
            // Historical local size preferences remain intact. The queue policy skips them without deleting data.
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
                    if(SessionAccess.localUser()?.id!=user) throw CancellationException("La cuenta cambió antes de enviar")
                    var result:JsonElement?=null
                    when(item.tipo) {
                        "subir_ficha_producto" ->ProductMediaService.upload(context,item)
                        "crear_empleado" ->EmployeeService.create(request.parameters)
                        else ->result=SyncContract.executeResponse(item.tipo) {
                            SupabaseModule.client.postgrest.rpc(request.function,request.parameters).data
                        }
                    }
                    if(SessionAccess.localUser()?.id!=user) throw CancellationException("La cuenta cambió durante la solicitud")
                    if (item.tipo == "guardar_talla_config") {
                        val validation = validateSizeConfigResponse(item, result)
                        if (validation.isConflict) {
                            db.markSyncFailure(item, validation.reason, true)
                            changed = true
                            continue
                        } else if (!validation.isValid) {
                            db.markSyncFailure(item, "RESPUESTA_INVALIDA: ${validation.reason}", true)
                            changed = true
                            continue
                        } else {
                            val resObj = result as JsonObject
                            val sizeType = resObj["tipo"]!!.jsonPrimitive.content
                            val sizeName = resObj["nombre"]!!.jsonPrimitive.content
                            val serverVersion = validation.serverVersion

                            val localSizes = SizeCatalogRepository.loadSizesForUser(context, user, business).toMutableList()
                            val idx = localSizes.indexOfFirst {
                                it.tipo.equals(sizeType, ignoreCase = true) &&
                                        ClothingFootwearHelper.normalizeTalla(it.nombre).equals(ClothingFootwearHelper.normalizeTalla(sizeName), ignoreCase = true)
                            }

                            if (idx < 0) {
                                db.markSyncFailure(item, "RESPUESTA_INVALIDA: La talla confirmada no existe en el almacenamiento local de la cuenta", true)
                                changed = true
                                continue
                            }

                            db.atomic {
                                localSizes[idx] = localSizes[idx].copy(id = resObj["id"]!!.jsonPrimitive.content, version = serverVersion)
                                db.saveGestionItems(user, business, "configuracion_tallas", ScreenArgs.json.encodeToString(localSizes))
                                db.retainSyncedBalanceOperation(item)
                                db.completePending(item)
                            }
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
                    logTechnicalFailure("SyncManager","sync_"+item.tipo,e)
                    val status=(e as? io.github.jan.supabase.exceptions.RestException)?.statusCode
                    val local=!started && e is IllegalArgumentException
                    val review=SyncContract.needsReview(status) || e is IllegalArgumentException
                    db.markSyncFailure(item,(if(local) "LOCAL: " else status?.let {"HTTP $it: "}.orEmpty())+e.userMessage(),review)
                    transient=transient || !review;changed=true
                    if(!review && status==401) break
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
