package com.example.dajho

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class ProviderMapFilterTest {

    private val providers = listOf(
        buildJsonObject {
            put("id", "1")
            put("nombre", "Distribuidora San José")
            put("identificacion", "0991234567001")
            put("telefono", "0987654321")
        },
        buildJsonObject {
            put("id", "2")
            put("nombre", "Comercial Del Sur")
            put("identificacion", "0997654321001")
            put("telefono", "0912345678")
        },
        buildJsonObject {
            put("id", "3")
            put("nombre", "Importadora Norte")
            put("identificacion", "1790001112001")
            put("telefono", "022334455")
        }
    )

    private val locations = listOf(
        ProviderLocation(1L, "Av. Centro #123, Guayaquil, Ecuador", GeoPoint(-1.5926, -79.0000)),
        ProviderLocation(2L, "Calle Sur #456, Guayaquil, Ecuador", GeoPoint(-1.6500, -79.0000)),
        ProviderLocation(3L, "Sector Norte, Quito, Ecuador", GeoPoint(-1.8500, -79.0000))
    )

    @Test
    fun filterByPersonDirectlyMatchesNamePhoneOrId() {
        val searchByName = filterByPerson(providers, locations, "San José")
        assertEquals(1, searchByName.size)
        assertEquals("1", searchByName.first().str("id"))

        val searchByPhone = filterByPerson(providers, locations, "0912345678")
        assertEquals(1, searchByPhone.size)
        assertEquals("2", searchByPhone.first().str("id"))
    }

    @Test
    fun filterByLocationAndRadiusMatchesCityCountryAndDistance() {
        val centerLat = -1.5926
        val centerLon = -79.0000

        val guayaquil5km = filterByLocationAndRadius(providers, locations, "Guayaquil", 5.0, centerLat, centerLon)
        assertEquals(1, guayaquil5km.size)
        assertEquals("1", guayaquil5km.first().str("id"))

        val guayaquil20km = filterByLocationAndRadius(providers, locations, "Guayaquil", 20.0, centerLat, centerLon)
        assertEquals(2, guayaquil20km.size)

        val quitoAllRadius = filterByLocationAndRadius(providers, locations, "Quito", 100.0, centerLat, centerLon)
        assertEquals(1, quitoAllRadius.size)
        assertEquals("3", quitoAllRadius.first().str("id"))
    }

    @Test
    fun emptyFilterReturnsAllProviders() {
        val all = filterByPerson(providers, locations, "")
        assertEquals(3, all.size)
    }

    private fun filterByPerson(
        list: List<JsonObject>,
        locs: List<ProviderLocation>,
        query: String
    ): List<JsonObject> {
        if (query.isBlank()) return list
        return list.filter { p ->
            val pId = p.str("id")
            val locAddr = locs.firstOrNull { it.providerId.toString() == pId }?.address.orEmpty()
            p.str("nombre").contains(query, ignoreCase = true) ||
                p.str("identificacion").contains(query, ignoreCase = true) ||
                p.str("telefono").contains(query, ignoreCase = true) ||
                locAddr.contains(query, ignoreCase = true)
        }
    }

    private fun filterByLocationAndRadius(
        list: List<JsonObject>,
        locs: List<ProviderLocation>,
        locationQuery: String,
        radiusKm: Double,
        centerLat: Double,
        centerLon: Double
    ): List<JsonObject> {
        return list.filter { p ->
            val pId = p.str("id")
            val loc = locs.firstOrNull { it.providerId.toString() == pId }
            if (loc == null) false
            else {
                val matchesText = locationQuery.isBlank() ||
                    loc.address.contains(locationQuery, ignoreCase = true) ||
                    p.str("nombre").contains(locationQuery, ignoreCase = true)
                val dist = calculateDistanceKm(centerLat, centerLon, loc.point.latitude, loc.point.longitude)
                val matchesRadius = radiusKm <= 0 || dist <= radiusKm
                matchesText && matchesRadius
            }
        }
    }

    private fun calculateDistanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }
}
