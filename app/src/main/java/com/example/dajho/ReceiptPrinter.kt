package com.example.dajho

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.*
import java.io.FileOutputStream

/** Uses Android's print services, including installed thermal/Bluetooth printer services. */
object ReceiptPrinter {
    fun print(activity: Activity, title: String, contentText: String, isThermal58mm: Boolean = false) {
        val manager = activity.getSystemService(Activity.PRINT_SERVICE) as PrintManager
        manager.print(title, object : PrintDocumentAdapter() {
            override fun onLayout(
                old: PrintAttributes?,
                new: PrintAttributes?,
                cancellation: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: android.os.Bundle?
            ) {
                if (cancellation?.isCanceled == true) {
                    callback.onLayoutCancelled()
                } else {
                    callback.onLayoutFinished(
                        PrintDocumentInfo.Builder("$title.pdf")
                            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                            .build(),
                        true
                    )
                }
            }

            override fun onWrite(
                ranges: Array<out PageRange>,
                destination: ParcelFileDescriptor,
                cancellation: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                val document = PdfDocument()
                try {
                    val lines = contentText.split("\n")
                    val paint = Paint().apply {
                        typeface = Typeface.MONOSPACE
                        textSize = if (isThermal58mm) 9.5f else 12f
                        color = Color.BLACK
                        isAntiAlias = true
                    }

                    val pageWidth = if (isThermal58mm) 280 else 595
                    val linesPerPage = if (isThermal58mm) 120 else 44
                    val pages = lines.chunked(linesPerPage)

                    pages.forEachIndexed { index, pageLines ->
                        if (cancellation?.isCanceled == true) {
                            callback.onWriteCancelled()
                            return
                        }
                        val pageHeight = if (isThermal58mm) (pageLines.size * 15 + 40).coerceAtLeast(300) else 842
                        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, index + 1).create()
                        val page = document.startPage(pageInfo)
                        val canvas: Canvas = page.canvas

                        val startX = if (isThermal58mm) 16f else 36f
                        val startY = if (isThermal58mm) 24f else 48f
                        val lineHeight = if (isThermal58mm) 15f else 17f

                        pageLines.forEachIndexed { lineIdx, text ->
                            canvas.drawText(text, startX, startY + lineIdx * lineHeight, paint)
                        }
                        document.finishPage(page)
                    }
                    FileOutputStream(destination.fileDescriptor).use(document::writeTo)
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed("No se pudo generar el comprobante")
                } finally {
                    document.close()
                }
            }
        }, PrintAttributes.Builder().build())
    }
}
