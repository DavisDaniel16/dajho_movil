package com.example.dajho

import android.content.Context
import kotlinx.serialization.json.*

object BusinessOperations {
    suspend fun saveExpense(context:Context,business:Long,data:JsonObject,requestId:String):Long {
        val result=DajhoDatabase.getInstance(context).saveRetailExpense(business,SyncManager.ownerFor(business),data,requestId)
        SyncManager.notifyChanged();SyncManager.triggerSync(context)
        return result
    }
    suspend fun execute(context:Context,business:Long,type:String,data:JsonObject,requestId:String=java.util.UUID.randomUUID().toString()):Long {
        require(type in setOf("compra","abono","gasto")) {"Tipo de operación inválido"}
        val branch=if(type=="compra") StockBranchRepository.ensureSelected(context,business).id else null
        val payload=buildJsonObject {put("p_negocio",business);put("p_tipo",type);put("p_solicitud",requestId);put("p_datos",data);branch?.let {put("_sucursal",it)}}
        val id=DajhoDatabase.getInstance(context).insertOwnedPending(business,type,payload.toString(),requestId,SyncManager.ownerFor(business),"{\"no_local_effects\":true}")
        SyncManager.notifyChanged();SyncManager.triggerSync(context)
        return id
    }
}
