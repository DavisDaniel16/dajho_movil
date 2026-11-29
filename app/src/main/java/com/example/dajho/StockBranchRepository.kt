package com.example.dajho

import android.content.Context
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*
import kotlinx.coroutines.sync.withLock

@Serializable data class StockBranch(val id:Long,val nombre:String,val es_matriz:Boolean=false)
@Serializable data class BranchContext(val predeterminada:Long,val rol:String,val sucursales:List<StockBranch>)
object StockBranchRepository {
    private val selectionMutex=kotlinx.coroutines.sync.Mutex()
    internal fun cachedSelectedBranch(context:BranchContext?,branchId:Long?):StockBranch? =
        branchId?.let { selected -> context?.sucursales?.firstOrNull { it.id==selected } }

    suspend fun context(context:Context,business:Long,owner:String,refresh:Boolean=true):BranchContext {
        val db=DajhoDatabase.getInstance(context)
        if(refresh && context.hasInternetConnection()) {
            try {
                val value=SupabaseModule.client.postgrest.rpc("contexto_sucursales",buildJsonObject {put("p_negocio",business)}).decodeAs<BranchContext>()
                require(SyncManager.ownerFor(business)==owner) {"La cuenta cambió"}
                db.saveRetailCache(owner,business,"branches",ScreenArgs.json.encodeToString(value));return value
            } catch(e:Exception) {
                if(e is kotlinx.coroutines.CancellationException || e is io.github.jan.supabase.exceptions.RestException) throw e
                if(db.retailCache(owner,business,"branches")==null) throw e
            }
        }
        return db.retailCache(owner,business,"branches")?.let {ScreenArgs.json.decodeFromString(it)} ?: error("Conéctate una vez para cargar las sucursales de este negocio")
    }
    suspend fun ensureSelected(context:Context,business:Long):StockBranch = selectionMutex.withLock {
        val owner=SyncManager.ownerFor(business)
        val prefs=context.getSharedPreferences("retail_branches",Context.MODE_PRIVATE)
        val (options,stored)=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val db=DajhoDatabase.getInstance(context)
            val cached=db.retailCache(owner,business,"branches")?.let {ScreenArgs.json.decodeFromString<BranchContext>(it)}
            val options=cached ?: StockBranchRepository.context(context,business,owner)
            require(options.sucursales.isNotEmpty()) {"No hay sucursales disponibles"}
            options to prefs.getLong("$owner:$business",options.predeterminada)
        }
        // Selection stays on the UI thread: a cancelled load must not undo a newer branch choice.
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
            require(BusinessSession.selectedId==business && BusinessSession.localUserId==owner) {"El negocio cambió; vuelve a abrir esta pantalla"}
            val active=BusinessSession.branchFor(business)
            val branch=cachedSelectedBranch(options,active)
                ?: options.sucursales.firstOrNull {it.id==stored}
                ?: options.sucursales.firstOrNull {it.id==options.predeterminada}
                ?: options.sucursales.first()
            BusinessSession.selectSucursal(branch.id,branch.nombre)
            prefs.edit().putLong("$owner:$business",branch.id).apply()
            branch
        }
    }
    fun select(context:Context,business:Long,owner:String,branch:StockBranch) {
        require(BusinessSession.selectedId==business && BusinessSession.localUserId==owner) {"El negocio cambió"}
        val cached=DajhoDatabase.getInstance(context).retailCache(owner,business,"branches")?.let {ScreenArgs.json.decodeFromString<BranchContext>(it)}
        require(cached?.sucursales?.any {it.id==branch.id}==true) {"Sucursal no disponible"}
        BusinessSession.selectSucursal(branch.id,branch.nombre)
        context.getSharedPreferences("retail_branches",Context.MODE_PRIVATE).edit().putLong("$owner:$business",branch.id).apply()
    }
}
