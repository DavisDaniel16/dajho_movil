package com.example.dajho

import android.app.Activity
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.*
import java.io.FileOutputStream
import java.util.Random

/** Stable, non-repeating image target. The printed target width is exactly 15 cm at 100%. */
object ShelfMarker {
    const val WIDTH_METERS = 0.15f
    fun bitmap(id: String): Bitmap {
        val image = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        canvas.drawColor(Color.WHITE)
        val random = Random(id.hashCode().toLong())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(220) {
            paint.color = Color.rgb(random.nextInt(180), random.nextInt(180), random.nextInt(180))
            val x = 20f + random.nextFloat() * 520f
            val y = 20f + random.nextFloat() * 520f
            val size = 12f + random.nextFloat() * 60f
            if (it % 3 == 0) canvas.drawCircle(x, y, size / 2, paint)
            else {
                val path = Path().apply {
                    moveTo(x, y)
                    lineTo((x + size).coerceAtMost(580f), (y + random.nextFloat() * size).coerceAtMost(580f))
                    lineTo((x + random.nextFloat() * size).coerceAtMost(580f), (y + size).coerceAtMost(580f))
                    close()
                }
                canvas.drawPath(path, paint)
            }
        }
        return image
    }

    fun print(activity: Activity, shelf: Shelf) {
        val manager = activity.getSystemService(Activity.PRINT_SERVICE) as PrintManager
        manager.print("Marcador de estantería", object : PrintDocumentAdapter() {
            override fun onLayout(old: PrintAttributes?, new: PrintAttributes?, cancel: CancellationSignal?, callback: LayoutResultCallback, extras: Bundle?) {
                if (cancel?.isCanceled == true) callback.onLayoutCancelled()
                else callback.onLayoutFinished(PrintDocumentInfo.Builder("estanteria.pdf").setPageCount(1)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), true)
            }
            override fun onWrite(ranges: Array<out PageRange>, destination: ParcelFileDescriptor, cancel: CancellationSignal?, callback: WriteResultCallback) {
                val pdf = PdfDocument()
                val image = bitmap(shelf.id)
                try {
                    if (cancel?.isCanceled == true) { callback.onWriteCancelled(); return }
                    val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 18f; color = Color.BLACK }
                    page.canvas.drawText(shelf.name.take(38), 36f, 55f, paint)
                    val side = WIDTH_METERS * 100f * 72f / 2.54f
                    page.canvas.drawBitmap(image, null, RectF(80f, 110f, 80f + side, 110f + side), null)
                    paint.textSize = 12f
                    page.canvas.drawText("Imprimir al 100 %. Imagen de 15 × 15 cm.", 36f, 590f, paint)
                    page.canvas.drawText("Coloca el marcador plano y bien iluminado en la estantería.", 36f, 615f, paint)
                    page.canvas.drawText("Marcador de inventario DAJHO. No es un comprobante de venta.", 36f, 640f, paint)
                    pdf.finishPage(page)
                    FileOutputStream(destination.fileDescriptor).use(pdf::writeTo)
                    callback.onWriteFinished(arrayOf(PageRange(0, 0)))
                } catch (_: Exception) { callback.onWriteFailed("No se pudo generar el marcador") }
                finally { pdf.close(); image.recycle() }
            }
        }, PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
    }
}
