package com.example.dajho

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView

/** Pin registered suppliers without collecting the device's location. */
@Suppress("DEPRECATION")
class ProviderMapFragment : Fragment() {
    private var mapView: MapView? = null
    private var map: MapLibreMap? = null
    private var business = 0L
    private var owner = false
    private var store: ProviderLocationStore? = null
    private var providers = emptyList<JsonObject>()
    private var selected: Long? = null
    private var draft: GeoPoint? = null
    private lateinit var status: TextView
    private lateinit var address: TextInputEditText
    private lateinit var choose: MaterialButton
    private lateinit var save: MaterialButton
    private lateinit var route: MaterialButton
    private var restored = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        MapLibre.getInstance(requireContext())
        val root = inflater.inflate(R.layout.fragment_provider_map, container, false)
        root.findViewById<TextView>(R.id.spatialHeaderTitle).setText(R.string.spatial_map_title)
        root.findViewById<TextView>(R.id.spatialHeaderSubtitle).setText(R.string.spatial_map_subtitle)
        root.findViewById<android.widget.ImageView>(R.id.spatialHeaderIcon).setImageResource(R.drawable.ic_map_pin)
        status = root.findViewById(R.id.tvMapStatus)
        choose = root.findViewById(R.id.btnMapProvider)
        address = root.findViewById(R.id.etMapAddress)
        save = root.findViewById(R.id.btnMapSave)
        route = root.findViewById(R.id.btnMapRoute)
        val mv = MapView(root.context)
        mapView = mv
        root.findViewById<android.widget.FrameLayout>(R.id.mapContainer).addView(
            mv, android.widget.FrameLayout.LayoutParams(-1, -1)
        )
        mv.setOnTouchListener { touched, event ->
            val finished = event.actionMasked == android.view.MotionEvent.ACTION_UP ||
                event.actionMasked == android.view.MotionEvent.ACTION_CANCEL
            touched.parent?.requestDisallowInterceptTouchEvent(!finished)
            if (event.actionMasked == android.view.MotionEvent.ACTION_UP) touched.performClick()
            false
        }
        mv.onCreate(state?.getBundle("map"))
        selected = state?.getLong("provider")?.takeIf { it > 0 }
        if (state?.containsKey("lat") == true) draft = GeoPoint(state.getDouble("lat"), state.getDouble("lon"))
        address.setText(state?.getString("address"))
        restored = state != null
        mv.getMapAsync { ready ->
            if (view == null) return@getMapAsync
            map = ready
            ready.setStyle("https://tiles.openfreemap.org/styles/liberty") {
                if (map === ready && view != null) drawPins()
            }
            if (state == null) ready.cameraPosition = CameraPosition.Builder()
                .target(LatLng(-1.5926, -79.0000)).zoom(13.0).build()
            ready.addOnMapClickListener { p ->
                if (owner && selected != null) {
                    draft = GeoPoint(p.latitude, p.longitude)
                    drawPins()
                    status.text = "Punto seleccionado. Completa la dirección y guarda."
                }
                true
            }
            ready.setOnMarkerClickListener { marker ->
                marker.snippet?.toLongOrNull()?.let { id -> selectProvider(id) }
                true
            }
            drawPins()
        }
        return root
    }

    override fun onViewCreated(view: View, state: Bundle?) {
        choose.setOnClickListener {
            MaterialAlertDialogBuilder(choose.context).setTitle("Proveedor")
                .setItems(providers.map { it.str("nombre") }.toTypedArray()) { _, index ->
                    providers[index].str("id").toLongOrNull()?.let(::selectProvider)
                }.show()
        }
        save.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    require(BusinessSession.current(requireContext())?.let { it.negocio_id == business && it.rol.equals("propietario", true) } == true) {
                        "Solo el propietario de este negocio puede editar ubicaciones"
                    }
                    val point = requireNotNull(draft) { "Toca el mapa para indicar la ubicación" }
                    store!!.save(ProviderLocation(requireNotNull(selected), address.text.toString().trim(), point))
                    status.text = "Ubicación guardada en este dispositivo."
                    route.isEnabled = true
                    drawPins()
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    status.text = e.userMessage("guardar la ubicación")
                }
            }
        }
        route.setOnClickListener {
            val point = store?.all()?.firstOrNull { it.providerId == selected }?.point ?: return@setOnClickListener
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(point.routeUrl()))) }
            catch (_: ActivityNotFoundException) { status.text = "No hay una aplicación disponible para abrir la ruta." }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val membership = BusinessSession.current(requireContext()) ?: error("No hay negocio activo")
                business = requireNotNull(membership.negocio_id)
                owner = membership.rol.equals("propietario", true)
                require(owner) { "Solo el propietario consulta proveedores" }
                store = ProviderLocationStore(requireContext(), business)
                val db = DajhoDatabase.getInstance(requireContext())
                val cached = db.getGestionItems(business, "proveedor")
                providers = cached?.let { ScreenArgs.json.parseToJsonElement(it).jsonArray.map { row -> row.jsonObject } }.orEmpty()
                if (requireContext().hasInternetConnection()) {
                    try {
                        val all = mutableListOf<JsonObject>()
                        do {
                            val page = SupabaseModule.client.postgrest.rpc("listar_gestion", buildJsonObject {
                                put("p_negocio", business); put("p_modulo", "proveedor"); put("p_offset", all.size)
                            }).decodeAs<JsonArray>().map { it.jsonObject }
                            all.addAll(page)
                        } while (page.size == 200)
                        providers = all
                        db.saveGestionItems(business, "proveedor", JsonArray(all).toString())
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        status.text = "No se pudo actualizar. Se muestran proveedores guardados."
                    }
                }
                choose.isEnabled = providers.isNotEmpty()
                save.isEnabled = providers.isNotEmpty()
                address.isEnabled = owner
                if (providers.isEmpty()) status.text = "Registra un proveedor en Gestión antes de ubicarlo."
                else {
                    status.text = "Selecciona proveedor y toca el mapa. Datos guardados solo en este dispositivo; el mapa requiere internet."
                    val id = selected?.takeIf { key -> providers.any { it.str("id") == key.toString() } }
                    if (id != null) selectProvider(id, keepDraft = restored)
                }
                drawPins()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                status.text = e.userMessage("cargar proveedores")
            } finally {
                view.findViewById<View>(R.id.mapLoading).visibility = View.GONE
            }
        }
    }

    private fun selectProvider(id: Long, keepDraft: Boolean = false) {
        selected = id
        val saved = store?.all()?.firstOrNull { it.providerId == id }
        choose.text = providers.firstOrNull { it.str("id") == id.toString() }?.str("nombre") ?: "Proveedor"
        if (!keepDraft) {
            draft = saved?.point
            address.setText(saved?.address.orEmpty())
        }
        route.isEnabled = saved != null
        draft?.let { p -> map?.cameraPosition = CameraPosition.Builder().target(LatLng(p.latitude, p.longitude)).zoom(15.0).build() }
        drawPins()
    }

    private fun drawPins() {
        val ready = map ?: return
        ready.clear()
        val visibleIds = providers.map { it.str("id") }.toSet()
        store?.all()?.filter { it.providerId.toString() in visibleIds && it.providerId != selected }?.forEach { pin ->
            ready.addMarker(MarkerOptions().position(LatLng(pin.point.latitude, pin.point.longitude))
                .title(providers.firstOrNull { it.str("id") == pin.providerId.toString() }?.str("nombre"))
                .snippet(pin.providerId.toString()))
        }
        draft?.let { p ->
            ready.addMarker(MarkerOptions().position(LatLng(p.latitude, p.longitude)).title(choose.text.toString()).snippet(selected?.toString()))
        }
    }

    override fun onStart() { super.onStart(); mapView?.onStart() }
    override fun onResume() { super.onResume(); mapView?.onResume() }
    override fun onPause() { mapView?.onPause(); super.onPause() }
    override fun onStop() { mapView?.onStop(); super.onStop() }
    override fun onLowMemory() { super.onLowMemory(); mapView?.onLowMemory() }
    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        val bundle = Bundle()
        mapView?.onSaveInstanceState(bundle)
        out.putBundle("map", bundle)
        selected?.let { out.putLong("provider", it) }
        draft?.let { out.putDouble("lat", it.latitude); out.putDouble("lon", it.longitude) }
        out.putString("address", address.text.toString())
    }
    override fun onDestroyView() { mapView?.onDestroy(); mapView = null; map = null; super.onDestroyView() }
}
