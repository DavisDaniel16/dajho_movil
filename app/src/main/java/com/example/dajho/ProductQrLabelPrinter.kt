package com.example.dajho

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.PageRange
import java.io.FileOutputStream

object ProductQrLabelPrinter {
    fun print(activity: Activity, productName: String, sku: String) {
        val manager = activity.getSystemService(Activity.PRINT_SERVICE) as PrintManager
        manager.print(
            "QR de producto $sku",
            object : PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes?,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback,
                    extras: Bundle?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onLayoutCancelled()
                    } else {
                        callback.onLayoutFinished(
                            PrintDocumentInfo.Builder("qr-$sku.pdf")
                                .setPageCount(1)
                                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                                .build(),
                            true
                        )
                    }
                }

                override fun onWrite(
                    pages: Array<out PageRange>,
                    destination: ParcelFileDescriptor,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback
                ) {
                    val document = PdfDocument()
                    val qr = ProductQrLabelGenerator.bitmap(sku, 720)
                    try {
                        if (cancellationSignal?.isCanceled == true) {
                            callback.onWriteCancelled()
                            return
                        }
                        val page = document.startPage(
                            PdfDocument.PageInfo.Builder(595, 842, 1).create()
                        )
                        val canvas: Canvas = page.canvas
                        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.BLACK
                            textSize = 22f
                            typeface = android.graphics.Typeface.DEFAULT_BOLD
                        }
                        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.BLACK
                            textSize = 16f
                        }
                        canvas.drawText(productName.take(42), 48f, 60f, titlePaint)
                        canvas.drawBitmap(qr, null, RectF(130f, 100f, 465f, 435f), null)
                        canvas.drawText("SKU: $sku", 48f, 490f, textPaint)
                        canvas.drawText("Imprimir al 100 %. Código QR de variante DAJHO.", 48f, 525f, textPaint)
                        document.finishPage(page)
                        FileOutputStream(destination.fileDescriptor).use(document::writeTo)
                        callback.onWriteFinished(arrayOf(PageRange(0, 0)))
                    } catch (_: Exception) {
                        callback.onWriteFailed("No se pudo imprimir el QR")
                    } finally {
                        qr.recycle()
                        document.close()
                    }
                }
            },
            PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .build()
        )
    }
}
