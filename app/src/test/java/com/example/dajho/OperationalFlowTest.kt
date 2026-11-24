package com.example.dajho

import org.junit.Assert.*
import org.junit.Test
import kotlinx.serialization.json.*
import java.math.BigDecimal
import java.time.LocalDate

class OperationalFlowTest {
    @Test fun mixedPaymentHasExactTotalDistinctQrAndRequiredReferences() {
        val parts=listOf(PaymentPart("efectivo","10.05"),PaymentPart("qr","20.10","QR-123"),PaymentPart("fiado","5.00"))
        val result=PaymentDraft.validate(BigDecimal("35.15"),parts,5)
        assertEquals("qr",result[1].jsonObject["metodo"]!!.jsonPrimitive.content)
        assertEquals("QR-123",result[1].jsonObject["referencia"]!!.jsonPrimitive.content)
        assertEquals("sin_fecha",result[2].jsonObject["modalidad"]!!.jsonPrimitive.content)
    }
    @Test fun invalidPaymentsNeverProduceAnRpcPayload() {
        val invalid=listOf(
            listOf(PaymentPart("efectivo","9.99")),
            listOf(PaymentPart("efectivo","10.01")),
            listOf(PaymentPart("qr","10.00")),
            listOf(PaymentPart("efectivo","-10.00")),
            listOf(PaymentPart("efectivo","10.001")),
            listOf(PaymentPart("fiado","10.00"))
        )
        invalid.forEach { assertTrue(runCatching {PaymentDraft.validate(BigDecimal.TEN,it,null)}.isFailure) }
    }
    @Test fun fixedDateDebtRejectsPastDatesAndMultipleDebts() {
        val today=LocalDate.of(2026,11,23)
        assertTrue(runCatching {PaymentDraft.validate(BigDecimal.TEN,listOf(PaymentPart("fiado","10.00",dueDate="2026-11-22")),1,today)}.isFailure)
        assertTrue(runCatching {PaymentDraft.validate(BigDecimal.TEN,listOf(PaymentPart("fiado","5.00"),PaymentPart("fiado","5.00")),1,today)}.isFailure)
    }
    @Test fun originalPurchasePayloadReachesTheCorrectDeployedRpc() {
        val data=buildJsonObject {put("proveedor",3);put("items",buildJsonArray {add(buildJsonObject {put("variante_id",9);put("cantidad",2);put("costo_unitario",5)})})}
        val payload=buildJsonObject {put("p_negocio",7);put("p_tipo","compra");put("p_solicitud","stable-request");put("p_datos",data)}
        val request=SyncContract.request(PendingSyncItem(negocioId=7,tipo="operacion_idempotente",payloadJson=payload.toString(),requestId="stable-request"))
        assertEquals("operacion_idempotente",request.function)
        assertEquals("compra",request.parameters["p_tipo"]!!.jsonPrimitive.content)
        assertEquals(data,request.parameters["p_datos"])
        assertEquals("stable-request",request.parameters["p_solicitud"]!!.jsonPrimitive.content)
    }
    @Test fun crossBusinessAndChangedSaleIdentityAreRejected() {
        val wrongBusiness=PendingSyncItem(negocioId=2,tipo="registrar_venta",payloadJson="{\"p_negocio\":1,\"p_uuid_dispositivo\":\"a\"}",requestId="a")
        assertTrue(runCatching {SyncContract.request(wrongBusiness)}.isFailure)
        assertTrue(runCatching {SyncContract.request(wrongBusiness.copy(negocioId=1,requestId="b"))}.isFailure)
    }
    @Test fun serverRejectionsRequireReviewAndTransientErrorsRemainRetryable() {
        assertTrue(SyncContract.needsReview(400));assertTrue(SyncContract.needsReview(409))
        assertTrue(SyncContract.needsReview(403));assertFalse(SyncContract.needsReview(429))
        assertFalse(SyncContract.needsReview(503));assertFalse(SyncContract.needsReview(null))
        assertEquals(900_000L,SyncContract.retryDelay(30))
    }
}
