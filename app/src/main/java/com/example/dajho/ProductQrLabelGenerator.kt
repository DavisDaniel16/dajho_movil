package com.example.dajho

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix

object ProductQrLabelGenerator {
    fun bitmap(sku: String, size: Int = 720): Bitmap {
        require(QrPayload.parse(sku) is QrPayloadParseResult.Valid) {
            "El SKU no puede convertirse en un QR válido"
        }
        require(size >= 256) { "El tamaño del QR es demasiado pequeño" }

        val matrix: BitMatrix = MultiFormatWriter().encode(
            sku,
            BarcodeFormat.QR_CODE,
            size,
            size,
            mapOf(
                EncodeHintType.MARGIN to 2,
                EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M
            )
        )
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
            for (x in 0 until size) {
                for (y in 0 until size) {
                    bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
                }
            }
        }
    }
}
