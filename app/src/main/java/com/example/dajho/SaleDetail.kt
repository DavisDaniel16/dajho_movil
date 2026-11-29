package com.example.dajho

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.util.Locale

@Serializable internal data class SalePayment(val method: String?, val amount: Double?, val reference: String? = null)
@Serializable internal data class SaleDetail(
    val title: String,
    val id: Long? = null,
    val date: String? = null,
    val state: String? = null,
    val customer: String? = null,
    val seller: String? = null,
    val details: List<DetalleVentaBalanceDto> = emptyList(),
    val subtotal: Double? = null,
    val discount: Double? = null,
    val total: Double? = null,
    val payments: List<SalePayment> = emptyList(),
    val concept: String? = null
) {
    val productSubtotal: Double? get() = details.takeIf { it.isNotEmpty() && it.all { line -> line.lineSubtotal() != null } }
        ?.sumOf { requireNotNull(it.lineSubtotal()) }

    fun receipt(business: String): String = buildString {
        appendLine(business)
        appendLine(title)
        date?.let { appendLine("Fecha: " + saleDate(it)) }
        state?.let { appendLine("Estado: $it") }
        customer?.let { appendLine("Cliente: $it") }
        seller?.let { appendLine("Vendedor: $it") }
        appendLine("--------------------------------")
        concept?.let(::appendLine)
        details.forEach { line ->
            appendLine(listOfNotNull(line.cantidad?.let { "${it}x" }, line.variante?.producto?.nombre ?: "Producto sin nombre registrado").joinToString(" "))
            line.specifications().takeIf { it.isNotBlank() }?.let(::appendLine)
            appendLine("Precio unitario: " + saleMoney(line.precio_unitario) + " · Subtotal: " + saleMoney(line.lineSubtotal()))
        }
        if (details.isEmpty() && concept == null) appendLine("Sin líneas de productos disponibles")
        appendLine("--------------------------------")
        (subtotal ?: productSubtotal)?.let { appendLine("Subtotal: " + saleMoney(it)) }
        discount?.let { appendLine("Descuento: " + saleMoney(it)) }
        appendLine("TOTAL VENTA: " + saleMoney(total))
        payments.forEach { appendLine(it.label()) }
        appendLine("Comprobante interno de venta")
        appendLine("No sustituye una factura autorizada")
        appendLine("Generado con DAJHO")
    }
    companion object {
        fun fromMovement(value: MovimientoDto) = SaleDetail(
            title=value.venta_id?.takeIf { it > 0 }?.let { "Venta #$it" } ?: value.titulo,
            id=value.venta_id?.takeIf { it > 0 }, date=value.fecha.takeIf(String::isNotBlank),
            customer=value.cliente_id?.let { "#$it" }, seller=value.usuario_id,
            details=value.detallesVenta
            // monto is one cash movement, not the total of a mixed/credit sale.
        )
        fun fromJson(row: JsonObject, fallback: SaleDetail): SaleDetail {
            fun string(key: String) = (row[key] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
            fun number(key: String) = (row[key] as? JsonPrimitive)?.doubleOrNull?.takeIf(Double::isFinite)
            val id=(row["id"] as? JsonPrimitive)?.longOrNull ?: fallback.id
            return SaleDetail(
                title=id?.let { "Venta #$it" } ?: fallback.title, id=id,
                date=string("fecha_dispositivo") ?: string("registrada") ?: fallback.date,
                state=string("estado"),
                customer=(row["cliente"] as? JsonObject)?.get("nombre")?.jsonPrimitive?.contentOrNull
                    ?: string("cliente_nombre") ?: string("cliente_id")?.let { "#$it" } ?: fallback.customer,
                seller=((row["vendedor"] ?: row["perfil"]) as? JsonObject)?.get("nombre")?.jsonPrimitive?.contentOrNull
                    ?: string("vendedor_nombre") ?: string("usuario_id") ?: fallback.seller,
                details=(row["detalle_venta"] as? JsonArray)?.let { ScreenArgs.json.decodeFromJsonElement<List<DetalleVentaBalanceDto>>(it) } ?: fallback.details,
                subtotal=number("subtotal"), discount=number("descuento_monto"), total=number("total"),
                payments=(row["venta_pago"] as? JsonArray).orEmpty().mapNotNull { element ->
                    val p=element as? JsonObject ?: return@mapNotNull null
                    SalePayment((p["metodo"] as? JsonPrimitive)?.contentOrNull,
                        (p["monto"] as? JsonPrimitive)?.doubleOrNull?.takeIf(Double::isFinite),
                        (p["referencia"] as? JsonPrimitive)?.contentOrNull)
                },
                concept=(row["solicitud"] as? JsonObject)?.get("concepto")?.jsonPrimitive?.contentOrNull
            )
        }
    }
}
internal fun DetalleVentaBalanceDto.lineSubtotal(): Double? =
    subtotal ?: cantidad?.let { quantity -> precio_unitario?.let { (Money.decimal(it) * quantity.toBigDecimal()).toDouble() } }
internal fun DetalleVentaBalanceDto.specifications() = listOfNotNull(
    variante?.talla?.takeIf(String::isNotBlank)?.let { "Talla: $it" },
    variante?.color?.takeIf(String::isNotBlank)?.let { "Color: $it" },
    variante?.sku?.takeIf(String::isNotBlank)?.let { "SKU: $it" }
).joinToString(" · ")
internal fun saleMoney(value: Double?) = value?.let { "$" + String.format(Locale.US, "%.2f", it) } ?: "No disponible"
internal fun SalePayment.label(): String = listOfNotNull(
    method?.let { CheckoutPaymentUi.paymentLabel(it) } ?: "Método no disponible",
    amount?.let(::saleMoney), reference?.takeIf(String::isNotBlank)?.let { "Ref. $it" }
).joinToString(" · ")
internal fun saleDate(raw: String): String = runCatching {
    java.time.Instant.parse(raw).atZone(java.time.ZoneId.of("America/Guayaquil"))
        .format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy · HH:mm", Locale.forLanguageTag("es-EC")))
}.getOrElse { raw.replace('T', ' ') }
