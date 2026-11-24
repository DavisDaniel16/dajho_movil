package com.example.dajho

import android.content.Context
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.*

object CatalogRepository {
    data class ExactLookup(val variante:VarianteDto?,val source:ProductDataSource,val observedAtEpochMillis:Long?)
    suspend fun findExact(negocio:Long,sku:String,context:Context):ExactLookup {
        val owner=SyncManager.ownerFor(negocio);val branch=StockBranchRepository.ensureSelected(context,negocio).id
        val db=DajhoDatabase.getInstance(context)
        if(context.hasInternetConnection() && !db.hasBranchPending(owner,negocio,branch)) {
            try {return ExactLookup(fetch(negocio,branch,sku).firstOrNull {it.sku==sku},ProductDataSource.NETWORK,System.currentTimeMillis())}
            catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e}
        }
        return ExactLookup(db.branchVariants(owner,negocio,branch,sku).firstOrNull {it.sku==sku},ProductDataSource.LOCAL_CACHE,null)
    }
    suspend fun load(negocio:Long,query:String="",context:Context?=null,forceRefresh:Boolean=false):List<VarianteDto> {
        if(context==null) return fetch(negocio,null,query)
        val owner=SyncManager.ownerFor(negocio);val branch=StockBranchRepository.ensureSelected(context,negocio).id
        val db=DajhoDatabase.getInstance(context)
        if(db.hasBranchPending(owner,negocio,branch)) return db.branchVariants(owner,negocio,branch,query)
        if(context.hasInternetConnection()) {
            try {
                val rows=fetch(negocio,branch,query)
                return db.atomic {
                    if(db.hasBranchPending(owner,negocio,branch)) db.branchVariants(owner,negocio,branch,query)
                    else rows.also {if(query.isBlank()) db.saveBranchVariants(owner,negocio,branch,it)}
                }
            } catch(e:Exception) {
                if(e is kotlinx.coroutines.CancellationException) throw e
                if(!db.hasBranchCache(owner,negocio,branch)) throw e
            }
        }
        require(db.hasBranchCache(owner,negocio,branch)) {"Conéctate una vez para cargar el inventario de esta sucursal"}
        return db.branchVariants(owner,negocio,branch,query)
    }
    suspend fun refreshBranch(context:Context,business:Long,branch:Long,owner:String) {
        val db=DajhoDatabase.getInstance(context)
        if(context.hasInternetConnection() && !db.hasBranchPending(owner,business,branch)) db.saveBranchVariants(owner,business,branch,fetch(business,branch,""))
    }
    private suspend fun fetch(business:Long,branch:Long?,query:String):List<VarianteDto> {
        val all=mutableListOf<VarianteDto>()
        do {
            val page=SupabaseModule.client.postgrest.rpc(if(branch==null) "catalogo_variantes" else "catalogo_sucursal",buildJsonObject {
                put("p_negocio",business);branch?.let {put("p_sucursal",it)};put("p_busqueda",query);put("p_offset",all.size);put("p_limite",200)
            }).decodeList<VarianteDto>()
            all.addAll(page)
        } while(page.size==200)
        return all
    }
}
