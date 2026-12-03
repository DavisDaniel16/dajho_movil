package com.example.dajho

import android.content.Context
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString

/** Read the deployed fiado contract through the signed-in client and its existing RLS. */
internal object DebtHistoryRepository {
    private const val CACHE="receivables_history_v1"
    internal suspend fun fetch(client:SupabaseClient,business:Long):List<DeudaDto> {
        val all=mutableListOf<DeudaDto>()
        do {
            val page=client.from("fiado").select(Columns.raw(
                "id,cliente_id,venta_id,monto_original,saldo,estado,fecha_vencimiento,"+
                    "cliente:cliente!fiado_cliente_id_negocio_id_fkey(id,nombre,telefono),"+
                    "venta:venta!fiado_venta_id_negocio_id_fkey(id,fecha_dispositivo,"+
                    "detalle_venta:detalle_venta!detalle_venta_venta_id_negocio_id_fkey(cantidad,"+
                    "variante:variante!detalle_venta_variante_id_negocio_id_fkey(id,sku,talla,color,"+
                    "producto:producto!variante_producto_id_negocio_id_fkey(nombre))))"
            )) {
                filter {eq("negocio_id",business)}
                order("id",Order.ASCENDING)
                range(all.size.toLong(),all.size.toLong()+199)
            }.decodeList<DeudaDto>()
            all.addAll(page)
        } while(page.size==200)
        return all
    }
    internal fun completeCache(db:DajhoDatabase,owner:String,business:Long):Boolean=db.retailCache(owner,business,CACHE)!=null
    internal fun cached(db:DajhoDatabase,owner:String,business:Long):List<DeudaDto> {
        val history=db.retailCache(owner,business,CACHE)?.let {ScreenArgs.json.decodeFromString<List<DeudaDto>>(it)}.orEmpty()
        // Active local balances take precedence; retain paid/cancelled history absent from the pending-only RPC.
        return merge(db.getDeudas(business),history)
    }
    internal fun merge(local:List<DeudaDto>,history:List<DeudaDto>):List<DeudaDto> =
        local + history.filter {old -> old.estado in setOf("pagado","anulado") && local.none {it.id==old.id}}

    suspend fun load(context:Context,business:Long,owner:String):List<DeudaDto> = withContext(Dispatchers.IO) {
        val db=DajhoDatabase.getInstance(context)
        val version=BusinessSession.scopeVersion
        fun checkScope() {
            if(BusinessSession.scopeVersion!=version || BusinessSession.localUserId!=owner || BusinessSession.selectedId!=business)
                throw kotlinx.coroutines.CancellationException("La cuenta o el negocio cambiaron")
        }
        checkScope()
        if(!context.hasInternetConnection() || db.hasSharedPending(business,PendingResource.DEBTS)) return@withContext cached(db,owner,business)
        val rows=fetch(SupabaseModule.client,business)
        checkScope()
        db.atomic {
            checkScope()
            if(db.hasSharedPending(business,PendingResource.DEBTS)) cached(db,owner,business)
            else {
                db.saveDeudas(owner,business,rows)
                db.saveRetailCache(owner,business,CACHE,ScreenArgs.json.encodeToString(rows))
                rows
            }
        }
    }
}
