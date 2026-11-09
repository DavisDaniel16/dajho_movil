package com.example.dajho

import org.junit.Assert.*
import org.junit.Test

class ArProjectionTest {
    @Test fun hidesTargetsBehindCameraOrOutsideViewport() {
        assertNull(ArProjection.screen(floatArrayOf(0f, 0f, 0f, -1f), 100, 200))
        assertNull(ArProjection.screen(floatArrayOf(2f, 0f, 0f, 1f), 100, 200))
        assertNull(ArProjection.screen(floatArrayOf(Float.NaN, 0f, 0f, 1f), 100, 200))
    }
    @Test fun projectsAnchorAndInvertsScreenYAxis() {
        assertEquals(ArScreenPoint(50f, 100f), ArProjection.screen(floatArrayOf(0f, 0f, 0f, 1f), 100, 200))
        assertEquals(ArScreenPoint(100f, 0f), ArProjection.screen(floatArrayOf(1f, 1f, 0f, 1f), 100, 200))
    }
}
