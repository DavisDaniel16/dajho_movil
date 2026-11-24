package com.example.dajho

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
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
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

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
    private lateinit var createProviderBtn: MaterialButton
    private lateinit var save: MaterialButton
    private lateinit var route: MaterialButton
    private var restored = false

    private lateinit var btnToggleFilterPanel: LinearLayout
    private lateinit var tvToggleFilterTitle: TextView
    private lateinit var ivToggleFilterIcon: ImageView
    private lateinit var llFilterContent: LinearLayout
    private lateinit var actvMapFilterMode: AutoCompleteTextView
    private lateinit var llPersonSearchContainer: LinearLayout
    private lateinit var etFilterPerson: TextInputEditText
    private lateinit var llLocationFilterContainer: LinearLayout
    private lateinit var actvFilterLocationText: AutoCompleteTextView
    private lateinit var etFilterRadiusKm: TextInputEditText
    private lateinit var btnClearFilter: MaterialButton
    private lateinit var tvFilterSummary: TextView

    private var restoredFilterMode: String? = null
    private var restoredFilterPerson: String? = null
    private var restoredFilterLocation: String? = null
    private var restoredFilterRadius: String? = null
    private var isFilterExpanded = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        MapLibre.getInstance(requireContext())
        val root = inflater.inflate(R.layout.fragment_provider_map, container, false)
        root.findViewById<TextView>(R.id.spatialHeaderTitle).setText(R.string.spatial_map_title)
        root.findViewById<TextView>(R.id.spatialHeaderSubtitle).setText(R.string.spatial_map_subtitle)
        root.findViewById<ImageView>(R.id.spatialHeaderIcon).setImageResource(R.drawable.ic_map_pin)
        status = root.findViewById(R.id.tvMapStatus)
        choose = root.findViewById(R.id.btnMapProvider)
        createProviderBtn = root.findViewById(R.id.btnCreateProvider)
        address = root.findViewById(R.id.etMapAddress)
        save = root.findViewById(R.id.btnMapSave)
        route = root.findViewById(R.id.btnMapRoute)

        btnToggleFilterPanel = root.findViewById(R.id.btnToggleFilterPanel)
        tvToggleFilterTitle = root.findViewById(R.id.tvToggleFilterTitle)
        ivToggleFilterIcon = root.findViewById(R.id.ivToggleFilterIcon)
        llFilterContent = root.findViewById(R.id.llFilterContent)
        actvMapFilterMode = root.findViewById(R.id.actvMapFilterMode)
        llPersonSearchContainer = root.findViewById(R.id.llPersonSearchContainer)
        etFilterPerson = root.findViewById(R.id.etFilterPerson)
        llLocationFilterContainer = root.findViewById(R.id.llLocationFilterContainer)
        actvFilterLocationText = root.findViewById(R.id.actvFilterLocationText)
        etFilterRadiusKm = root.findViewById(R.id.etFilterRadiusKm)
        btnClearFilter = root.findViewById(R.id.btnClearFilter)
        tvFilterSummary = root.findViewById(R.id.tvFilterSummary)

        restoredFilterMode = state?.getString("filter_mode")
        restoredFilterPerson = state?.getString("filter_person")
        restoredFilterLocation = state?.getString("filter_location")
        restoredFilterRadius = state?.getString("filter_radius")
        isFilterExpanded = state?.getBoolean("filter_expanded", false) ?: false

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
                    status.setText(R.string.spatial_map_point_selected)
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
        setupMapFilters()

        choose.setOnClickListener {
            MaterialAlertDialogBuilder(choose.context).setTitle("Proveedor")
                .setItems(providers.map { it.str("nombre") }.toTypedArray()) { _, index ->
                    providers[index].str("id").toLongOrNull()?.let(::selectProvider)
                }.show()
        }

        createProviderBtn.setOnClickListener {
            showNewProviderDialog()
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
                    updatePlaceFilterSuggestions()
                    drawPins()
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    status.text = e.userMessage("guardar la ubicación")
                }
            }
        }

        route.setOnClickListener {
            val point = store?.all()?.firstOrNull { it.providerId == selected }?.point ?: return@setOnClickListener
            openGoogleMapsRoute(point)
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
                createProviderBtn.isEnabled = owner
                save.isEnabled = providers.isNotEmpty()
                address.isEnabled = owner
                if (providers.isEmpty()) status.text = "Registra un proveedor en Gestión o con '+ Nuevo' antes de ubicarlo."
                else {
                    status.text = "Selecciona proveedor y toca el mapa. Datos guardados solo en este dispositivo; el mapa requiere internet."
                    val id = selected?.takeIf { key -> providers.any { it.str("id") == key.toString() } }
                    if (id != null) selectProvider(id, keepDraft = restored)
                }
                updatePlaceFilterSuggestions()
                drawPins()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                status.text = e.userMessage("cargar proveedores")
            } finally {
                view.findViewById<View>(R.id.mapLoading).visibility = View.GONE
            }
        }
    }

    private fun setupMapFilters() {
        setFilterPanelExpanded(isFilterExpanded)

        btnToggleFilterPanel.setOnClickListener {
            setFilterPanelExpanded(!isFilterExpanded)
        }

        val filterTypeOptions = arrayOf(
            getString(R.string.spatial_map_filter_option_all),
            getString(R.string.spatial_map_filter_option_person),
            getString(R.string.spatial_map_filter_option_location)
        )
        val modeAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, filterTypeOptions)
        actvMapFilterMode.setAdapter(modeAdapter)

        val initialMode = restoredFilterMode ?: filterTypeOptions[0]
        actvMapFilterMode.setText(initialMode, false)
        restoredFilterPerson?.let { etFilterPerson.setText(it) }
        restoredFilterLocation?.let { actvFilterLocationText.setText(it) }
        restoredFilterRadius?.let { etFilterRadiusKm.setText(it) }

        updateFilterContainersVisibility(initialMode)

        actvMapFilterMode.setOnItemClickListener { _, _, _, _ ->
            val selectedMode = actvMapFilterMode.text.toString()
            updateFilterContainersVisibility(selectedMode)
            drawPins()
        }

        etFilterPerson.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { drawPins() }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        actvFilterLocationText.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { drawPins() }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        actvFilterLocationText.setOnItemClickListener { _, _, _, _ -> drawPins() }

        etFilterRadiusKm.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { drawPins() }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        btnClearFilter.setOnClickListener {
            resetAllFilters()
        }
    }

    private fun setFilterPanelExpanded(expanded: Boolean) {
        isFilterExpanded = expanded
        llFilterContent.visibility = if (expanded) View.VISIBLE else View.GONE
        tvToggleFilterTitle.text = if (expanded) getString(R.string.spatial_map_filter_toggle_hide) else getString(R.string.spatial_map_filter_toggle_show)
        ivToggleFilterIcon.setImageResource(if (expanded) R.drawable.ic_minus else R.drawable.ic_plus)
    }

    private fun updateFilterContainersVisibility(modeText: String) {
        if (!::llPersonSearchContainer.isInitialized) return
        val personModeText = getString(R.string.spatial_map_filter_option_person)
        val locationModeText = getString(R.string.spatial_map_filter_option_location)

        llPersonSearchContainer.visibility = if (modeText == personModeText) View.VISIBLE else View.GONE
        llLocationFilterContainer.visibility = if (modeText == locationModeText) View.VISIBLE else View.GONE
    }

    private fun resetAllFilters() {
        val allOption = getString(R.string.spatial_map_filter_option_all)
        actvMapFilterMode.setText(allOption, false)
        etFilterPerson.setText("")
        actvFilterLocationText.setText("")
        etFilterRadiusKm.setText(getString(R.string.spatial_default_radius_km))
        updateFilterContainersVisibility(allOption)
        setFilterPanelExpanded(false)
        drawPins()
    }

    private fun updatePlaceFilterSuggestions() {
        val places = store?.all()?.map { it.address.trim() }?.filter { it.isNotBlank() }?.distinct().orEmpty()
        if (places.isNotEmpty() && isAdded) {
            val placeAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, places)
            actvFilterLocationText.setAdapter(placeAdapter)
        }
    }

    private fun showNewProviderDialog() {
        val ctx = requireContext()
        val layout = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 16, 48, 16)
        }

        val tilName = TextInputLayout(ctx).apply {
            hint = getString(R.string.spatial_new_provider_name)
        }
        val etName = TextInputEditText(tilName.context).apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
            filters = arrayOf(android.text.InputFilter.LengthFilter(60))
        }
        tilName.addView(etName)

        val tilId = TextInputLayout(ctx).apply {
            hint = getString(R.string.spatial_new_provider_id)
            layoutParams = LinearLayout.LayoutParams(-1, -1).apply { topMargin = 16 }
        }
        val etId = TextInputEditText(tilId.context).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            keyListener = android.text.method.DigitsKeyListener.getInstance("0123456789")
            filters = arrayOf(android.text.InputFilter.LengthFilter(13))
        }
        tilId.addView(etId)

        val tilPhone = TextInputLayout(ctx).apply {
            hint = getString(R.string.spatial_new_provider_phone)
            layoutParams = LinearLayout.LayoutParams(-1, -1).apply { topMargin = 16 }
        }
        val etPhone = TextInputEditText(tilPhone.context).apply {
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            keyListener = android.text.method.DigitsKeyListener.getInstance("0123456789")
            filters = arrayOf(android.text.InputFilter.LengthFilter(10))
        }
        tilPhone.addView(etPhone)

        layout.addView(tilName)
        layout.addView(tilId)
        layout.addView(tilPhone)

        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.spatial_new_provider_title)
            .setView(layout)
            .setNegativeButton(R.string.spatial_cancel, null)
            .setPositiveButton("Guardar") { _, _ ->
                val name = etName.text.toString().trim()
                val idNum = etId.text.toString().trim()
                val phone = etPhone.text.toString().trim()
                if (!InputSanitizer.isValidBusinessName(name, 60)) {
                    status.text = "Ingresa un nombre de proveedor válido (máx 60 caracteres)"
                    return@setPositiveButton
                }
                if (idNum.isNotBlank() && !EcuadorIdentification.isValid(idNum)) {
                    status.text = "Cédula o RUC de proveedor inválido"
                    return@setPositiveButton
                }
                if (phone.isNotBlank() && !InputSanitizer.isValidPhone(phone)) {
                    status.text = "El teléfono debe contener máximo 10 dígitos"
                    return@setPositiveButton
                }
                saveNewProvider(name, idNum, phone)
            }.show()
    }

    private fun saveNewProvider(nombre: String, identificacion: String, telefono: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val db = DajhoDatabase.getInstance(requireContext())
                val newProviderData = buildJsonObject {
                    put("nombre", nombre)
                    put("identificacion", identificacion)
                    put("telefono", telefono)
                }
                var newId = System.currentTimeMillis()
                if (requireContext().hasInternetConnection()) {
                    runCatching {
                        val res = SupabaseModule.client.postgrest.rpc("guardar_catalogo", buildJsonObject {
                            put("p_negocio", business)
                            put("p_modulo", "proveedor")
                            put("p_id", JsonNull)
                            put("p_datos", newProviderData)
                        }).decodeAs<JsonElement>()
                        (res as? JsonPrimitive)?.contentOrNull?.toLongOrNull()?.let { newId = it }
                    }
                }
                val newProviderObj = buildJsonObject {
                    put("id", newId.toString())
                    put("nombre", nombre)
                    put("identificacion", identificacion)
                    put("telefono", telefono)
                }
                val updatedProviders = providers + newProviderObj
                providers = updatedProviders
                db.saveGestionItems(business, "proveedor", JsonArray(updatedProviders).toString())

                choose.isEnabled = true
                save.isEnabled = true
                selectProvider(newId)
                status.text = getString(R.string.spatial_map_provider_created, nombre)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                status.text = e.userMessage("guardar proveedor")
            }
        }
    }

    private fun openGoogleMapsRoute(point: GeoPoint) {
        val googleMapsUri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${point.latitude},${point.longitude}")
        val intent = Intent(Intent.ACTION_VIEW, googleMapsUri).apply {
            setPackage("com.google.android.apps.maps")
        }
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(point.routeUrl())))
            } catch (_: ActivityNotFoundException) {
                status.setText(R.string.spatial_map_no_maps_app)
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

        val allSavedLocations = store?.all().orEmpty()
        val totalSavedCount = allSavedLocations.size
        val modeText = if (::actvMapFilterMode.isInitialized) actvMapFilterMode.text.toString() else getString(R.string.spatial_map_filter_option_all)

        val optionAllText = getString(R.string.spatial_map_filter_option_all)
        val optionPersonText = getString(R.string.spatial_map_filter_option_person)
        val optionLocationText = getString(R.string.spatial_map_filter_option_location)

        val matchingProviders = when (modeText) {
            optionPersonText -> {
                val query = if (::etFilterPerson.isInitialized) etFilterPerson.text.toString().trim() else ""
                if (query.isEmpty()) providers
                else providers.filter { p ->
                    val pId = p.str("id")
                    val locAddress = allSavedLocations.firstOrNull { it.providerId.toString() == pId }?.address.orEmpty()
                    p.str("nombre").contains(query, ignoreCase = true) ||
                        p.str("identificacion").contains(query, ignoreCase = true) ||
                        p.str("telefono").contains(query, ignoreCase = true) ||
                        locAddress.contains(query, ignoreCase = true)
                }
            }
            optionLocationText -> {
                val locationQuery = if (::actvFilterLocationText.isInitialized) actvFilterLocationText.text.toString().trim() else ""
                val radiusKm = if (::etFilterRadiusKm.isInitialized) etFilterRadiusKm.text.toString().toDoubleOrNull() ?: 10.0 else 10.0

                val savedPoints = allSavedLocations.map { it.point }
                val centerLat = if (savedPoints.isNotEmpty()) savedPoints.map { it.latitude }.average() else -1.5926
                val centerLon = if (savedPoints.isNotEmpty()) savedPoints.map { it.longitude }.average() else -79.0000

                providers.filter { p ->
                    val pId = p.str("id")
                    val loc = allSavedLocations.firstOrNull { it.providerId.toString() == pId }
                    if (loc == null) false
                    else {
                        val matchesText = locationQuery.isEmpty() ||
                            loc.address.contains(locationQuery, ignoreCase = true) ||
                            p.str("nombre").contains(locationQuery, ignoreCase = true)
                        val dist = calculateDistanceKm(centerLat, centerLon, loc.point.latitude, loc.point.longitude)
                        val matchesRadius = radiusKm <= 0 || dist <= radiusKm
                        matchesText && matchesRadius
                    }
                }
            }
            else -> providers
        }

        val visibleIds = matchingProviders.map { it.str("id") }.toSet()
        val visibleLocations = allSavedLocations.filter { it.providerId.toString() in visibleIds }

        visibleLocations.filter { it.providerId != selected }.forEach { pin ->
            ready.addMarker(
                MarkerOptions().position(LatLng(pin.point.latitude, pin.point.longitude))
                    .title(providers.firstOrNull { it.str("id") == pin.providerId.toString() }?.str("nombre") ?: pin.address.ifEmpty { "Proveedor" })
                    .snippet(pin.providerId.toString())
            )
        }

        draft?.let { p ->
            if (selected == null || selected.toString() in visibleIds || modeText == optionAllText) {
                ready.addMarker(
                    MarkerOptions().position(LatLng(p.latitude, p.longitude))
                        .title(choose.text.toString())
                        .snippet(selected?.toString())
                )
            }
        }

        if (::tvFilterSummary.isInitialized) {
            tvFilterSummary.text = if (modeText == optionAllText || modeText.isBlank()) {
                "Todos los proveedores con ubicación ($totalSavedCount) en el mapa."
            } else {
                "Mostrando ${visibleLocations.size} de $totalSavedCount proveedores ubicados."
            }
        }

        if (modeText != optionAllText && visibleLocations.isNotEmpty()) {
            val firstPoint = visibleLocations.first().point
            ready.cameraPosition = CameraPosition.Builder()
                .target(LatLng(firstPoint.latitude, firstPoint.longitude))
                .zoom(13.5)
                .build()
        }
    }

    private fun calculateDistanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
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
        out.putBoolean("filter_expanded", isFilterExpanded)
        if (::actvMapFilterMode.isInitialized) out.putString("filter_mode", actvMapFilterMode.text.toString())
        if (::etFilterPerson.isInitialized) out.putString("filter_person", etFilterPerson.text.toString())
        if (::actvFilterLocationText.isInitialized) out.putString("filter_location", actvFilterLocationText.text.toString())
        if (::etFilterRadiusKm.isInitialized) out.putString("filter_radius", etFilterRadiusKm.text.toString())
    }
    override fun onDestroyView() { mapView?.onDestroy(); mapView = null; map = null; super.onDestroyView() }
}
