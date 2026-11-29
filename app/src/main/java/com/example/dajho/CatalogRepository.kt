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
                val baseline=db.branchVariants(owner,negocio,branch)
                val rows=fetch(negocio,branch,query)
                require(SyncManager.ownerFor(negocio)==owner) { "La cuenta cambió" }
                return db.acceptCatalogRefresh(owner,negocio,branch,baseline,rows,query)
            } catch(e:Exception) {
                if(e is kotlinx.coroutines.CancellationException) throw e
                if(!db.hasBranchCache(owner,negocio,branch)) throw e
            }
        }
        require(db.hasBranchCache(owner,negocio,branch)) {"Conéctate una vez para cargar el inventario de esta sucursal"}
        return db.branchVariants(owner,negocio,branch,query)
    }
    internal data class Scope(val business: Long, val owner: String, val branch: Long) {
        fun isCurrent() = BusinessSession.selectedId == business &&
            BusinessSession.localUserId == owner && BusinessSession.branchFor(business) == branch
    }
    internal suspend fun scope(context: Context, business: Long): Scope = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val owner = SyncManager.ownerFor(business)
        Scope(business, owner, StockBranchRepository.ensureSelected(context, business).id)
    }
    internal suspend fun cached(context: Context, scope: Scope, query: String = ""): List<VarianteDto>? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val db = DajhoDatabase.getInstance(context)
            require(scope.isCurrent()) { "La cuenta o sucursal cambió" }
            if (db.hasBranchCache(scope.owner, scope.business, scope.branch) || db.hasBranchPending(scope.owner, scope.business, scope.branch))
                db.branchVariants(scope.owner, scope.business, scope.branch, query) else null
        }

    internal fun observe(context: Context, scope: Scope, query: String = "") =
        cacheFirstLoad(
            local = { cached(context, scope, query) },
            online = { context.hasInternetConnection() },
            remote = {
                val db = DajhoDatabase.getInstance(context)
                require(scope.isCurrent()) { "La cuenta o sucursal cambió" }
                if (db.hasBranchPending(scope.owner, scope.business, scope.branch)) {
                    db.branchVariants(scope.owner, scope.business, scope.branch, query)
                } else {
                    val baseline = db.branchVariants(scope.owner, scope.business, scope.branch)
                    val rows = fetch(scope.business, scope.branch, query)
                    require(scope.isCurrent()) { "La cuenta o sucursal cambió" }
                    db.acceptCatalogRefresh(scope.owner,scope.business,scope.branch,baseline,rows,query)
                }
            }
        )

    suspend fun refreshBranch(context:Context,business:Long,branch:Long,owner:String) {
        val db=DajhoDatabase.getInstance(context)
        if(context.hasInternetConnection() && !db.hasBranchPending(owner,business,branch)) {
            val baseline=db.branchVariants(owner,business,branch)
            val rows=fetch(business,branch,"")
            require(SyncManager.ownerFor(business)==owner) { "La cuenta cambió" }
            db.acceptCatalogRefresh(owner,business,branch,baseline,rows)
        }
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
