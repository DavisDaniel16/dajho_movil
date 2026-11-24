@file:kotlinx.serialization.UseSerializers(com.example.dajho.ReportMoneySerializer::class)
package com.example.dajho

import kotlinx.serialization.*
import kotlinx.serialization.descriptors.*
import kotlinx.serialization.encoding.*
import kotlinx.serialization.json.*
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

object ReportMoneySerializer : KSerializer<BigDecimal> {
    override val descriptor = PrimitiveSerialDescriptor("ReportMoney", PrimitiveKind.STRING)
    override fun deserialize(decoder: Decoder): BigDecimal =
        if (decoder is JsonDecoder) decoder.decodeJsonElement().jsonPrimitive.content.toBigDecimal()
        else decoder.decodeString().toBigDecimal()
    override fun serialize(encoder: Encoder, value: BigDecimal) = encoder.encodeString(value.toPlainString())
}

@Serializable data class ReportOption(val id: String, val nombre: String)
@Serializable data class ReportProduct(
    val id: Long, val nombre: String, val unidades: Long, val ingresos: BigDecimal,
    val sku: String? = null, val talla: String? = null, val color: String? = null
)
@Serializable data class ReportPayment(val metodo: String, val monto: BigDecimal)
@Serializable data class ReportDay(val fecha: String, val monto: BigDecimal, val cantidad: Long)
@Serializable data class ReportEmployee(val id: String, val nombre: String, val monto: BigDecimal, val cantidad: Long)
@Serializable data class BusinessReport(
    val ventas: BigDecimal = BigDecimal.ZERO, val costo: BigDecimal = BigDecimal.ZERO,
    val cantidad: Long = 0, val gastos: BigDecimal? = BigDecimal.ZERO,
    val compras: BigDecimal? = BigDecimal.ZERO, val cobros: BigDecimal = BigDecimal.ZERO,
    val abonos: BigDecimal = BigDecimal.ZERO, val fiado: BigDecimal = BigDecimal.ZERO,
    val productos: List<ReportProduct> = emptyList(), val variantes: List<ReportProduct> = emptyList(),
    val pagos: List<ReportPayment> = emptyList(), val dias: List<ReportDay> = emptyList(),
    val empleados: List<ReportEmployee> = emptyList(),
    val opcionesEmpleado: List<ReportOption> = emptyList(), val opcionesProducto: List<ReportOption> = emptyList()
) {
    val utilidadBruta get() = ventas - costo
    val margenBruto get() = if (ventas.signum() == 0) null
        else utilidadBruta.multiply(BigDecimal(100)).divide(ventas, 1, RoundingMode.HALF_UP)
    val utilidadOperativa get() = gastos?.let { utilidadBruta - it }
    val flujo get() = compras?.let { c -> gastos?.let { cobros + abonos - c - it } }
    val ticketPromedio get() = if (cantidad == 0L) BigDecimal("0.00")
        else ventas.divide(cantidad.toBigDecimal(), 2, RoundingMode.HALF_UP)
}

fun reportChange(current: BigDecimal, previous: BigDecimal): BigDecimal? =
    if (previous.signum() == 0) null
    else (current - previous).multiply(BigDecimal(100)).divide(previous.abs(), 1, RoundingMode.HALF_UP)

data class ReportPeriod(val start: LocalDate?, val end: LocalDate?, private val calendarMonth: Boolean = false) {
    fun previous(): ReportPeriod? {
        val s = start ?: return null
        val e = end ?: return null
        return if (calendarMonth) ReportPeriod(s.minusMonths(1), s)
        else ReportPeriod(s.minusDays(java.time.temporal.ChronoUnit.DAYS.between(s, e)), s)
    }
    val label: String get() {
        val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        return if (start == null || end == null) "Todo el historial"
        else "${start.format(fmt)} – ${end.minusDays(1).format(fmt)}"
    }
    companion object {
        val options = listOf("Hoy", "Ayer", "Esta semana", "Este mes", "Mes anterior", "Este año", "Todo el historial")
        fun resolve(name: String, today: LocalDate = LocalDate.now(ZoneId.of("America/Guayaquil"))): ReportPeriod {
            val tomorrow = today.plusDays(1)
            return when (name) {
                "Hoy" -> ReportPeriod(today, tomorrow)
                "Ayer" -> ReportPeriod(today.minusDays(1), today)
                "Esta semana" -> ReportPeriod(today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), tomorrow)
                "Este mes" -> ReportPeriod(today.withDayOfMonth(1), tomorrow)
                "Mes anterior" -> ReportPeriod(today.withDayOfMonth(1).minusMonths(1), today.withDayOfMonth(1), true)
                "Este año" -> ReportPeriod(today.withDayOfYear(1), tomorrow)
                else -> ReportPeriod(null, null)
            }
        }
    }
}
