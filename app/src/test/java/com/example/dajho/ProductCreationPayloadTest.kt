package com.example.dajho

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ProductCreationPayloadTest {
    private val request="709f8dab-b660-4c37-92d4-479501f8e91e"
    private fun variant()=VarianteInputDto(sku="JEAN-38-AZU",talla="38",color="Azul",
        precioCosto="10.25",precioVenta="20.50",precioMinimo="12.00",stock="1",stockMinimo="5")
    private fun payload(variants:List<VarianteInputDto> = listOf(variant()),content:ProductContent=ProductContent())=
        ProductCreationPayload.build(7,3,request,"Levi's 501","Levi's",2,4,variants,content)

    @Test fun queuedProductReachesTheDeployedBranchRpcWithItsExactArguments() {
        val envelope=payload()
        val rpc=SyncContract.request(PendingSyncItem(negocioId=7,tipo="crear_producto_offline",
            payloadJson=envelope.toString(),requestId=request,ownerId="owner"))
        assertEquals("operacion_sucursal",rpc.function)
        assertEquals(3L,rpc.parameters.getValue("p_sucursal").jsonPrimitive.long)
        assertEquals(request,rpc.parameters.getValue("p_solicitud").jsonPrimitive.content)
        assertEquals("producto",rpc.parameters.getValue("p_tipo").jsonPrimitive.content)
        val data=rpc.parameters.getValue("p_datos").jsonObject
        assertEquals(setOf("p_nombre","p_marca","p_categoria","p_temporada","p_variantes"),data.keys)
        assertEquals(2L,data.getValue("p_categoria").jsonPrimitive.long)
        assertEquals(4L,data.getValue("p_temporada").jsonPrimitive.long)
        val row=data.getValue("p_variantes").jsonArray.single().jsonObject
        assertEquals(5,row.getValue("stock_minimo").jsonPrimitive.int)
        assertEquals(1,row.getValue("stock_actual").jsonPrimitive.int)
        assertEquals("12.00",row.getValue("precio_minimo").jsonPrimitive.content)
    }

    @Test fun productContentRemainsStructuredLocallyAndNeverLeaksIntoProductRpcArguments() {
        val content=ProductContent("Mezclilla",false,listOf(ProductPhoto("photo",localFile="private.webp",sha256="hash")))
        val envelope=payload(content=content)
        assertEquals(content,ScreenArgs.json.decodeFromJsonElement<ProductContent>(envelope.getValue("_ficha")))
        val rpc=SyncContract.request(PendingSyncItem(negocioId=7,tipo="crear_producto_offline",
            payloadJson=envelope.toString(),requestId=request))
        assertFalse(rpc.parameters.toString().contains("private.webp"))
        assertFalse(rpc.parameters.toString().contains("_ficha"))
    }

    @Test fun invalidPricesAndAlertMinimumAreRejectedBeforeQueueing() {
        assertTrue(runCatching {payload(listOf(variant().copy(precioCosto="0")))}.isFailure)
        assertTrue(runCatching {payload(listOf(variant().copy(precioMinimo="5")))}.isFailure)
        assertTrue(runCatching {payload(listOf(variant().copy(stockMinimo="abc")))}.isFailure)
    }
}
