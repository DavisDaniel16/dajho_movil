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
}
