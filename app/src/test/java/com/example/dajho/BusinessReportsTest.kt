package com.example.dajho

import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class BusinessReportsTest {
    @Test fun monthUsesExclusiveEndAndPreviousCalendarMonth() {
        val p = ReportPeriod.resolve("Mes anterior", LocalDate.of(2026, 3, 15))
        assertEquals(LocalDate.of(2026, 2, 1), p.start)
        assertEquals(LocalDate.of(2026, 3, 1), p.end)
        assertEquals(LocalDate.of(2026, 1, 1), p.previous()!!.start)
        assertEquals(p.start, p.previous()!!.end)
    }

    @Test fun weekStartsMondayAndComparesEqualElapsedDays() {
        val p = ReportPeriod.resolve("Esta semana", LocalDate.of(2026, 11, 25))
        assertEquals(LocalDate.of(2026, 11, 23), p.start)
        assertEquals(LocalDate.of(2026, 11, 26), p.end)
        assertEquals(LocalDate.of(2026, 11, 20), p.previous()!!.start)
    }

    @Test fun historyHasNoInventedComparison() {
        assertNull(ReportPeriod.resolve("Todo el historial", LocalDate.of(2026, 11, 23)).previous())
    }

    @Test fun profitUsesHistoricalCostAndExpensesRatherThanPurchasesOrCollections() {
        val r = BusinessReport(ventas = BigDecimal("200"), costo = BigDecimal("20"),
            gastos = BigDecimal("10"), compras = BigDecimal("1000"),
            cobros = BigDecimal("100"), abonos = BigDecimal("20"), cantidad = 1)
        assertEquals(BigDecimal("180"), r.utilidadBruta)
        assertEquals(BigDecimal("170"), r.utilidadOperativa)
        assertEquals(BigDecimal("200.00"), r.ticketPromedio)
        assertEquals(BigDecimal("-890"), r.flujo)
    }

    @Test fun filteredTicketsDoNotClaimWholeBusinessOperatingProfit() {
        val r = BusinessReport(gastos = null, compras = null)
        assertNull(r.utilidadOperativa)
        assertNull(r.flujo)
        assertEquals(BigDecimal("0.00"), r.ticketPromedio)
        assertNull(reportChange(BigDecimal.ONE, BigDecimal.ZERO))
        assertEquals(BigDecimal("-50.0"), reportChange(BigDecimal("50"), BigDecimal("100")))
    }

    @Test fun exportAndScreenShareTheSameSnapshotAndFilters() {
        val r = BusinessReport(ventas = BigDecimal("180.00"), costo = BigDecimal("20.00"),
            cantidad = 1, gastos = null, compras = null)
        val doc = BusinessReportDocument("Mi negocio", "Hoy", "Producto #1",
            ReportSnapshot(r, BusinessReport(ventas = BigDecimal("100.00")), "2026-11-23T12:00:00Z"), "Ayer")
        assertTrue(doc.rows().containsAll(doc.summaryRows()))
        assertEquals(listOf("Ventas netas (incluye fiado)", "$180.00"), doc.summaryRows().first())
        assertTrue(doc.rows().contains(listOf("Filtros de tickets", "Producto #1")))
        assertTrue(doc.rows().contains(listOf("Comparación anterior", "Ayer")))
        assertFalse(doc.summaryRows().any { it.first() == "Resultado operativo" })
    }

    @Test fun decimalAmountsDecodeWithoutBinaryArithmetic() {
        val r = ScreenArgs.json.decodeFromString<BusinessReport>(
            """{"ventas":0.30,"costo":0.10,"gastos":0.10,"compras":0,"cantidad":2}""")
        assertEquals(0, r.utilidadOperativa!!.compareTo(BigDecimal("0.10")))
        assertEquals(BigDecimal("0.15"), r.ticketPromedio)
    }
}
