package com.example.dajho

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfReportExporter {

    fun generateBusinessReport(context: Context, document: BusinessReportDocument): File {
        val file = File(context.cacheDir, "Reporte_${System.currentTimeMillis()}.pdf")
        val pdf = PdfDocument()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f; color = Color.BLACK }
        var pageNumber = 0
        var page: PdfDocument.Page? = null
        var y = 0f
        fun finishPage() {
            page?.let {
                paint.textSize = 9f
                it.canvas.drawText("DAJHO · Página $pageNumber", 36f, 815f, paint)
                pdf.finishPage(it)
            }
        }
        fun nextPage() {
            finishPage()
            pageNumber++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
            paint.textSize = 14f
            page!!.canvas.drawText("Reporte de negocio", 36f, 36f, paint)
            paint.textSize = 10f
            y = 60f
        }
        try {
            nextPage()
            document.rows().forEach { row ->
                var remaining = row.joinToString("  |  ").ifBlank { " " }
                while (remaining.isNotEmpty()) {
                    if (y > 780f) nextPage()
                    val count = paint.breakText(remaining, true, 523f, null).coerceAtLeast(1)
                    page!!.canvas.drawText(remaining.take(count), 36f, y, paint)
                    y += 15f
                    remaining = remaining.drop(count)
                }
            }
            finishPage()
            FileOutputStream(file).use { pdf.writeTo(it) }
        } finally { pdf.close() }
        return file
    }


    fun generateFullReportPdf(
        context: Context,
        businessName: String,
        periodText: String,
        totalVentas: Double,
        totalEgresos: Double,
        gananciaNeta: Double,
        margenPct: Double,
        ticketPromedio: Double,
        cantidadVentas: Int,
        topProductos: List<Pair<String, Pair<Int, Double>>>
    ): File {
        val fileName = "Reporte_PDF_${businessName.replace(Regex("[^a-zA-Z0-9_]"), "_")}.pdf"
        val file = File(context.cacheDir, fileName)

        val pdfDoc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdfDoc.startPage(pageInfo)
        val canvas = page.canvas

        val paint = Paint().apply { isAntiAlias = true }
        val timeNow = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())

        var y = 40f

        // 1. Header Banner
        paint.color = Color.parseColor("#0050BD")
        canvas.drawRect(36f, y, 559f, y + 60f, paint)

        paint.color = Color.WHITE
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 18f
        canvas.drawText(businessName.ifBlank { "DAJHO POS" }.uppercase(Locale.getDefault()), 50f, y + 28f, paint)

        paint.textSize = 12f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText("REPORTE FINANCIERO Y DE VENTAS - $periodText", 50f, y + 48f, paint)

        y += 75f

        // Metadata
        paint.color = Color.parseColor("#67737E")
        paint.textSize = 10f
        canvas.drawText("Generado el: $timeNow | Moneda: USD ($)", 36f, y, paint)
        y += 20f

        // 2. Summary KPI Box
        paint.color = Color.parseColor("#F5F7FA")
        canvas.drawRoundRect(36f, y, 559f, y + 90f, 12f, 12f, paint)

        // KPI Titles
        paint.color = Color.parseColor("#475569")
        paint.textSize = 10f
        canvas.drawText("Ventas (Ingresos)", 50f, y + 25f, paint)
        canvas.drawText("Egresos (Gastos)", 180f, y + 25f, paint)
        canvas.drawText("Ganancia Neta", 310f, y + 25f, paint)
        canvas.drawText("Margen %", 440f, y + 25f, paint)

        // KPI Values
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 14f

        paint.color = Color.parseColor("#15803D") // Green
        canvas.drawText("$${String.format(Locale.US, "%.2f", totalVentas)}", 50f, y + 50f, paint)

        paint.color = Color.parseColor("#DC2626") // Red
        canvas.drawText("$${String.format(Locale.US, "%.2f", totalEgresos)}", 180f, y + 50f, paint)

        paint.color = if (gananciaNeta >= 0) Color.parseColor("#15803D") else Color.parseColor("#DC2626")
        canvas.drawText("$${String.format(Locale.US, "%.2f", gananciaNeta)}", 310f, y + 50f, paint)

        paint.color = Color.parseColor("#1A2732")
        canvas.drawText(String.format(Locale.US, "%.1f%%", margenPct), 440f, y + 50f, paint)

        // Sub stats
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        paint.textSize = 9f
        paint.color = Color.parseColor("#67737E")
        canvas.drawText("Total ventas realizadas: $cantidadVentas  |  Ticket promedio: $${String.format(Locale.US, "%.2f", ticketPromedio)}", 50f, y + 75f, paint)

        y += 110f

        // 3. Section Title: Top Productos
        paint.color = Color.parseColor("#1A2732")
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 14f
        canvas.drawText("Productos Más Vendidos", 36f, y, paint)
        y += 15f

        // Table Header
        paint.color = Color.parseColor("#1A2732")
        canvas.drawRect(36f, y, 559f, y + 24f, paint)

        paint.color = Color.WHITE
        paint.textSize = 10f
        canvas.drawText("#", 46f, y + 16f, paint)
        canvas.drawText("Producto / Variante", 80f, y + 16f, paint)
        canvas.drawText("Unidades", 380f, y + 16f, paint)
        canvas.drawText("Ingresos ($)", 470f, y + 16f, paint)

        y += 24f

        // Table Rows
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)

        if (topProductos.isEmpty()) {
            paint.color = Color.parseColor("#67737E")
            canvas.drawText("No se registraron ventas en este período", 50f, y + 20f, paint)
            y += 30f
        } else {
            topProductos.take(15).forEachIndexed { index, pair ->
                val bg = if (index % 2 == 0) Color.WHITE else Color.parseColor("#F5F7FA")
                paint.color = bg
                canvas.drawRect(36f, y, 559f, y + 22f, paint)

                paint.color = Color.parseColor("#1A2732")
                canvas.drawText("${index + 1}", 46f, y + 15f, paint)
                canvas.drawText(pair.first.take(45), 80f, y + 15f, paint)
                canvas.drawText("${pair.second.first}", 380f, y + 15f, paint)
                canvas.drawText("$${String.format(Locale.US, "%.2f", pair.second.second)}", 470f, y + 15f, paint)

                y += 22f
            }
        }

        // Footer
        paint.color = Color.parseColor("#CBD5E1")
        canvas.drawLine(36f, 800f, 559f, 800f, paint)

        paint.color = Color.parseColor("#94A3B8")
        paint.textSize = 9f
        canvas.drawText("DAJHO POS - Sistema de Gestión Comercial", 36f, 815f, paint)
        canvas.drawText("Página 1 de 1", 490f, 815f, paint)

        pdfDoc.finishPage(page)

        FileOutputStream(file).use { out ->
            pdfDoc.writeTo(out)
        }
        pdfDoc.close()

        return file
    }

    fun sharePdfReport(context: Context, file: File, subject: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Compartir reporte (.pdf)"))
    }
}
