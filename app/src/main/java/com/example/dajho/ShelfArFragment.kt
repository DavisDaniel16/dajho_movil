package com.example.dajho

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.provider.Settings
import android.view.*
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.ar.core.*
import kotlinx.coroutines.*

class ShelfArFragment : Fragment() {
    companion object {
        fun newInstance(business: Long, shelfId: String) = ShelfArFragment().apply {
            arguments = Bundle().apply { putLong("business", business); putString("shelf", shelfId) }
        }
    }
    @Volatile private var session: Session? = null
    private var setup: Job? = null
    private var shelf: Shelf? = null
    private var userStarted = false
    private var installRequested = false
    private var running = false
    private var glView: GLSurfaceView? = null
    private lateinit var renderer: ShelfArRenderer
    private lateinit var status: TextView
    private lateinit var panel: TextView
    private lateinit var start: MaterialButton
    private var permissionRequested = false
    private var panelContents = ""
    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) { userStarted = true; resumeCamera() }
        else {
            userStarted = false
            status.text = "La cámara está desactivada. Puedes consultar el inventario desde Estanterías."
            start.text = if (!shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) "Permitir cámara en Ajustes" else "Activar cámara"
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val root = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        status = TextView(requireContext()).apply {
            text = "Preparando estantería…"; setPadding(16, 12, 16, 12)
        }
        root.addView(status)
        start = MaterialButton(requireContext()).apply { text = "Activar cámara"; isEnabled = false }
        val controls = LinearLayout(requireContext())
        controls.addView(MaterialButton(requireContext()).apply {
            text = "Volver a estanterías"
            setOnClickListener { (activity as? HomeActivity)?.replaceFragment(ShelvesFragment()) }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        controls.addView(start, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(controls)
        val scene = FrameLayout(requireContext())
        val surface = GLSurfaceView(requireContext())
        glView = surface
        surface.setEGLContextClientVersion(2)
        surface.preserveEGLContextOnPause = true
        renderer = ShelfArRenderer(
            { session }, { surface.display?.rotation ?: Surface.ROTATION_0 },
            { point -> surface.post {
                if (glView !== surface || !running || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@post
                panel.visibility = if (point == null) View.INVISIBLE else View.VISIBLE
                if (point != null) {
                    panel.translationX = point.x - panel.width / 2f
                    panel.translationY = point.y - panel.height - 12f
                    status.text = "Estantería reconocida. Información vinculada al marcador."
                } else status.text = "Apunta al marcador completo, plano y con buena luz."
            } },
            { message -> surface.post {
                if (glView === surface) { pauseCamera(); userStarted = false; status.text = message; start.isEnabled = true }
            } }
        )
        surface.setRenderer(renderer)
        scene.addView(surface, FrameLayout.LayoutParams(-1, -1))
        panel = TextView(requireContext()).apply {
            textSize = 15f; setTextColor(Color.WHITE); setBackgroundColor(Color.argb(235, 15, 35, 55))
            setPadding(18, 12, 18, 12); visibility = View.INVISIBLE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        scene.addView(panel, FrameLayout.LayoutParams((270 * resources.displayMetrics.density).toInt(), -2))
        root.addView(scene, LinearLayout.LayoutParams(-1, 0, 1f))
        userStarted = state?.getBoolean("started") ?: false
        permissionRequested = state?.getBoolean("asked") ?: false
        return root
    }

    override fun onViewCreated(view: View, state: Bundle?) {
        start.setOnClickListener {
            if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                if (permissionRequested && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + requireContext().packageName)))
                } else MaterialAlertDialogBuilder(requireContext()).setTitle("Ver estantería en realidad aumentada")
                    .setMessage("La cámara reconoce el marcador impreso para ubicar la información. Esta función utiliza Servicios de Google Play para RA. Puedes seguir consultando el inventario sin cámara.")
                    .setNegativeButton("Cancelar", null).setPositiveButton("Continuar") { _, _ ->
                        permissionRequested = true
                        cameraPermission.launch(Manifest.permission.CAMERA)
                    }.show()
            } else {
                userStarted = true
                resumeCamera()
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val business = requireArguments().getLong("business")
                require(BusinessSession.current(requireContext())?.negocio_id == business) { "Selecciona el negocio de esta estantería" }
                shelf = ShelfStore(requireContext(), business).all().firstOrNull { it.id == requireArguments().getString("shelf") }
                    ?: error("La estantería ya no está disponible")
                val assigned = CatalogRepository.load(business, context = requireContext()).filter { it.id in shelf!!.variantIds }
                panelContents = shelf!!.name + "\n" + assigned.take(6).joinToString("\n") {
                    "${it.producto?.nombre.orEmpty().take(28)} · ${it.talla.orEmpty()} ${it.color.orEmpty()}\nStock: ${it.stock_actual ?: 0}"
                } + (if (assigned.size > 6) "\nY ${assigned.size - 6} variantes más en Estanterías" else "") +
                    "\nÚltima consulta; puede haber cambios pendientes."
                panel.text = panelContents
                status.text = "Imprime el marcador a 15 × 15 cm y colócalo en " + shelf!!.name + ". Activa la cámara y apunta hacia él."
                start.isEnabled = true
                if (userStarted) resumeCamera()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                status.text = e.userMessage("preparar realidad aumentada")
            }
        }
    }

    private fun resumeCamera() {
        if (!isResumed || running || shelf == null || setup?.isActive == true) return
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
        setup = viewLifecycleOwner.lifecycleScope.launch {
            var creating: Session? = null
            try {
                start.isEnabled = false
                val availability = ArCoreApk.getInstance().checkAvailability(requireContext())
                if (availability.isTransient) {
                    status.text = "Comprobando compatibilidad. Intenta activar la cámara nuevamente."
                    return@launch
                }
                require(availability.isSupported) { "Este teléfono no es compatible con realidad aumentada. El inventario sigue disponible." }
                if (ArCoreApk.getInstance().requestInstall(requireActivity(), !installRequested) == ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
                    installRequested = true
                    status.text = "Completa la instalación de Servicios de Google Play para RA."
                    return@launch
                }
                if (session == null) {
                    val target = requireNotNull(shelf)
                    val activity = requireActivity()
                    // Feature extraction is expensive; the bitmap and database are prepared off the UI thread.
                    val prepared = withContext(Dispatchers.Default) {
                        val active = Session(activity)
                        creating = active
                        run {
                            val image = ShelfMarker.bitmap(target.id)
                            val database = try { AugmentedImageDatabase(active).apply { addImage(target.id, image, ShelfMarker.WIDTH_METERS) } }
                                finally { image.recycle() }
                            active.configure(Config(active).apply {
                                augmentedImageDatabase = database
                                focusMode = Config.FocusMode.AUTO
                                planeFindingMode = Config.PlaneFindingMode.DISABLED
                            })
                            active
                        }
                    }
                    ensureActive()
                    session = prepared
                    creating = null
                }
                renderer.failed = false
                session!!.resume()
                running = true
                glView?.onResume()
                status.text = "Busca el marcador completo. Mueve el teléfono lentamente."
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                pauseCamera()
                session?.close(); session = null
                userStarted = false
                status.text = e.userMessage("iniciar la cámara RA")
            } finally {
                creating?.close()
                if (view != null) start.isEnabled = true
            }
        }
    }

    private fun pauseCamera() {
        glView?.onPause()
        running = false
        renderer.clearAnchor()
        session?.pause()
        panel.visibility = View.INVISIBLE
    }

    override fun onResume() { super.onResume(); if (userStarted && shelf != null) resumeCamera() }
    override fun onPause() { setup?.cancel(); pauseCamera(); super.onPause() }
    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putBoolean("started", userStarted); out.putBoolean("asked", permissionRequested)
    }
    override fun onDestroyView() {
        setup?.cancel()
        session?.close(); session = null
        glView = null; shelf = null
        super.onDestroyView()
    }
}
