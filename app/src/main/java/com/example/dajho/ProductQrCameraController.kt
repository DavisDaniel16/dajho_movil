package com.example.dajho

import android.content.Context
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.common.Barcode
import java.util.concurrent.Executor

class ProductQrCameraController(
    context: Context,
    private val onDetection: (QrDetection?) -> Unit,
    private val onAnalysisError: (Throwable) -> Unit
) {
    private val mainExecutor: Executor = ContextCompat.getMainExecutor(context)
    private val barcodeScanner: BarcodeScanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
    )
    private val cameraController = LifecycleCameraController(context)
    private var bound = false

    fun bind(owner: LifecycleOwner, previewView: PreviewView) {
        if (bound) return

        cameraController.setImageAnalysisAnalyzer(
            mainExecutor,
            MlKitAnalyzer(
                listOf(barcodeScanner),
                CameraController.COORDINATE_SYSTEM_VIEW_REFERENCED,
                mainExecutor
            ) { result: MlKitAnalyzer.Result? ->
                result?.getThrowable(barcodeScanner)?.let(onAnalysisError)
                val barcode = result?.getValue(barcodeScanner)
                    ?.firstOrNull { !it.rawValue.isNullOrEmpty() }
                if (barcode == null) {
                    onDetection(null)
                } else {
                    val bounds = barcode.boundingBox
                    val rawValue = barcode.rawValue
                    if (bounds == null || rawValue.isNullOrEmpty()) {
                        onDetection(null)
                    } else {
                        onDetection(
                            QrDetection(
                                rawValue = rawValue,
                                bounds = QrRect(
                                    bounds.left.toFloat(),
                                    bounds.top.toFloat(),
                                    bounds.right.toFloat(),
                                    bounds.bottom.toFloat()
                                ),
                                corners = barcode.cornerPoints.orEmpty().map {
                                    QrPoint(it.x.toFloat(), it.y.toFloat())
                                }
                            )
                        )
                    }
                }
            }
        )
        previewView.controller = cameraController
        cameraController.bindToLifecycle(owner)
        bound = true
    }

    fun unbind() {
        if (!bound) return
        cameraController.unbind()
        bound = false
    }

    fun close() {
        unbind()
        barcodeScanner.close()
    }
}
