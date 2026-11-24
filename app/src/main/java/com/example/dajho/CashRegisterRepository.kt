package com.example.dajho

import android.content.Context
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.*

object CashRegisterRepository {
    suspend fun refresh(context:Context,business:Long):Boolean {
        val db=DajhoDatabase.getInstance(context)
        if(context.hasInternetConnection()) {
            try {
            val rows=SupabaseModule.client.postgrest.rpc("listar_gestion",buildJsonObject {put("p_negocio",business);put("p_modulo","caja");put("p_offset",0)}).decodeAs<JsonArray>()
            val open=rows.any {it.jsonObject["estado"]?.jsonPrimitive?.content=="abierta"}
            db.saveGestionItems(business,"caja",rows.toString());db.setCajaEstado(business,open)
            return open
            } catch(error:Exception) {
                if(error is kotlinx.coroutines.CancellationException || error is io.github.jan.supabase.exceptions.RestException) throw error
                // A transport failure may use a previously confirmed open cash register.
                return db.isCajaAbierta(business)
            }
        }
        return db.isCajaAbierta(business)
    }
}
