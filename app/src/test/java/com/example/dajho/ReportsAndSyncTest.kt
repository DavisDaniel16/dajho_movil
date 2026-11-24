package com.example.dajho

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Test

class ReportsAndSyncTest {

    @Test
    fun profitabilityMetricsCalculation() {
        val totalVentas = 1000.0
        val totalEgresos = 600.0
        val gananciaNeta = totalVentas - totalEgresos
        val margenPct = (gananciaNeta / totalVentas) * 100.0

        assertEquals(400.0, gananciaNeta, 0.001)
        assertEquals(40.0, margenPct, 0.001)
    }

    @Test
    fun topSellingProductsSorting() {
        val productSales = mapOf(
            "Camiseta Azul" to Pair(15, 300.0),
            "Zapatos Deportivos" to Pair(25, 1250.0),
            "Pantalón Jean" to Pair(10, 450.0)
        )

        val sorted = productSales.toList().sortedByDescending { it.second.first }

        assertEquals("Zapatos Deportivos", sorted[0].first)
        assertEquals(25, sorted[0].second.first)
        assertEquals("Camiseta Azul", sorted[1].first)
        assertEquals(15, sorted[1].second.first)
        assertEquals("Pantalón Jean", sorted[2].first)
        assertEquals(10, sorted[2].second.first)
    }

    @Test
    fun purchaseItemSubtotalCalculation() {
        val item1 = buildJsonObject {
            put("variante_id", 101)
            put("cantidad", 5)
            put("costo_unitario", 12.50)
        }
        val item2 = buildJsonObject {
            put("variante_id", 102)
            put("cantidad", 10)
            put("costo_unitario", 8.00)
        }

        val items = listOf(item1, item2)
        var total = 0.0

        items.forEach { item ->
            val qty = item["cantidad"].toString().toInt()
            val cost = item["costo_unitario"].toString().toDouble()
            total += qty * cost
        }

        assertEquals(142.50, total, 0.001)
    }
}
