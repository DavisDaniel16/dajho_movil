package com.example.dajho

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QrProductContractTest {
    private fun payload(raw: String): QrPayload =
        requireNotNull((QrPayload.parse(raw) as QrPayloadParseResult.Valid).payload)

    @Test
    fun acceptsSkuWithoutChangingItsIdentity() {
        val result = QrPayload.parse("cam-01/azul-M")

        assertEquals(QrPayloadParseResult.Valid(payload("cam-01/azul-M")), result)
    }

    @Test
    fun rejectsEmptyAndExecutablePayloads() {
        assertTrue(QrPayload.parse("   ") is QrPayloadParseResult.Invalid)
        assertTrue(QrPayload.parse("https://example.invalid/product/CAM-01") is QrPayloadParseResult.Invalid)
        assertTrue(QrPayload.parse("""{"sku":"CAM-01"}""") is QrPayloadParseResult.Invalid)
    }

    @Test
    fun rejectsPayloadWithChangedBoundaryWhitespace() {
        assertTrue(QrPayload.parse(" CAM-01") is QrPayloadParseResult.Invalid)
        assertTrue(QrPayload.parse("CAM-01\n") is QrPayloadParseResult.Invalid)
    }

    @Test
    fun transitionsFromDetectionToVisibleAndLost() {
        val machine = QrProductStateMachine()
        val payload = payload("CAM-01")

        val request = requireNotNull(machine.onDetection("CAM-01"))
        assertEquals(payload, (machine.state as QrProductState.LookingUpProduct).payload)
        assertEquals(request.requestId, (machine.state as QrProductState.LookingUpProduct).requestId)

        machine.onProductFound(
            requestId = request.requestId,
            source = ProductDataSource.LOCAL_CACHE,
            observedAtEpochMillis = 123L
        )
        assertEquals(
            QrProductState.ProductVisible(payload, ProductDataSource.LOCAL_CACHE, 123L),
            machine.state
        )

        machine.onTrackingLost()
        assertEquals(QrProductState.TrackingLost, machine.state)
        machine.resumeSearching()
        assertEquals(QrProductState.SearchingQr, machine.state)
    }

    @Test
    fun keepsAnOlderProductFromBeingMarkedVisibleAfterASecondScan() {
        val machine = QrProductStateMachine()

        val oldRequest = requireNotNull(machine.onDetection("CAM-01"))
        val currentRequest = requireNotNull(machine.onDetection("ZAP-38"))
        machine.onProductFound(oldRequest.requestId, ProductDataSource.NETWORK, 456L)

        assertEquals(currentRequest.payload, (machine.state as QrProductState.LookingUpProduct).payload)
        machine.onProductFound(currentRequest.requestId, ProductDataSource.NETWORK, 789L)

        assertEquals(
            QrProductState.ProductVisible(payload("ZAP-38"), ProductDataSource.NETWORK, 789L),
            machine.state
        )
    }
}
