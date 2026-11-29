package com.example.dajho

import android.content.Context
import android.graphics.*
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

object ReceiptImageGenerator {

    @kotlinx.serialization.Serializable
    data class ReceiptData(
        val businessName: String,
        val branchName: String,
        val referenceId: String,
        val dateTimeFormatted: String,
        val customerName: String?,
        val sellerName: String?,
        val items: List<ItemCarritoDto>,
        val total: Double,
        val paymentMethod: String,
        val amountPaid: Double?,
        val changeOrBalance: Double?,
        val isCreditSale: Boolean = false,
        val discount: Double = 0.0,
        val freeConcept: String? = null
    )

    fun text(data: ReceiptData): String = buildString {
        fun amount(value: Double) = "$" + String.format(Locale.US, "%.2f", value)
        appendLine(data.businessName)
        appendLine(data.branchName)
        appendLine("Comprobante: ${data.referenceId}")
        appendLine(data.dateTimeFormatted)
        data.customerName?.let { appendLine("Cliente: $it") }
        data.sellerName?.let { appendLine("Vendedor: $it") }
        appendLine("--------------------------------")
        data.items.forEach { item ->
            appendLine("${item.cantidad}x ${item.variante.producto?.nombre ?: "Producto"}")
            appendLine("Talla: ${item.variante.talla ?: "Única"} · Color: ${item.variante.color ?: "Estándar"}")
            appendLine("${amount(item.variante.precio_venta ?: 0.0)} c/u · ${amount(item.subtotal)}")
        }
        data.freeConcept?.let { appendLine(it) }
        appendLine("--------------------------------")
        appendLine("Subtotal: ${amount(data.total + data.discount)}")
        if (data.discount > 0) appendLine("Descuento: ${amount(data.discount)}")
        appendLine("TOTAL: ${amount(data.total)}")
        appendLine("Pagos: ${data.paymentMethod}")
        data.amountPaid?.let { appendLine("Recibido: ${amount(it)}") }
        data.changeOrBalance?.let { appendLine("${if (data.isCreditSale) "Saldo pendiente" else "Cambio"}: ${amount(it)}") }
        appendLine("Comprobante interno de venta")
        appendLine("No sustituye una factura autorizada")
        appendLine("Generado con DAJHO")
    }

    private fun lines(data: ReceiptData) = text(data).lineSequence().flatMap { line ->
        // Bound each line for small paper and long product/customer names.
        line.chunked(44).ifEmpty { listOf("") }.asSequence()
    }.toList()

    internal fun imageLines(data: ReceiptData): List<String> {
        val all = lines(data)
        if (all.size <= 160) return all
        val summary = all.drop(all.indexOfLast { it == "--------------------------------" }).takeLast(100)
        return all.take(159 - summary.size) + "Detalle completo disponible en PDF" + summary
    }

    fun generatePngUri(context: Context, data: ReceiptData): Uri =
        renderPng(context, data.referenceId, imageLines(data))

    fun generatePngUri(context: Context, reference: String, text: String): Uri {
        val all = wrappedLines(text)
        val visible = if (all.size <= 160) all else all.take(100) + "Detalle completo disponible en PDF" + all.takeLast(59)
        return renderPng(context, reference, visible)
    }
    private fun wrappedLines(text: String) = text.lineSequence().flatMap { it.chunked(44).ifEmpty { listOf("") }.asSequence() }.toList()
    private fun renderPng(context: Context, reference: String, visible: List<String>): Uri {
        val bitmap = Bitmap.createBitmap(720, 80 + visible.size * 32, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap).apply { drawColor(Color.WHITE) }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(26, 39, 50); textSize = 24f; typeface = Typeface.MONOSPACE
        }
        val file = File(File(context.cacheDir, "receipts").apply { mkdirs() }, "receipt_${safeReference(reference)}.png")
        try {
            visible.forEachIndexed { index, line -> canvas.drawText(line, 36f, 48f + index * 32f, paint) }
            FileOutputStream(file).use { out -> check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) }
        } finally { bitmap.recycle() }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun generatePdfUri(context: Context, data: ReceiptData): Uri =
        renderPdf(context, data.referenceId, lines(data))

    fun generatePdfUri(context: Context, reference: String, text: String): Uri =
        renderPdf(context, reference, wrappedLines(text))

    private fun renderPdf(context: Context, reference: String, receiptLines: List<String>): Uri {
        val file = File(File(context.cacheDir, "receipts").apply { mkdirs() }, "receipt_${safeReference(reference)}.pdf")
        val document = android.graphics.pdf.PdfDocument()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; textSize = 11f; typeface = Typeface.MONOSPACE
        }
        try {
            receiptLines.chunked(46).forEachIndexed { index, pageLines ->
                val page = document.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(595, 842, index + 1).create())
                pageLines.forEachIndexed { lineIndex, line -> page.canvas.drawText(line, 36f, 48f + lineIndex * 16f, paint) }
                document.finishPage(page)
            }
            FileOutputStream(file).use(document::writeTo)
        } finally { document.close() }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private fun safeReference(reference: String) = reference.replace(Regex("[^A-Za-z0-9_-]"), "_").take(80)

}
