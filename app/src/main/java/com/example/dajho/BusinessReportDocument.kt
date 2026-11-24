package com.example.dajho

import java.math.BigDecimal
import java.math.RoundingMode

fun reportMoney(value: BigDecimal): String = "$" + value.setScale(2, RoundingMode.HALF_UP).toPlainString()

/** One immutable snapshot feeds the screen and every exported format. */
data class BusinessReportDocument(
    val business: String, val period: String, val filters: String, val snapshot: ReportSnapshot,
    val previousPeriod: String? = null, val offline: Boolean = false
) {
    fun summaryRows(): List<List<String>> {
        val r = snapshot.current
        return buildList {
            add(listOf("Ventas netas (incluye fiado)", reportMoney(r.ventas)))
            add(listOf("Tickets completados", r.cantidad.toString()))
            add(listOf("Ticket promedio", reportMoney(r.ticketPromedio)))
            snapshot.previous?.let {
                add(listOf("Ventas del período anterior", reportMoney(it.ventas)))
                add(listOf("Variación de ventas", reportChange(r.ventas, it.ventas)?.let { p -> "$p%" } ?: "Sin base de comparación"))
            }
            add(listOf("Costo histórico de lo vendido", reportMoney(r.costo)))
            add(listOf("Utilidad bruta", reportMoney(r.utilidadBruta)))
            add(listOf("Margen bruto", r.margenBruto?.let { "$it%" } ?: "Sin ventas"))
            r.gastos?.let { add(listOf("Gastos operativos registrados", reportMoney(it))) }
            r.utilidadOperativa?.let { add(listOf("Resultado operativo", reportMoney(it))) }
            add(listOf("Cobros al vender", reportMoney(r.cobros)))
            add(listOf("Abonos recibidos en el período", reportMoney(r.abonos)))
            add(listOf("Ventas a crédito del período", reportMoney(r.fiado)))
            r.compras?.let { add(listOf("Compras de inventario", reportMoney(it))) }
            r.flujo?.let { add(listOf("Balance de entradas y salidas", reportMoney(it))) }
        }
    }

    fun rows(): List<List<String>> = buildList {
        add(listOf("Negocio", business))
        add(listOf("Período", period))
        add(listOf("Filtros de tickets", filters))
        previousPeriod?.let { add(listOf("Comparación anterior", it)) }
        add(listOf("Generado", snapshot.generatedAt))
        if (offline) add(listOf("Estado", "Copia guardada sin conexión"))
        add(listOf("Criterio", "Ventas por fecha de registro en America/Guayaquil. Abonos por fecha de cobro."))
        add(listOf("Alcance", "Los filtros seleccionan tickets completos. Gastos y compras solo se muestran sin filtros."))
        add(emptyList())
        add(listOf("RESUMEN", "Valor"))
        addAll(summaryRows())
        add(emptyList())
        add(listOf("VENTAS POR DÍA", "Tickets", "Ventas netas"))
        snapshot.current.dias.forEach { add(listOf(it.fecha, it.cantidad.toString(), it.monto.toPlainString())) }
        add(emptyList())
        add(listOf("PRODUCTOS", "Identificador", "Unidades", "Ventas netas"))
        snapshot.current.productos.forEach { add(listOf(it.nombre, "Producto #${it.id}", it.unidades.toString(), it.ingresos.toPlainString())) }
        add(emptyList())
        add(listOf("VARIANTES", "SKU / Talla / Color", "Unidades", "Ventas netas"))
        snapshot.current.variantes.forEach { add(listOf(it.nombre, "SKU: ${it.sku.orEmpty()} / ${it.talla.orEmpty()} / ${it.color.orEmpty()}", it.unidades.toString(), it.ingresos.toPlainString())) }
        add(emptyList())
        add(listOf("MÉTODOS AL VENDER", "Monto"))
        snapshot.current.pagos.forEach { add(listOf(it.metodo, it.monto.toPlainString())) }
        add(emptyList())
        add(listOf("VENDEDOR", "Tickets", "Ventas netas"))
        snapshot.current.empleados.forEach { add(listOf(it.nombre, it.cantidad.toString(), it.monto.toPlainString())) }
    }

    fun shareText(): String = buildString {
        appendLine(business)
        appendLine(period)
        appendLine(filters)
        if (offline) appendLine("Copia guardada sin conexión")
        appendLine("Generado: ${snapshot.generatedAt}")
        summaryRows().forEach { appendLine(it.joinToString(": ")) }
        snapshot.current.productos.take(3).forEach {
            appendLine("${it.nombre}: ${it.unidades} unidades · ${reportMoney(it.ingresos)}")
        }
    }
}
