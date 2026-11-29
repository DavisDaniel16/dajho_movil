package com.example.dajho

import android.content.Context
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString

/** Read-only detail, scoped to the account and business. It sends no financial operations. */
internal object SaleDetailRepository {
    // Composite tenant foreign keys disambiguate the parallel legacy single-column relations.
    internal const val COLUMNS = "*, detalle_venta!detalle_venta_venta_id_negocio_id_fkey(*, variante:variante!detalle_venta_variante_id_negocio_id_fkey(*, producto:producto!variante_producto_id_negocio_id_fkey(nombre))), venta_pago!venta_pago_venta_id_negocio_id_fkey(*), cliente:cliente!venta_cliente_id_negocio_id_fkey(nombre), vendedor:perfil!venta_usuario_id_fkey(nombre)"
    fun observe(context: Context, business: Long, owner: String, seed: SaleDetail) = cacheFirstLoad(
        local = {
            seed.id?.let { DajhoDatabase.getInstance(context).retailCache(owner,business,"sale_detail:$it") }
                ?.let { ScreenArgs.json.decodeFromString<SaleDetail>(it) } ?: seed
        },
        online = { seed.id != null && context.hasInternetConnection() },
        remote = {
            require(SyncManager.ownerFor(business)==owner) { "La cuenta cambió" }
            val row = SupabaseModule.client.from("venta")
                .select(Columns.raw(COLUMNS)) {
                    filter { eq("negocio_id",business);eq("id",requireNotNull(seed.id)) }
                    limit(1)
                }.decodeList<kotlinx.serialization.json.JsonObject>().singleOrNull()
                ?: error("No se pudo consultar el detalle de esta venta")
            var result=SaleDetail.fromJson(row,seed)
            // Existing customer cache can supply a name without another network round trip.
            val db=DajhoDatabase.getInstance(context)
            val customerId=(row["cliente_id"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toLongOrNull()
            db.getClientes(business).firstOrNull { it.id==customerId }?.nombre?.takeIf(String::isNotBlank)?.let {
                result=result.copy(customer=it)
            }
            require(SyncManager.ownerFor(business)==owner) { "La cuenta cambió" }
            db.saveRetailCache(owner,business,"sale_detail:${seed.id}",ScreenArgs.json.encodeToString(result))
            result
        }
    )
}
