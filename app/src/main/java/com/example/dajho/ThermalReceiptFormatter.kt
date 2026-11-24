package com.example.dajho

import java.io.ByteArrayOutputStream
import java.util.Locale

object ThermalReceiptFormatter {

    fun formatTextReceipt(
        businessName: String,
        businessRuc: String? = null,
        businessAddress: String? = null,
        businessPhone: String? = null,
        ticketTitle: String,
        fecha: String? = null,
        clienteNombre: String? = null,
        clienteDoc: String? = null,
        cajeroNombre: String? = null,
        metodoPago: String? = null,
        montoRecibido: Double? = null,
        cambio: Double? = null,
        descuento: Double = 0.0,
        detalles: List<DetalleVentaBalanceDto>,
        paperWidthChars: Int = 28 // 28 chars for 58mm thermal paper
    ): String {
        val sb = StringBuilder()
        val width = paperWidthChars
        val border = "=".repeat(width)
        val divider = "-".repeat(width)

        val negocioUpper = (businessName.ifBlank { "DAJHO POS" }).uppercase(Locale.ROOT)

        sb.appendLine(border)
        sb.appendLine(centerText(negocioUpper, width))
        if (!businessRuc.isNullOrBlank()) {
            sb.appendLine(centerText("RUC: $businessRuc", width))
        }
        if (!businessAddress.isNullOrBlank()) {
            sb.appendLine(centerText(businessAddress.take(width), width))
        }
        if (!businessPhone.isNullOrBlank()) {
            sb.appendLine(centerText("Tel: $businessPhone", width))
        }
        sb.appendLine(border)

        sb.appendLine("RECIBO DE VENTA: $ticketTitle")
        val fechaFormateada = DajhoDateFormatter.format(fecha)
        sb.appendLine("Fecha: $fechaFormateada")
        if (!clienteNombre.isNullOrBlank()) {
            sb.appendLine("Cliente: ${clienteNombre.take(width - 9)}")
        }
        if (!clienteDoc.isNullOrBlank()) {
            sb.appendLine("Doc:     $clienteDoc")
        }
        if (!cajeroNombre.isNullOrBlank()) {
            sb.appendLine("Cajero:  ${cajeroNombre.take(width - 9)}")
        }
        if (!metodoPago.isNullOrBlank()) {
            sb.appendLine("Pago:    $metodoPago")
        }

        sb.appendLine(divider)

        if (width >= 40) {
            sb.appendLine("CANT  DESCRIPCIÓN          P.UNIT    TOTAL")
        } else {
            sb.appendLine("CANT  DESCRIPCIÓN      TOTAL")
        }
        sb.appendLine(divider)

        var subtotalCalculado = 0.0

        if (detalles.isEmpty()) {
            sb.appendLine("Sin productos registrados")
        } else {
            detalles.forEach { item ->
                val prodNombre = item.variante?.producto?.nombre ?: "Producto"
                val cant = item.cantidad ?: 1
                val pu = item.precio_unitario ?: 0.0
                val totalItem = cant * pu
                subtotalCalculado += totalItem

                val talla = item.variante?.talla?.takeIf { it.isNotBlank() }
                val color = item.variante?.color?.takeIf { it.isNotBlank() }

                val specs = listOfNotNull(
                    talla?.let { "Talla: $it" },
                    color?.let { "Color: $it" }
                ).joinToString(" | ")

                val totalStr = "$${String.format(Locale.US, "%.2f", totalItem)}"

                if (width >= 40) {
                    val puStr = "$${String.format(Locale.US, "%.2f", pu)}"
                    val cantStr = "${cant}x".padEnd(5)
                    val descStr = prodNombre.take(18).padEnd(18)
                    val puPad = puStr.padStart(8)
                    val totPad = totalStr.padStart(10)
                    sb.appendLine("$cantStr$descStr$puPad$totPad")
                } else {
                    val cantStr = "${cant}x".padEnd(5)
                    val descStr = prodNombre.take(13).padEnd(13)
                    val totPad = totalStr.padStart(10)
                    sb.appendLine("$cantStr$descStr$totPad")
                }

                if (specs.isNotEmpty()) {
                    val specsTrimmed = if (specs.length > (width - 4)) specs.take(width - 4) else specs
                    sb.appendLine("   ($specsTrimmed)")
                }
            }
        }

        sb.appendLine(divider)

        val totalPagar = (subtotalCalculado - descuento).coerceAtLeast(0.0)

        sb.appendLine(formatTwoColumns("Subtotal:", "$${String.format(Locale.US, "%.2f", subtotalCalculado)}", width))

        if (descuento > 0) {
            sb.appendLine(formatTwoColumns("Descuento:", "-$${String.format(Locale.US, "%.2f", descuento)}", width))
        }

        sb.appendLine(formatTwoColumns("TOTAL A PAGAR:", "$${String.format(Locale.US, "%.2f", totalPagar)}", width))

        if (montoRecibido != null && montoRecibido > 0) {
            sb.appendLine(formatTwoColumns("Monto Recibido:", "$${String.format(Locale.US, "%.2f", montoRecibido)}", width))
        }

        if (cambio != null && cambio >= 0) {
            sb.appendLine(formatTwoColumns("Cambio:", "$${String.format(Locale.US, "%.2f", cambio)}", width))
        }

        sb.appendLine(border)
        sb.appendLine(centerText("¡Gracias por su compra!", width))
        sb.appendLine(centerText("Conserve su comprobante", width))
        sb.appendLine(centerText("Generado desde DAJHO POS", width))
        sb.appendLine(border)

        return sb.toString()
    }

    /** Generates ESC/POS thermal command bytes for Bluetooth thermal printers */
    fun generateEscPosBytes(receiptText: String): ByteArray {
        val stream = ByteArrayOutputStream()

        val INIT = byteArrayOf(0x1B, 0x40) // Initialize printer
        val ALIGN_LEFT = byteArrayOf(0x1B, 0x61, 0x00)
        val FEED_AND_CUT = byteArrayOf(0x1D, 0x56, 0x41, 0x03) // Feed & full cut

        stream.write(INIT)
        stream.write(ALIGN_LEFT)
        stream.write(receiptText.toByteArray(Charsets.UTF_8))
        stream.write("\n\n\n".toByteArray(Charsets.UTF_8))
        stream.write(FEED_AND_CUT)

        return stream.toByteArray()
    }

    private fun centerText(text: String, width: Int): String {
        if (text.length >= width) return text.substring(0, width)
        val padding = (width - text.length) / 2
        return " ".repeat(padding) + text
    }

    private fun formatTwoColumns(left: String, right: String, width: Int): String {
        val maxLeft = width - right.length - 1
        val trimmedLeft = if (left.length > maxLeft) left.substring(0, maxLeft) else left
        val spaces = width - trimmedLeft.length - right.length
        return trimmedLeft + " ".repeat(spaces.coerceAtLeast(1)) + right
    }
}
