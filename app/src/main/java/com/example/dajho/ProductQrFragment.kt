package com.example.dajho

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class ProductQrFragment : Fragment() {
    private lateinit var status: TextView
    private lateinit var start: MaterialButton
    private lateinit var preview: androidx.camera.view.PreviewView
    private lateinit var placeholder: View
    private lateinit var reticle: View
    private lateinit var overlay: ProductQrOverlayView
    private lateinit var productPanel: TextView
    private lateinit var camera: ProductQrCameraController
    private val stateMachine = QrProductStateMachine()
    private var lookupJob: kotlinx.coroutines.Job? = null
    private var started = false
    private var permissionRequested = false
    private var latestFrame: QrOverlayFrame? = null

    private val cameraPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { allowed ->
        if (allowed) {
            started = true
            startCamera()
        } else {
            started = false
            status.setText(R.string.spatial_qr_camera_denied)
            start.setText(if (!shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
                R.string.spatial_ar_start
            } else {
                R.string.spatial_qr_start
            })
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        state: Bundle?
    ): View {
        val root = inflater.inflate(R.layout.fragment_product_qr, container, false)
        root.findViewById<TextView>(R.id.spatialHeaderTitle).setText(R.string.spatial_qr_title)
        root.findViewById<TextView>(R.id.spatialHeaderSubtitle).setText(R.string.spatial_qr_subtitle)
        root.findViewById<android.widget.ImageView>(R.id.spatialHeaderIcon)
            .setImageResource(R.drawable.ic_camera)
        status = root.findViewById(R.id.tvProductQrStatus)
        start = root.findViewById(R.id.btnProductQrStart)
        preview = root.findViewById(R.id.productQrPreview)
        placeholder = root.findViewById(R.id.qrPreviewPlaceholder)
        reticle = root.findViewById(R.id.qrReticle)
        overlay = root.findViewById(R.id.productQrOverlay)
        productPanel = root.findViewById(R.id.productQrPanel)
        permissionRequested = state?.getBoolean("camera_permission_requested") ?: false
        started = state?.getBoolean("camera_started") ?: false

        camera = ProductQrCameraController(
            requireContext(),
            onDetection = ::onDetection,
            onAnalysisError = {
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    status.setText(R.string.spatial_qr_camera_error)
                }
            }
        )
        return root
    }

    override fun onViewCreated(view: View, state: Bundle?) {
        start.setOnClickListener { requestOrStartCamera() }
        view.findViewById<MaterialButton>(R.id.btnProductQrBack).setOnClickListener {
            (activity as? HomeActivity)?.replaceFragment(InventarioFragment())
        }
        if (started) {
            viewLifecycleOwner.lifecycleScope.launch {
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    startCamera()
                }
            }
        }
    }

    private fun requestOrStartCamera() {
        if (ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.CAMERA
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            if (permissionRequested &&
                !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
            ) {
                startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + requireContext().packageName)
                    )
                )
            } else {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.spatial_qr_title)
                    .setMessage(R.string.spatial_qr_preview_hint)
                    .setNegativeButton(R.string.spatial_cancel, null)
                    .setPositiveButton(R.string.spatial_qr_start) { _, _ ->
                        permissionRequested = true
                        cameraPermission.launch(Manifest.permission.CAMERA)
                    }
                    .show()
            }
            return
        }
        started = true
        startCamera()
    }

    private fun startCamera() {
        if (!isResumed || !::camera.isInitialized) return
        try {
            camera.bind(viewLifecycleOwner, preview)
            placeholder.visibility = View.GONE
            reticle.visibility = View.VISIBLE
            overlay.visibility = View.VISIBLE
            start.isEnabled = false
            status.setText(R.string.spatial_qr_searching)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            started = false
            status.setText(R.string.spatial_qr_camera_error)
        }
    }

    private fun onDetection(detection: QrDetection?) {
        val frame = overlay.update(detection)
        latestFrame = frame
        if (detection == null) {
            if (frame == null) {
                stateMachine.onTrackingLost()
                productPanel.visibility = View.GONE
                status.setText(R.string.spatial_qr_searching)
            }
            return
        }
        if (frame == null) return
        if (productPanel.visibility == View.VISIBLE) positionProductPanel(frame)

        val current = stateMachine.state
        val currentSku = when (current) {
            is QrProductState.LookingUpProduct -> current.payload.sku
            is QrProductState.ProductVisible -> current.payload.sku
            is QrProductState.UnknownProduct -> current.payload.sku
            else -> null
        }
        if (currentSku == detection.rawValue) return
        val request = stateMachine.onDetection(detection.rawValue)
        if (request == null) {
            lookupJob?.cancel()
            productPanel.visibility = View.GONE
            status.setText(R.string.spatial_qr_invalid)
        } else {
            lookupJob?.cancel()
            productPanel.visibility = View.GONE
            status.setText(R.string.spatial_qr_detected)
            lookupJob = viewLifecycleOwner.lifecycleScope.launch {
                resolveProduct(request)
            }
        }
    }

    private fun showProductPanel() {
        productPanel.visibility = View.VISIBLE
        productPanel.post {
            latestFrame?.let(::positionProductPanel)
        }
    }

    private fun positionProductPanel(frame: QrOverlayFrame) {
        if (productPanel.width <= 0 || productPanel.height <= 0) return
        val position = QrOverlayGeometry.productPanelPosition(
            frame = frame,
            viewportWidth = overlay.width.toFloat(),
            viewportHeight = overlay.height.toFloat(),
            panelWidth = productPanel.width.toFloat(),
            panelHeight = productPanel.height.toFloat(),
            gap = 12f * resources.displayMetrics.density
        ) ?: return
        productPanel.translationX = position.x
        productPanel.translationY = position.y
    }

    private suspend fun resolveProduct(request: QrLookupRequest) {
        try {
            val negocio = BusinessSession.selectedId ?: BusinessSession.requireId(requireContext())
            val result = CatalogRepository.findExact(negocio, request.payload.sku, requireContext())
            if (result.variante == null) {
                stateMachine.onProductNotFound(request.requestId)
                if (stateMachine.state is QrProductState.UnknownProduct) {
                    status.setText(R.string.spatial_qr_unknown)
                    productPanel.text = getString(
                        R.string.spatial_qr_data_unknown,
                        request.payload.sku
                    )
                    showProductPanel()
                }
                return
            }

            stateMachine.onProductFound(
                request.requestId,
                result.source,
                result.observedAtEpochMillis
            )
            if (stateMachine.state is QrProductState.ProductVisible) {
                val product = result.variante.producto
                val name = product?.nombre?.takeIf { it.isNotBlank() } ?: "Producto"
                val brand = product?.marca?.takeIf { it.isNotBlank() }
                val description = product?.descripcion?.takeIf { it.isNotBlank() }
                    ?: getString(R.string.spatial_qr_description_missing)
                val sourceText = if (result.source == ProductDataSource.NETWORK) {
                    ""
                } else {
                    "\n${getString(R.string.spatial_qr_data_local)}"
                }
                productPanel.text = buildString {
                    append(name)
                    if (brand != null) append("\n").append(brand)
                    append("\nSKU: ").append(request.payload.sku)
                    append("\n").append(description)
                    append("\n").append(
                        getString(
                            R.string.spatial_qr_variant_size,
                            result.variante.talla?.takeIf { it.isNotBlank() }
                                ?: getString(R.string.spatial_qr_size_unspecified)
                        )
                    )
                    append("\n").append(
                        getString(
                            R.string.spatial_qr_variant_color,
                            result.variante.color?.takeIf { it.isNotBlank() }
                                ?: getString(R.string.spatial_qr_color_unspecified)
                        )
                    )
                    append("\nStock: ").append(result.variante.stock_actual ?: 0)
                    append("\nPrecio: $").append(result.variante.precio_venta ?: 0.0)
                    append(sourceText)
                }
                showProductPanel()
                status.setText(R.string.spatial_qr_product_found)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (isAdded) status.setText(R.string.spatial_qr_camera_error)
        }
    }

    private fun stopCamera() {
        if (!::camera.isInitialized) return
        camera.unbind()
        placeholder.visibility = View.VISIBLE
        reticle.visibility = View.GONE
        overlay.reset()
        latestFrame = null
        lookupJob?.cancel()
        productPanel.visibility = View.GONE
        start.isEnabled = true
        stateMachine.resumeSearching()
    }

    override fun onPause() {
        stopCamera()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (started) startCamera()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("camera_started", started)
        outState.putBoolean("camera_permission_requested", permissionRequested)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        lookupJob?.cancel()
        if (::camera.isInitialized) camera.close()
        super.onDestroyView()
    }
}
