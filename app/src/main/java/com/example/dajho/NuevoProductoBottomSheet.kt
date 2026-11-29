package com.example.dajho

import android.app.Dialog
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AutoCompleteTextView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.textfield.TextInputEditText
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.Locale

class NuevoProductoBottomSheet : BottomSheetDialogFragment() {

    private lateinit var tvStepIndicator: TextView
    private lateinit var progressWizard: LinearProgressIndicator

    private lateinit var layoutStep1: LinearLayout
    private lateinit var layoutStep2: LinearLayout
    private lateinit var layoutStep3: LinearLayout
    private lateinit var layoutStep4: LinearLayout

    private lateinit var etNombreProducto: TextInputEditText
    private lateinit var etMarcaProducto: TextInputEditText
    private lateinit var actCategoriaProducto: AutoCompleteTextView
    private lateinit var actTemporadaProducto: AutoCompleteTextView
    private lateinit var layoutPhotoContainer: LinearLayout

    private lateinit var btnPresetRopa: MaterialButton
    private lateinit var btnPresetCalzado: MaterialButton
    private lateinit var chipGroupTallas: ChipGroup
    private lateinit var chipGroupColores: ChipGroup
    private lateinit var etColorPersonalizado: TextInputEditText
    private lateinit var tvTallasCount: TextView
    private lateinit var tvTallasSeleccionadasResumen: TextView
    private lateinit var tvColoresCount: TextView
    private lateinit var tvCombinacionesPreview: TextView

    private lateinit var rvVariantes: RecyclerView
    private lateinit var btnAgregarVariante: MaterialButton

    private lateinit var tvSummaryNombre: TextView
    private lateinit var tvSummaryCategoria: TextView
    private lateinit var tvSummaryTotalVariantes: TextView
    private lateinit var tvSummaryTotalStock: TextView
    private lateinit var tvSummaryTotalCosto: TextView
    private lateinit var tvSummaryTotalVenta: TextView
    private lateinit var layoutSummaryVariantsBreakdown: LinearLayout

    private lateinit var btnPasoAnterior: MaterialButton
    private lateinit var btnCrearProducto: MaterialButton

    private var currentStep = 1
    private var isCalzadoType = false
    private var requestId = java.util.UUID.randomUUID().toString()
    private var contentDraft = ProductContent()
    private var contentEditor: ProductContentEditor? = null
    private var branch: Long? = null
    private var owner: String? = null
    private var userNegocioId: Long? = null

    private val selectedTallasSet = LinkedHashSet<String>()
    private val selectedColoresSet = LinkedHashSet<String>()

    private val listaVariantesInput = mutableListOf<VarianteInputDto>()
    private lateinit var varianteInputAdapter: VarianteInputAdapter

    private var selectedCategoriaId: Long? = null
    private var selectedTemporadaId: Long? = null

    private val photos = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) viewLifecycleOwner.lifecycleScope.launch {
            try {
                contentEditor?.importPhotos(uris, requireNotNull(userNegocioId), requireNotNull(owner))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                AppFeedback.makeText(requireContext(), e.userMessage(), AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
            }
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        requestId = state?.getString("create_request") ?: requestId
        state?.getString("create_variants")?.let {
            listaVariantesInput.addAll(ScreenArgs.json.decodeFromString<List<VarianteInputDto>>(it))
        }
        state?.getString("create_content")?.let { contentDraft = ScreenArgs.json.decodeFromString(it) }
        branch = state?.getLong("create_branch")?.takeIf { it > 0 }
        userNegocioId = state?.getLong("create_business")?.takeIf { it > 0 }
        owner = state?.getString("create_owner")
        selectedCategoriaId = state?.getLong("create_category")?.takeIf { it > 0 }
        selectedTemporadaId = state?.getLong("create_season")?.takeIf { it > 0 }
        currentStep = state?.getInt("wizard_step") ?: 1
        isCalzadoType = state?.getBoolean("is_calzado_type") ?: false
        state?.getStringArrayList("selected_tallas")?.let { selectedTallasSet.addAll(it) }
        state?.getStringArrayList("selected_colores")?.let { selectedColoresSet.addAll(it) }
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putString("create_request", requestId)
        out.putString("create_variants", ScreenArgs.json.encodeToString(listaVariantesInput))
        out.putString("create_content", ScreenArgs.json.encodeToString(contentEditor?.value ?: contentDraft))
        out.putLong("create_business", userNegocioId ?: 0)
        out.putLong("create_branch", branch ?: 0)
        out.putString("create_owner", owner)
        out.putLong("create_category", selectedCategoriaId ?: 0)
        out.putLong("create_season", selectedTemporadaId ?: 0)
        out.putInt("wizard_step", currentStep)
        out.putBoolean("is_calzado_type", isCalzadoType)
        out.putStringArrayList("selected_tallas", ArrayList(selectedTallasSet))
        out.putStringArrayList("selected_colores", ArrayList(selectedColoresSet))
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return fixedRetailFooter(inflater.inflate(R.layout.bottom_sheet_nuevo_producto, container, false), R.id.btnCrearProducto)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tvStepIndicator = view.findViewById(R.id.tvStepIndicator)
        progressWizard = view.findViewById(R.id.progressWizard)

        layoutStep1 = view.findViewById(R.id.layoutStep1)
        layoutStep2 = view.findViewById(R.id.layoutStep2)
        layoutStep3 = view.findViewById(R.id.layoutStep3)
        layoutStep4 = view.findViewById(R.id.layoutStep4)

        etNombreProducto = view.findViewById(R.id.etNombreProducto)
        etMarcaProducto = view.findViewById(R.id.etMarcaProducto)
        actCategoriaProducto = view.findViewById(R.id.actCategoriaProducto)
        actTemporadaProducto = view.findViewById(R.id.actTemporadaProducto)
        layoutPhotoContainer = view.findViewById(R.id.layoutPhotoContainer)

        btnPresetRopa = view.findViewById(R.id.btnPresetRopa)
        btnPresetCalzado = view.findViewById(R.id.btnPresetCalzado)
        chipGroupTallas = view.findViewById(R.id.chipGroupTallas)
        chipGroupColores = view.findViewById(R.id.chipGroupColores)
        etColorPersonalizado = view.findViewById(R.id.etColorPersonalizado)
        tvTallasCount = view.findViewById(R.id.tvTallasCount)
        tvTallasSeleccionadasResumen = view.findViewById(R.id.tvTallasSeleccionadasResumen)
        tvColoresCount = view.findViewById(R.id.tvColoresCount)
        tvCombinacionesPreview = view.findViewById(R.id.tvCombinacionesPreview)

        rvVariantes = view.findViewById(R.id.rvVariantes)
        btnAgregarVariante = view.findViewById(R.id.btnAgregarVariante)

        tvSummaryNombre = view.findViewById(R.id.tvSummaryNombre)
        tvSummaryCategoria = view.findViewById(R.id.tvSummaryCategoria)
        tvSummaryTotalVariantes = view.findViewById(R.id.tvSummaryTotalVariantes)
        tvSummaryTotalStock = view.findViewById(R.id.tvSummaryTotalStock)
        tvSummaryTotalCosto = view.findViewById(R.id.tvSummaryTotalCosto)
        tvSummaryTotalVenta = view.findViewById(R.id.tvSummaryTotalVenta)

        layoutSummaryVariantsBreakdown = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 12
            }
        }
        (tvSummaryTotalVenta.parent as? LinearLayout)?.addView(layoutSummaryVariantsBreakdown)

        btnPasoAnterior = view.findViewById(R.id.btnPasoAnterior)
        btnCrearProducto = view.findViewById(R.id.btnCrearProducto)

        if (listaVariantesInput.isEmpty()) {
            listaVariantesInput.add(VarianteInputDto())
        }

        varianteInputAdapter = VarianteInputAdapter(
            listaVariantesInput,
            getNombreProducto = { etNombreProducto.text.toString().trim() },
            onCalculate = { variant ->
                val key = "calc_${variant.localId}"
                childFragmentManager.setFragmentResultListener(key, viewLifecycleOwner) { _, result ->
                    variant.precioVenta = result.getString("price").orEmpty()
                    varianteInputAdapter.notifyDataSetChanged()
                }
                PriceCalculatorSheet.create(variant.precioCosto, key).show(childFragmentManager, key)
            }
        ) { position ->
            if (listaVariantesInput.size > 1) {
                listaVariantesInput.removeAt(position)
                varianteInputAdapter.notifyItemRemoved(position)
                varianteInputAdapter.notifyItemRangeChanged(position, listaVariantesInput.size)
            } else {
                AppFeedback.makeText(requireContext(), "Debe haber al menos una variante", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
            }
        }

        rvVariantes.layoutManager = LinearLayoutManager(requireContext())
        rvVariantes.adapter = varianteInputAdapter

        btnPresetRopa.setOnClickListener {
            if (isCalzadoType && selectedTallasSet.isNotEmpty()) {
                com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Cambiar a Ropa")
                    .setMessage("Se desmarcarán las tallas de calzado seleccionadas. ¿Deseas continuar?")
                    .setNegativeButton("Conservar", null)
                    .setPositiveButton("Cambiar") { _, _ ->
                        isCalzadoType = false
                        selectedTallasSet.clear()
                        updateTypeToggleUI()
                        renderTallaChips()
                        actualizarPreviewCombinaciones()
                    }.show()
            } else {
                isCalzadoType = false
                updateTypeToggleUI()
                renderTallaChips()
                actualizarPreviewCombinaciones()
            }
        }

        btnPresetCalzado.setOnClickListener {
            if (!isCalzadoType && selectedTallasSet.isNotEmpty()) {
                com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Cambiar a Calzado")
                    .setMessage("Se desmarcarán las tallas de ropa seleccionadas. ¿Deseas continuar?")
                    .setNegativeButton("Conservar", null)
                    .setPositiveButton("Cambiar") { _, _ ->
                        isCalzadoType = true
                        selectedTallasSet.clear()
                        updateTypeToggleUI()
                        renderTallaChips()
                        actualizarPreviewCombinaciones()
                    }.show()
            } else {
                isCalzadoType = true
                selectedTallasSet.clear()
                updateTypeToggleUI()
                renderTallaChips()
                actualizarPreviewCombinaciones()
            }
        }

        view.findViewById<MaterialButton>(R.id.btnAgregarColorCustom)?.setOnClickListener {
            val customColorInput = etColorPersonalizado.text.toString().trim()
            val customColor = ClothingFootwearHelper.normalizeColor(customColorInput)
            val valRes = ProductValidator.validateColor(customColor)
            if (valRes is ProductValidator.ValidationResult.Error) {
                AppFeedback.makeText(requireContext(), valRes.message, AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
            } else if (customColor.isNotEmpty()) {
                selectedColoresSet.add(customColor)
                etColorPersonalizado.text?.clear()
                renderColorChips()
                actualizarPreviewCombinaciones()
            }
        }

        btnAgregarVariante.setOnClickListener {
            listaVariantesInput.add(VarianteInputDto())
            varianteInputAdapter.notifyItemInserted(listaVariantesInput.size - 1)
        }

        contentEditor = ProductContentEditor(this, layoutPhotoContainer, contentDraft, { photos.launch(arrayOf("image/*")) })

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                require(BusinessSession.current(requireContext())?.rol == "propietario") { "Solo el propietario puede crear productos" }
                val negocioId = getNegocioId()
                require(userNegocioId == null || userNegocioId == negocioId) { "El negocio cambió" }
                userNegocioId = negocioId
                if (negocioId != null) {
                    val currentOwner = SyncManager.ownerFor(negocioId)
                    require(owner == null || owner == currentOwner) { "La sesión cambió" }
                    owner = currentOwner
                    val selected = StockBranchRepository.ensureSelected(requireContext(), negocioId)
                    require(branch == null || branch == selected.id) { "La sucursal cambió" }
                    branch = selected.id
                    cargarCategoriasYTemporadas(negocioId)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                AppFeedback.makeText(context, e.userMessage("cargar opciones del producto"), AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
            }
        }

        btnPasoAnterior.setOnClickListener {
            if (currentStep > 1) {
                currentStep--
                actualizarPasoWizard()
            }
        }

        btnCrearProducto.setOnClickListener {
            if (currentStep < 4) {
                if (validarPasoActual()) {
                    if (currentStep == 2) {
                        generarMatrizDesdePresets()
                    }
                    currentStep++
                    actualizarPasoWizard()
                }
            } else {
                if (validarPasoActual()) {
                    crearProductoYVariantes()
                }
            }
        }

        updateTypeToggleUI()
        renderTallaChips()
        renderColorChips()
        actualizarPasoWizard()
    }

    private fun updateTypeToggleUI() {
        val primaryBg = androidx.core.content.ContextCompat.getColorStateList(requireContext(), R.color.primary)
        val primaryFg = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.on_primary)
        val outlineBg = androidx.core.content.ContextCompat.getColorStateList(requireContext(), R.color.surface)
        val outlineFg = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.on_surface)

        if (isCalzadoType) {
            btnPresetCalzado.backgroundTintList = primaryBg
            btnPresetCalzado.setTextColor(primaryFg)
            btnPresetCalzado.strokeWidth = 0

            btnPresetRopa.backgroundTintList = outlineBg
            btnPresetRopa.setTextColor(outlineFg)
            btnPresetRopa.strokeColor = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.outline))
            btnPresetRopa.strokeWidth = (1 * resources.displayMetrics.density).toInt()
        } else {
            btnPresetRopa.backgroundTintList = primaryBg
            btnPresetRopa.setTextColor(primaryFg)
            btnPresetRopa.strokeWidth = 0

            btnPresetCalzado.backgroundTintList = outlineBg
            btnPresetCalzado.setTextColor(outlineFg)
            btnPresetCalzado.strokeColor = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.outline))
            btnPresetCalzado.strokeWidth = (1 * resources.displayMetrics.density).toInt()
        }
    }

    private fun renderTallaChips() {
        chipGroupTallas.removeAllViews()
        val negocioId = userNegocioId ?: BusinessSession.selectedId ?: 0L
        val activeCatalog = SizeCatalogRepository.getActiveSizes(requireContext(), negocioId, isCalzadoType)

        // Filter out "Única" and "Sin talla" if type is Calzado
        val filteredPreset = if (isCalzadoType) {
            activeCatalog.filter { it != "Única" && it != "Sin talla" }
        } else {
            activeCatalog
        }

        val activeBg = androidx.core.content.ContextCompat.getColorStateList(requireContext(), R.color.primary_container)
        val activeFg = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.on_primary_container)
        val activeStroke = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.primary)

        val inactiveBg = androidx.core.content.ContextCompat.getColorStateList(requireContext(), R.color.surface_variant)
        val inactiveFg = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.on_surface_variant)
        val inactiveStroke = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.outline)

        for (tallaStr in filteredPreset) {
            val chip = Chip(requireContext()).apply {
                text = tallaStr
                isCheckable = true
                isChecked = selectedTallasSet.contains(tallaStr)

                fun applyStyle(checked: Boolean) {
                    if (checked) {
                        chipBackgroundColor = activeBg
                        setTextColor(activeFg)
                        chipStrokeColor = android.content.res.ColorStateList.valueOf(activeStroke)
                        chipStrokeWidth = 2 * resources.displayMetrics.density
                        isCheckedIconVisible = true
                    } else {
                        chipBackgroundColor = inactiveBg
                        setTextColor(inactiveFg)
                        chipStrokeColor = android.content.res.ColorStateList.valueOf(inactiveStroke)
                        chipStrokeWidth = 1 * resources.displayMetrics.density
                        isCheckedIconVisible = false
                    }
                }

                applyStyle(isChecked)

                setOnCheckedChangeListener { _, isChecked ->
                    if (isChecked) {
                        if (tallaStr == "Única" || tallaStr == "Sin talla") {
                            selectedTallasSet.clear()
                            selectedTallasSet.add(tallaStr)
                            renderTallaChips()
                        } else {
                            selectedTallasSet.removeAll { it == "Única" || it == "Sin talla" }
                            selectedTallasSet.add(tallaStr)
                            renderTallaChips()
                        }
                    } else {
                        selectedTallasSet.remove(tallaStr)
                        applyStyle(false)
                    }
                    actualizarPreviewCombinaciones()
                }
            }
            chipGroupTallas.addView(chip)
        }
    }

    private fun renderColorChips() {
        chipGroupColores.removeAllViews()

        val activeBg = androidx.core.content.ContextCompat.getColorStateList(requireContext(), R.color.primary_container)
        val activeFg = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.on_primary_container)
        val activeStroke = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.primary)

        for (colorStr in selectedColoresSet) {
            val chip = Chip(requireContext()).apply {
                text = colorStr
                isCheckable = true
                isChecked = true
                isCloseIconVisible = true

                chipBackgroundColor = activeBg
                setTextColor(activeFg)
                chipStrokeColor = android.content.res.ColorStateList.valueOf(activeStroke)
                chipStrokeWidth = 2 * resources.displayMetrics.density

                setOnCloseIconClickListener {
                    selectedColoresSet.remove(colorStr)
                    renderColorChips()
                    actualizarPreviewCombinaciones()
                }

                setOnCheckedChangeListener { _, isChecked ->
                    if (!isChecked) {
                        selectedColoresSet.remove(colorStr)
                        renderColorChips()
                        actualizarPreviewCombinaciones()
                    }
                }
            }
            chipGroupColores.addView(chip)
        }
    }

    private fun actualizarPreviewCombinaciones() {
        val numTallas = selectedTallasSet.size
        val numColores = selectedColoresSet.size
        val totalComb = if (numTallas == 0) 0 else (if (numColores == 0) numTallas else numTallas * numColores)

        tvTallasCount.text = "$numTallas seleccionada${if (numTallas == 1) "" else "s"}"
        tvColoresCount.text = "$numColores agregado${if (numColores == 1) "" else "s"}"

        tvTallasSeleccionadasResumen.text = if (selectedTallasSet.isEmpty()) {
            "Ninguna talla seleccionada."
        } else {
            "Tallas seleccionadas: ${selectedTallasSet.joinToString(", ")}"
        }

        tvCombinacionesPreview.text = "$numTallas talla${if (numTallas == 1) "" else "s"} × $numColores color${if (numColores == 1) "" else "es"} = $totalComb variante${if (totalComb == 1) "" else "s"}"
    }

    private fun validarPasoActual(): Boolean {
        return when (currentStep) {
            1 -> {
                val resNombre = ProductValidator.validateNombre(etNombreProducto.text.toString())
                if (resNombre is ProductValidator.ValidationResult.Error) {
                    AppFeedback.makeText(requireContext(), resNombre.message, AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                    etNombreProducto.requestFocus()
                    return false
                }
                val resMarca = ProductValidator.validateMarca(etMarcaProducto.text.toString())
                if (resMarca is ProductValidator.ValidationResult.Error) {
                    AppFeedback.makeText(requireContext(), resMarca.message, AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                    etMarcaProducto.requestFocus()
                    return false
                }
                true
            }
            2 -> {
                if (selectedTallasSet.isEmpty()) {
                    AppFeedback.makeText(requireContext(), "Selecciona al menos una talla activa para continuar", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                    return false
                }
                for (talla in selectedTallasSet) {
                    val res = ProductValidator.validateTalla(talla)
                    if (res is ProductValidator.ValidationResult.Error) {
                        AppFeedback.makeText(requireContext(), "Talla '$talla': ${res.message}", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                        return false
                    }
                }
                for (color in selectedColoresSet) {
                    val res = ProductValidator.validateColor(color)
                    if (res is ProductValidator.ValidationResult.Error) {
                        AppFeedback.makeText(requireContext(), "Color '$color': ${res.message}", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                        return false
                    }
                }
                true
            }
            3, 4 -> {
                if (listaVariantesInput.isEmpty()) {
                    AppFeedback.makeText(requireContext(), "Agrega al menos una variante", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                    return false
                }
                for ((idx, variant) in listaVariantesInput.withIndex()) {
                    val res = ProductValidator.validateVarianteInput(variant)
                    if (res is ProductValidator.ValidationResult.Error) {
                        AppFeedback.makeText(requireContext(), "Variante #${idx + 1}: ${res.message}", AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
                        return false
                    }
                }
                true
            }
            else -> true
        }
    }

    private fun generarMatrizDesdePresets() {
        val tallas = selectedTallasSet.toList()
        val colores = selectedColoresSet.toList()

        if (tallas.isNotEmpty()) {
            val nombre = etNombreProducto.text.toString().trim()
            val nuevas = ClothingFootwearHelper.generarMatrizVariantes(
                nombreProducto = nombre,
                tallas = tallas,
                colores = colores.ifEmpty { listOf("Estándar") },
                precioCosto = 0.0,
                precioVenta = 0.0,
                stockInicial = 1
            )
            listaVariantesInput.clear()
            listaVariantesInput.addAll(nuevas)
            varianteInputAdapter.notifyDataSetChanged()
        }
    }

    private fun actualizarPasoWizard() {
        layoutStep1.visibility = if (currentStep == 1) View.VISIBLE else View.GONE
        layoutStep2.visibility = if (currentStep == 2) View.VISIBLE else View.GONE
        layoutStep3.visibility = if (currentStep == 3) View.VISIBLE else View.GONE
        layoutStep4.visibility = if (currentStep == 4) View.VISIBLE else View.GONE

        btnPasoAnterior.visibility = if (currentStep > 1) View.VISIBLE else View.GONE

        progressWizard.progress = currentStep * 25
        when (currentStep) {
            1 -> {
                tvStepIndicator.text = "Paso 1 de 4: Información general"
                btnCrearProducto.text = "Siguiente: Tallas y colores"
            }
            2 -> {
                tvStepIndicator.text = "Paso 2 de 4: Tallas y colores"
                btnCrearProducto.text = "Siguiente: Variantes y precios"
            }
            3 -> {
                tvStepIndicator.text = "Paso 3 de 4: Variantes y precios"
                btnCrearProducto.text = "Siguiente: Revisar y confirmar"
            }
            4 -> {
                tvStepIndicator.text = "Paso 4 de 4: Revisión y confirmación"
                btnCrearProducto.text = "Crear Producto"
                prepararResumenFinal()
            }
        }
    }

    private fun prepararResumenFinal() {
        val nombre = etNombreProducto.text.toString().trim()
        val marca = etMarcaProducto.text.toString().trim().ifEmpty { "Sin marca" }
        val cat = actCategoriaProducto.text.toString()

        tvSummaryNombre.text = nombre
        tvSummaryCategoria.text = "Marca: $marca · $cat"

        val totalVars = listaVariantesInput.size
        val totalUnits = listaVariantesInput.sumOf { it.stock.toIntOrNull() ?: 0 }
        val totalCostoVal = listaVariantesInput.sumOf { (it.precioCosto.toDoubleOrNull() ?: 0.0) * (it.stock.toIntOrNull() ?: 0) }
        val totalVentaVal = listaVariantesInput.sumOf { (it.precioVenta.toDoubleOrNull() ?: 0.0) * (it.stock.toIntOrNull() ?: 0) }

        tvSummaryTotalVariantes.text = "Total Variantes: $totalVars"
        tvSummaryTotalStock.text = "Total Unidades Iniciales: $totalUnits uds."
        tvSummaryTotalCosto.text = "Costo Total Inventario: $${String.format(Locale.US, "%.2f", totalCostoVal)}"
        tvSummaryTotalVenta.text = "Valor Potencial de Venta: $${String.format(Locale.US, "%.2f", totalVentaVal)}"

        layoutSummaryVariantsBreakdown.removeAllViews()
        layoutSummaryVariantsBreakdown.addView(TextView(requireContext()).apply {
            text = "Desglose de Variantes:"
            textSize = 13f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.on_surface))
        })

        for (v in listaVariantesInput) {
            val tallaColor = listOfNotNull(v.talla.takeIf { it.isNotBlank() }, v.color.takeIf { it.isNotBlank() }).joinToString("/")
            val pc = v.precioCosto.toDoubleOrNull() ?: 0.0
            val pv = v.precioVenta.toDoubleOrNull() ?: 0.0
            val rowText = "• ${v.sku} (${tallaColor.ifEmpty { "Estándar" }}): Venta $${String.format(Locale.US, "%.2f", pv)} · Costo $${String.format(Locale.US, "%.2f", pc)} · Stock: ${v.stock} uds."

            layoutSummaryVariantsBreakdown.addView(TextView(requireContext()).apply {
                text = rowText
                textSize = 12f
                setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.on_surface_variant))
            })
        }
    }

    private suspend fun getNegocioId(): Long? = BusinessSession.current()?.negocio_id

    private fun crearProductoYVariantes() {
        val nombre = etNombreProducto.text.toString().trim()
        val marca = etMarcaProducto.text.toString().trim().ifEmpty { null }

        val negocioId = userNegocioId
        if (negocioId == null) {
            AppFeedback.makeText(requireContext(), "No se pudo identificar el negocio", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
            return
        }

        btnCrearProducto.isEnabled = false

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val session = BusinessSession.current(requireContext()) ?: error("Selecciona un negocio")
                require(session.negocio_id == negocioId && session.rol == "propietario") {"Solo el propietario del negocio seleccionado puede crear productos"}
                val ownerUser = SyncManager.ownerFor(negocioId)
                require(owner == null || owner == ownerUser) {"La sesión cambió. Vuelve a abrir el formulario"}
                val branchId = StockBranchRepository.ensureSelected(requireContext(), negocioId).id
                require(branch == null || branch == branchId) {"La sucursal cambió. Vuelve a abrir el formulario"}
                val payload = ProductCreationPayload.build(
                    negocioId, branchId, requestId, nombre, marca, selectedCategoriaId, selectedTemporadaId,
                    listaVariantesInput.toList(), contentEditor?.value ?: contentDraft
                )
                DajhoDatabase.getInstance(requireContext()).insertOwnedPending(
                    negocioId, "crear_producto_offline", payload.toString(), requestId, ownerUser,
                    "{\"no_local_effects\":true}"
                )
                SyncManager.notifyChanged()
                SyncManager.triggerSync(requireContext())
                parentFragmentManager.setFragmentResult("request_inventario_actualizado", Bundle.EMPTY)
                AppFeedback.makeText(requireContext(), getString(R.string.sync_product_saved), AppFeedback.LENGTH_SHORT, AppFeedback.Kind.SUCCESS).show()
                dismiss()

            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.e("NuevoProducto", "Error al crear producto: " + e.userMessage())
                AppFeedback.makeText(requireContext(), e.userMessage("crear el producto"), AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
                btnCrearProducto.isEnabled = true
            }
        }
    }

    private suspend fun cargarCategoriasYTemporadas(negocioId: Long) {
        try {
            val params = buildJsonObject {
                put("p_negocio", negocioId)
                put("p_modulo", "categoria")
                put("p_offset", 0)
            }
            if (requireContext().hasInternetConnection()) {
                val cats = SupabaseModule.client.postgrest.rpc("listar_gestion", params).decodeList<JsonObject>()
                val catNames = listOf("Sin categoría") + cats.map { it["nombre"]?.toString()?.replace("\"", "").orEmpty() }
                actCategoriaProducto.setAdapter(android.widget.ArrayAdapter<String>(requireContext(), android.R.layout.simple_dropdown_item_1line, catNames))
                actCategoriaProducto.setOnItemClickListener { _, _, position, _ ->
                    selectedCategoriaId = if (position > 0) cats[position - 1]["id"]?.toString()?.toLongOrNull() else null
                }
            }
        } catch (_: Exception) {}
    }

    override fun onCreateDialog(state: Bundle?): Dialog = (super.onCreateDialog(state) as BottomSheetDialog).also { expandRetailDialog(it) }
}
