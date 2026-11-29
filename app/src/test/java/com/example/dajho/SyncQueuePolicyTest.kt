package com.example.dajho

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class SyncQueuePolicyTest {
    private fun row(id:Long,type:String,payload:JsonObject,status:String="pendiente",retry:Long=0)=
        PendingSyncItem(id=id,negocioId=6,tipo=type,payloadJson=payload.toString(),
            requestId="request-$id",ownerId="owner",status=status,nextRetry=retry)
    private fun sale(id:Long,variant:Long=10,status:String="pendiente",retry:Long=0)=
        row(id,"registrar_venta",buildJsonObject {
            put("p_negocio",6);put("_sucursal",132);put("p_uuid_dispositivo","request-$id")
            put("p_items",buildJsonArray {add(buildJsonObject {put("variante_id",variant);put("cantidad",1)})})
        },status,retry)
    private fun sizes(id:Long)=row(id,"guardar_catalogo",buildJsonObject {
        put("p_negocio",6);put("p_modulo","configuracion_tallas");put("p_datos",buildJsonArray {})
    })

    @Test fun unsupportedSizeConfigurationDoesNotOccupyTheSaleQueueHead() {
        val sale=sale(80)
        assertEquals(sale,SyncQueuePolicy.next(listOf(sizes(1),sizes(2),sale),"owner",6,1000))
        val old=sizes(1).copy(status="requiere_revision",lastError="HTTP 401: Sesión vencida")
        assertTrue(SyncContract.authenticationRetries(listOf(old),"owner",6).isEmpty())
    }

    @Test fun productNameReviewDoesNotBlockAnIndependentSale() {
        val edit=row(3,"editar_producto",buildJsonObject {put("p_negocio",6);put("p_producto",1);put("p_nombre","Botín")},"requiere_revision")
        val sale=sale(80)
        assertEquals(sale,SyncQueuePolicy.next(listOf(edit,sale),"owner",6,1000))
    }

    @Test fun rejectedStockChangeBlocksItsDependentSaleButNotOtherVariants() {
        val edit=row(3,"editar_variante_idempotente",buildJsonObject {
            put("p_negocio",6);put("_sucursal",132)
            put("p_datos",buildJsonObject {put("p_variante",10);put("p_stock",20)})
        },"requiere_revision")
        val dependent=sale(80,10)
        assertNull(SyncQueuePolicy.next(listOf(edit,dependent),"owner",6,1000))
        assertEquals(sale(81,11),SyncQueuePolicy.next(listOf(edit,sale(81,11)),"owner",6,1000))
    }

    @Test fun delayedFinancialOperationPreservesOrderOfLaterFinancialEffects() {
        val first=sale(80,retry=2000)
        assertNull(SyncQueuePolicy.next(listOf(first,sale(81)),"owner",6,1000))
    }

    @Test fun unknownRejectedOperationRemainsAConservativeBarrier() {
        val unknown=row(1,"operacion_desconocida",buildJsonObject {put("p_negocio",6)},"requiere_revision")
        assertNull(SyncQueuePolicy.next(listOf(unknown,sale(80)),"owner",6,1000))
    }

    @Test fun selectionNeverCrossesAnOwnerOrBusinessBoundary() {
        val otherOwner=sale(1).copy(ownerId="other")
        val otherBusiness=sale(2).copy(negocioId=8)
        assertNull(SyncQueuePolicy.next(listOf(otherOwner,otherBusiness),"owner",6,1000))
    }
}
