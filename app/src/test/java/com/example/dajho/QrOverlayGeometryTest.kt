package com.example.dajho

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QrOverlayGeometryTest {
    @Test
    fun usesViewReferencedCornersAndKeepsTheCenter() {
        val frame = QrOverlayGeometry.fromDetection(
            bounds = QrRect(100f, 80f, 220f, 200f),
            corners = listOf(
                QrPoint(100f, 80f),
                QrPoint(220f, 80f),
                QrPoint(220f, 200f),
                QrPoint(100f, 200f)
            ),
            viewportWidth = 400f,
            viewportHeight = 400f
        )

        assertEquals(QrRect(100f, 80f, 220f, 200f), frame?.bounds)
        assertEquals(QrPoint(160f, 140f), frame?.center)
        assertTrue(frame!!.connector.x > frame.center.x)
        assertTrue(frame.connector.y > frame.center.y)
    }

    @Test
    fun rejectsInvalidOrOutOfViewportDetections() {
        assertNull(
            QrOverlayGeometry.fromDetection(
                bounds = QrRect(40f, 40f, 40f, 80f),
                corners = emptyList(),
                viewportWidth = 400f,
                viewportHeight = 400f
            )
        )
        assertNull(
            QrOverlayGeometry.fromDetection(
                bounds = QrRect(500f, 40f, 600f, 140f),
                corners = emptyList(),
                viewportWidth = 400f,
                viewportHeight = 400f
            )
        )
    }

    @Test
    fun clearsAfterTheConfiguredNumberOfMissingFrames() {
        val tracker = QrOverlayTracker(missingFrameTolerance = 2)
        val detection = QrOverlayFrame(
            bounds = QrRect(10f, 10f, 50f, 50f),
            center = QrPoint(30f, 30f),
            connector = QrPoint(70f, 70f)
        )

        assertEquals(detection, tracker.update(detection))
        assertEquals(detection, tracker.update(null))
        assertNull(tracker.update(null))
    }

    @Test
    fun keepsConnectorInsideViewportForPartiallyVisibleDetection() {
        val frame = QrOverlayGeometry.fromDetection(
            bounds = QrRect(-500f, -400f, 10f, 20f),
            corners = listOf(
                QrPoint(-500f, -400f),
                QrPoint(10f, -400f),
                QrPoint(10f, 20f),
                QrPoint(-500f, 20f)
            ),
            viewportWidth = 400f,
            viewportHeight = 400f
        )

        assertTrue(frame!!.connector.x >= 0f)
        assertTrue(frame.connector.y >= 0f)
        assertTrue(frame.connector.x <= 392f)
        assertTrue(frame.connector.y <= 392f)
    }

    @Test
    fun smoothsFramesUsingTheConfiguredFactor() {
        val tracker = QrOverlayTracker(smoothingFactor = 0.5f)
        val first = QrOverlayFrame(
            bounds = QrRect(0f, 0f, 100f, 100f),
            center = QrPoint(50f, 50f),
            connector = QrPoint(98f, 98f)
        )
        val second = QrOverlayFrame(
            bounds = QrRect(100f, 100f, 300f, 300f),
            center = QrPoint(200f, 200f),
            connector = QrPoint(248f, 248f)
        )

        assertEquals(first, tracker.update(first))
        assertEquals(
            QrOverlayFrame(
                bounds = QrRect(50f, 50f, 200f, 200f),
                center = QrPoint(125f, 125f),
                connector = QrPoint(173f, 173f)
            ),
            tracker.update(second)
        )
    }

    @Test
    fun placesProductPanelBesideTrackedQrWhenThereIsRoom() {
        val frame = QrOverlayFrame(
            bounds = QrRect(100f, 100f, 150f, 150f),
            center = QrPoint(125f, 125f),
            connector = QrPoint(173f, 173f)
        )

        val position = QrOverlayGeometry.productPanelPosition(
            frame = frame,
            viewportWidth = 400f,
            viewportHeight = 400f,
            panelWidth = 100f,
            panelHeight = 80f,
            gap = 12f
        )

        assertEquals(QrPoint(162f, 85f), position)
    }

    @Test
    fun keepsProductPanelInsideViewportWhenQrIsNearAnEdge() {
        val frame = QrOverlayFrame(
            bounds = QrRect(350f, 50f, 390f, 90f),
            center = QrPoint(370f, 70f),
            connector = QrPoint(398f, 98f)
        )

        val position = QrOverlayGeometry.productPanelPosition(
            frame = frame,
            viewportWidth = 400f,
            viewportHeight = 300f,
            panelWidth = 100f,
            panelHeight = 80f,
            gap = 12f
        )

        assertEquals(QrPoint(238f, 30f), position)
    }
}
