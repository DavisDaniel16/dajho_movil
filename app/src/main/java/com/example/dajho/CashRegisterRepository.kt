package com.example.dajho

import android.content.Context
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.*

object CashRegisterRepository {
    /** No local optimistic open/close: validate the scalar response before changing cached state. */
    suspend fun change(context:Context,business:Long,owner:String,close:Boolean,amount:String,expectedVersion:Long):String = SyncManager.withSyncPaused {
        val db=DajhoDatabase.getInstance(context)
        val version=expectedVersion
        fun checkScope() {
            if(BusinessSession.scopeVersion!=version || BusinessSession.localUserId!=owner || BusinessSession.selectedId!=business ||
                SyncManager.ownerFor(business)!=owner) throw kotlinx.coroutines.CancellationException("La cuenta o el negocio cambió")
        }
        checkScope()
        check(context.hasInternetConnection()) { "Conéctate para confirmar la operación de caja" }
        if(db.hasSharedPending(business,PendingResource.CASH)) throw CashOperationException(CashFailure.PENDING)
        var sending=false
        var observed=JsonArray(emptyList())
        try {
            val result=CashOperationContract.execute(business,close,amount,read={
                val rows=SupabaseModule.client.postgrest.rpc("listar_gestion",buildJsonObject {
                    put("p_negocio",business);put("p_modulo","caja");put("p_offset",0)
                }).decodeAs<JsonArray>()
                checkScope()
                CashOperationContract.validateRows(rows)
                db.atomic {
                    checkScope()
                    if(db.hasSharedPending(business,PendingResource.CASH)) throw CashOperationException(CashFailure.PENDING)
                    db.saveGestionItems(owner,business,"caja",rows.toString())
                }
                observed=rows
                rows
            },send={ params ->
                checkScope()
                if(db.hasSharedPending(business,PendingResource.CASH)) throw CashOperationException(CashFailure.PENDING)
                sending=true
                SupabaseModule.client.postgrest.rpc(if(close) "cerrar_caja" else "abrir_caja",params).data
            })
            checkScope()
            db.atomic {
                checkScope()
                val updated=if(close) JsonArray(observed.map {row ->
                    if(row.jsonObject["estado"]?.jsonPrimitive?.content!="abierta") row
                    else JsonObject(row.jsonObject+mapOf("estado" to JsonPrimitive("cerrada"),
                        "monto_declarado" to Money.json(Money.amount(amount)),"diferencia" to Money.json(Money.amount(result))))
                }) else JsonArray(listOf(buildJsonObject {
                    put("id",result.toLong());put("negocio_id",business);put("estado","abierta")
                    put("monto_inicial",Money.json(Money.amount(amount)))
                })+observed)
                db.saveGestionItems(owner,business,"caja",updated.toString())
                db.setCajaEstado(business,!close)
            }
            result
        } catch(e:Exception) {
            e.rethrowCancellation()
            logTechnicalFailure("CashRegisterRepository",if(close) "close_cash" else "open_cash",e)
            // The server's unique index also protects races with another device after the SELECT.
            if(!close && (e as? io.github.jan.supabase.exceptions.RestException)?.error=="23505")
                throw CashOperationException(CashFailure.ALREADY_OPEN,e)
            if(sending && e.causeChain().any {it is java.io.IOException})
                throw CashOperationException(CashFailure.UNCONFIRMED,e)
            throw e
        }
    }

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
