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
    private lateinit var camera: ProductQrCameraController
    private val stateMachine = QrProductStateMachine()
    private var started = false
    private var permissionRequested = false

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
        if (detection == null) {
            if (frame == null) {
                stateMachine.onTrackingLost()
                status.setText(R.string.spatial_qr_searching)
            }
            return
        }
        if (frame == null) return

        val current = stateMachine.state
        if (current is QrProductState.LookingUpProduct &&
            current.payload.sku == detection.rawValue
        ) return
        val request = stateMachine.onDetection(detection.rawValue)
        if (request == null) {
            status.setText(R.string.spatial_qr_invalid)
        } else {
            status.setText(R.string.spatial_qr_detected)
        }
    }

    private fun stopCamera() {
        if (!::camera.isInitialized) return
        camera.unbind()
        placeholder.visibility = View.VISIBLE
        reticle.visibility = View.GONE
        overlay.reset()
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
        if (::camera.isInitialized) camera.close()
        super.onDestroyView()
    }
}
