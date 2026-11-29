package com.example.dajho

import android.content.Context
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.*

object CashRegisterRepository {
    suspend fun refresh(context:Context,business:Long,owner:String=SyncManager.ownerFor(business)):Boolean {
        val db=DajhoDatabase.getInstance(context)
        require(SyncManager.ownerFor(business)==owner && BusinessSession.selectedId==business) {"La cuenta o el negocio cambiaron"}
        if(db.hasSharedPending(business,PendingResource.CASH)) return db.isCajaAbierta(business)
        if(context.hasInternetConnection()) {
            try {
            val rows=SupabaseModule.client.postgrest.rpc("listar_gestion",buildJsonObject {put("p_negocio",business);put("p_modulo","caja");put("p_offset",0)}).decodeAs<JsonArray>()
            val open=rows.any {it.jsonObject["estado"]?.jsonPrimitive?.content=="abierta"}
            require(SyncManager.ownerFor(business)==owner && BusinessSession.selectedId==business) {"La cuenta o el negocio cambiaron"}
            return db.atomic {
                if(db.hasSharedPending(business,PendingResource.CASH)) db.isCajaAbierta(business)
                else {
                    db.saveGestionItems(owner,business,"caja",rows.toString());db.setCajaEstado(business,open)
                    open
                }
            }
            } catch(error:Exception) {
                error.rethrowCancellation()
                logTechnicalFailure("CashRegisterRepository","refresh",error)
                if(error is io.github.jan.supabase.exceptions.RestException || error.causeChain().none {it is java.io.IOException}) throw error
                // A transport failure may use a previously confirmed open cash register.
                require(SyncManager.ownerFor(business)==owner && BusinessSession.selectedId==business) {"La cuenta o el negocio cambiaron"}
                return db.isCajaAbierta(business)
            }
        }
        return db.isCajaAbierta(business)
    }
}
