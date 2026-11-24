package com.example.dajho

import android.content.Context
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*

@Serializable data class StockBranch(val id:Long,val nombre:String,val es_matriz:Boolean=false)
@Serializable data class BranchContext(val predeterminada:Long,val rol:String,val sucursales:List<StockBranch>)
object StockBranchRepository {
    suspend fun context(context:Context,business:Long,owner:String,refresh:Boolean=true):BranchContext {
        val db=DajhoDatabase.getInstance(context)
        if(refresh && context.hasInternetConnection()) {
            try {
                val value=SupabaseModule.client.postgrest.rpc("contexto_sucursales",buildJsonObject {put("p_negocio",business)}).decodeAs<BranchContext>()
                db.saveRetailCache(owner,business,"branches",ScreenArgs.json.encodeToString(value));return value
            } catch(e:Exception) {
                if(e is kotlinx.coroutines.CancellationException || e is io.github.jan.supabase.exceptions.RestException) throw e
                if(db.retailCache(owner,business,"branches")==null) throw e
            }
        }
        return db.retailCache(owner,business,"branches")?.let {ScreenArgs.json.decodeFromString(it)} ?: error("Conéctate una vez para cargar las sucursales de este negocio")
    }
    suspend fun ensureSelected(context:Context,business:Long):StockBranch {
        val owner=SyncManager.ownerFor(business)
        val options=this.context(context,business,owner)
        require(options.sucursales.isNotEmpty()) {"No hay sucursales disponibles"}
        val prefs=context.getSharedPreferences("retail_branches",Context.MODE_PRIVATE)
        val preferred=BusinessSession.branchFor(business) ?: prefs.getLong("$owner:$business",options.predeterminada)
        val branch=options.sucursales.firstOrNull {it.id==preferred} ?: options.sucursales.firstOrNull {it.id==options.predeterminada} ?: options.sucursales.first()
        require(BusinessSession.selectedId==business && BusinessSession.localUserId==owner) {"El negocio cambió; vuelve a abrir esta pantalla"}
        BusinessSession.selectSucursal(branch.id,branch.nombre);prefs.edit().putLong("$owner:$business",branch.id).apply()
        return branch
    }
    fun select(context:Context,business:Long,owner:String,branch:StockBranch) {
        require(BusinessSession.selectedId==business && BusinessSession.localUserId==owner) {"El negocio cambió"}
        val cached=DajhoDatabase.getInstance(context).retailCache(owner,business,"branches")?.let {ScreenArgs.json.decodeFromString<BranchContext>(it)}
        require(cached?.sucursales?.any {it.id==branch.id}==true) {"Sucursal no disponible"}
        BusinessSession.selectSucursal(branch.id,branch.nombre)
        context.getSharedPreferences("retail_branches",Context.MODE_PRIVATE).edit().putLong("$owner:$business",branch.id).apply()
    }
}
