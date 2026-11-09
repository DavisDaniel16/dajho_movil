package com.example.dajho

import org.junit.Assert.*
import org.junit.Test

class GeoPointTest {
    @Test fun rejectsCoordinatesOutsideEarthAndNonFiniteValues() {
        for ((lat, lon) in listOf(91.0 to 0.0, 0.0 to -181.0, Double.NaN to 0.0, 0.0 to Double.POSITIVE_INFINITY)) {
            assertTrue(runCatching { GeoPoint(lat, lon) }.isFailure)
        }
    }

    @Test fun routeContainsOnlyValidatedCoordinates() {
        val point = GeoPoint(-1.59, -79.0)
        assertEquals("https://www.google.com/maps/dir/?api=1&destination=-1.59,-79.0", point.routeUrl())
    }

    @Test fun supportsBoundaryCoordinates() {
        assertEquals(90.0, GeoPoint(90.0, 180.0).latitude, 0.0)
        assertEquals(-180.0, GeoPoint(-90.0, -180.0).longitude, 0.0)
    }
}
