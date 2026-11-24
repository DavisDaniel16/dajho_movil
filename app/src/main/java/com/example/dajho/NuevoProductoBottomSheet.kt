package com.example.dajho

import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.encodeToJsonElement
import androidx.activity.result.contract.ActivityResultContracts
import android.app.Dialog
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import androidx.core.os.bundleOf
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.put
import java.util.Locale

data class VarianteInsertDto(
    val sku: String,
    val talla: String?,
    val color: String?,
    val precio_costo: Double,
    val precio_venta: Double,
    val precio_minimo: Double?,
    val stock_actual: Int,
    val stock_minimo: Int?
)

class NuevoProductoBottomSheet : BottomSheetDialogFragment() {

    private lateinit var etNombreProducto: TextInputEditText
    private lateinit var etMarcaProducto: TextInputEditText
    private lateinit var actCategoriaProducto: AutoCompleteTextView
    private lateinit var actTemporadaProducto: AutoCompleteTextView
    private lateinit var rvVariantes: RecyclerView
    private lateinit var btnAgregarVariante: MaterialButton
    private lateinit var btnCrearProducto: MaterialButton

    private var requestId=java.util.UUID.randomUUID().toString()
    private var contentDraft=ProductContent()
    private var contentEditor:ProductContentEditor?=null
    private var branch:Long?=null
    private var owner:String?=null
    private val photos=registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {uris ->if(uris.isNotEmpty()) viewLifecycleOwner.lifecycleScope.launch {try {contentEditor?.importPhotos(uris,requireNotNull(userNegocioId),requireNotNull(owner))} catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;AppFeedback.makeText(requireContext(),e.userMessage(),AppFeedback.LENGTH_LONG,AppFeedback.Kind.ERROR).show()}}}
    override fun onCreate(state:Bundle?) {
        super.onCreate(state);requestId=state?.getString("create_request") ?: requestId
        state?.getString("create_variants")?.let {listaVariantesInput.addAll(ScreenArgs.json.decodeFromString<List<VarianteInputDto>>(it))}
        state?.getString("create_content")?.let {contentDraft=ScreenArgs.json.decodeFromString(it)}
        branch=state?.getLong("create_branch")?.takeIf {it>0};userNegocioId=state?.getLong("create_business")?.takeIf {it>0};owner=state?.getString("create_owner")
        selectedCategoriaId=state?.getLong("create_category")?.takeIf {it>0};selectedTemporadaId=state?.getLong("create_season")?.takeIf {it>0}
    }
    override fun onSaveInstanceState(out:Bundle) {
        super.onSaveInstanceState(out);out.putString("create_request",requestId);out.putString("create_variants",ScreenArgs.json.encodeToString(listaVariantesInput));out.putString("create_content",ScreenArgs.json.encodeToString(contentEditor?.value ?: contentDraft))
        out.putLong("create_business",userNegocioId ?: 0);out.putLong("create_branch",branch ?: 0);out.putString("create_owner",owner);out.putLong("create_category",selectedCategoriaId ?: 0);out.putLong("create_season",selectedTemporadaId ?: 0)
    }
    private val listaVariantesInput = mutableListOf<VarianteInputDto>()
    private lateinit var varianteInputAdapter: VarianteInputAdapter
    private var userNegocioId: Long? = null

    private var categoriasList: List<JsonObject> = emptyList()
    private var temporadasList: List<JsonObject> = emptyList()
    private var selectedCategoriaId: Long? = null
    private var selectedTemporadaId: Long? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return fixedRetailFooter(inflater.inflate(R.layout.bottom_sheet_nuevo_producto, container, false),R.id.btnCrearProducto)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        etNombreProducto = view.findViewById(R.id.etNombreProducto)
        etMarcaProducto = view.findViewById(R.id.etMarcaProducto)
        actCategoriaProducto = view.findViewById(R.id.actCategoriaProducto)
        actTemporadaProducto = view.findViewById(R.id.actTemporadaProducto)
        rvVariantes = view.findViewById(R.id.rvVariantes)
        btnAgregarVariante = view.findViewById(R.id.btnAgregarVariante)
        btnCrearProducto = view.findViewById(R.id.btnCrearProducto)

        if (listaVariantesInput.isEmpty()) {
            listaVariantesInput.add(VarianteInputDto())
        }

        varianteInputAdapter = VarianteInputAdapter(
            listaVariantesInput,
            getNombreProducto = { etNombreProducto.text.toString().trim() },
            onCalculate = {variant ->
                val key="calc_${variant.localId}"
                childFragmentManager.setFragmentResultListener(key,viewLifecycleOwner) {_,result ->variant.precioVenta=result.getString("price").orEmpty();varianteInputAdapter.notifyDataSetChanged()}
                PriceCalculatorSheet.create(variant.precioCosto,key).show(childFragmentManager,key)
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

        listaVariantesInput.forEach {variant ->childFragmentManager.setFragmentResultListener("calc_${variant.localId}",viewLifecycleOwner) {_,result ->variant.precioVenta=result.getString("price").orEmpty();varianteInputAdapter.notifyDataSetChanged()}}
        rvVariantes.layoutManager = LinearLayoutManager(requireContext())
        rvVariantes.adapter = varianteInputAdapter

        val btnMatrizTallas = view.findViewById<MaterialButton>(R.id.btnMatrizTallas)
        btnMatrizTallas?.setOnClickListener {
            mostrarDialogoMatriz()
        }

        btnAgregarVariante.setOnClickListener {
            val nueva = VarianteInputDto()
            listaVariantesInput.add(nueva)
            varianteInputAdapter.notifyItemInserted(listaVariantesInput.size - 1)
        }

        val form=rvVariantes.parent as android.widget.LinearLayout
        contentEditor=ProductContentEditor(this,form,contentDraft,{photos.launch(arrayOf("image/*"))},{busy ->btnCrearProducto.isEnabled=!busy})
        btnCrearProducto.isEnabled=false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                require(BusinessSession.current(requireContext())?.rol=="propietario") {"Solo el propietario puede crear productos"}
                val negocioId = getNegocioId()
                require(userNegocioId==null || userNegocioId==negocioId) {"El negocio cambió"}
                userNegocioId = negocioId
                if(negocioId!=null) {
                    val currentOwner=SyncManager.ownerFor(negocioId);require(owner==null || owner==currentOwner) {"La sesión cambió"};owner=currentOwner
                    val selected=StockBranchRepository.ensureSelected(requireContext(),negocioId);require(branch==null || branch==selected.id) {"La sucursal cambió; abre de nuevo el producto"};branch=selected.id;btnCrearProducto.isEnabled=true
                }
                if (negocioId != null) {
                    cargarCategoriasYTemporadas(negocioId)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                AppFeedback.makeText(context, e.userMessage("cargar las opciones del producto"), AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
            }
        }

        btnCrearProducto.setOnClickListener {
            crearProductoYVariantes()
        }
    }

    private fun mostrarDialogoMatriz() {
        val ctx = context ?: return
        val options = arrayOf("Tallas Ropa (XS, S, M, L, XL, XXL)", "Tallas Calzado (34 a 44)")
        var esCalzado = false

        com.google.android.material.dialog.MaterialAlertDialogBuilder(ctx)
            .setTitle("Generar Matriz para Ropa y Calzado")
            .setSingleChoiceItems(options, 0) { _, which ->
                esCalzado = (which == 1)
            }
            .setPositiveButton("Siguiente") { _, _ ->
                val tallasDisponibles = if (esCalzado) ClothingFootwearHelper.TALLAS_CALZADO else ClothingFootwearHelper.TALLAS_ROPA
                val checkedTallas = BooleanArray(tallasDisponibles.size)
                val seleccionadas = mutableListOf<String>()

                com.google.android.material.dialog.MaterialAlertDialogBuilder(ctx)
                    .setTitle(if (esCalzado) "Selecciona Tallas de Calzado" else "Selecciona Tallas de Ropa")
                    .setMultiChoiceItems(tallasDisponibles.toTypedArray(), checkedTallas) { _, index, isChecked ->
                        if (isChecked) seleccionadas.add(tallasDisponibles[index])
                        else seleccionadas.remove(tallasDisponibles[index])
                    }
                    .setPositiveButton("Generar") { _, _ ->
                        if (seleccionadas.isEmpty()) {
                            AppFeedback.makeText(ctx, "Selecciona al menos una talla", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                            return@setPositiveButton
                        }
                        val nombre = etNombreProducto.text.toString().trim()
                        val nuevasVariantes = ClothingFootwearHelper.generarMatrizVariantes(
                            nombreProducto = nombre,
                            tallas = seleccionadas,
                            colores = listOf("Estándar"),
                            precioCosto = 0.0,
                            precioVenta = 0.0,
                            stockInicial = 1
                        )
                        listaVariantesInput.clear()
                        listaVariantesInput.addAll(nuevasVariantes)
                        varianteInputAdapter.notifyDataSetChanged()
                        AppFeedback.makeText(ctx, "Matriz generada (${nuevasVariantes.size} variantes)", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.SUCCESS).show()
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private suspend fun cargarCategoriasYTemporadas(negocioId: Long) {
        try {
            suspend fun options(module: String): List<JsonObject> {
                val db = DajhoDatabase.getInstance(requireContext())
                val params = buildJsonObject {
                    put("p_negocio", negocioId)
                    put("p_modulo", module)
                }
                if (requireContext().hasInternetConnection()) {
                    try {
                        val res = SupabaseModule.client.postgrest.rpc("listar_gestion", params)
                        db.saveGestionItems(negocioId, module, res.data)
                        return res.decodeAs<JsonArray>().map { it.jsonObject }
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                    }
                }
                val localStr = db.getGestionItems(negocioId, module) ?: "[]"
                return ScreenArgs.json.parseToJsonElement(localStr).jsonArray.map { it.jsonObject }
            }
            categoriasList = options("categoria")
            temporadasList = options("temporada")

            if (isAdded) {
                val categoriasFashionDefault = listOf(
                    "Ropa de Mujer", "Ropa de Hombre", "Ropa Infantil",
                    "Calzado y Zapatos", "Pantalones y Jeans", "Camisetas y Blusas",
                    "Chaquetas y Abrigos", "Deportivo", "Accesorios"
                )
                val catNombres = listOf("Sin categoría") + (if (categoriasList.isEmpty()) categoriasFashionDefault else categoriasList.map { it.str("nombre") })
                val catAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, catNombres)
                actCategoriaProducto.setAdapter(catAdapter)
                actCategoriaProducto.setOnItemClickListener { _, _, position, _ ->
                    selectedCategoriaId = if (position == 0) null else categoriasList.getOrNull(position - 1)?.str("id")?.toLongOrNull()
                }

                val tempNombres = listOf("Sin temporada") + temporadasList.map { it.str("nombre") }
                val tempAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, tempNombres)
                actTemporadaProducto.setAdapter(tempAdapter)
                actTemporadaProducto.setOnItemClickListener { _, _, position, _ ->
                    selectedTemporadaId = if (position == 0) null else temporadasList.getOrNull(position - 1)?.str("id")?.toLongOrNull()
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.e("NuevoProducto", "Error al cargar listas: ${e.message}")
        }
    }

    private suspend fun getNegocioId(): Long? = BusinessSession.current()?.negocio_id

    private fun crearProductoYVariantes() {
        val nombre = etNombreProducto.text.toString().trim()
        val marca = etMarcaProducto.text.toString().trim()

        if (nombre.isEmpty()) {
            AppFeedback.makeText(requireContext(), "Por favor ingresa el nombre del producto", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
            return
        }

        val skus = mutableSetOf<String>()
        val variantesAInsertar = mutableListOf<VarianteInsertDto>()

        for ((index, v) in listaVariantesInput.withIndex()) {
            val numero = index + 1
            var sku = v.sku.trim()
            val precioVentaTexto = v.precioVenta.trim()
            val precioCostoTexto = v.precioCosto.trim()
            val precioMinimoTexto = v.precioMinimo.trim()
            val stockTexto = v.stock.trim()
            val stockMinimoTexto = v.stockMinimo.trim()

            if (precioVentaTexto.isEmpty() || stockTexto.isEmpty()) {
                AppFeedback.makeText(requireContext(), "Completa los campos obligatorios de la Variante #$numero", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                return
            }

            if (sku.isEmpty()) {
                AppFeedback.makeText(requireContext(), "Ingresa el SKU de la Variante #$numero", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                return
            }

            if (!skus.add(sku.uppercase(Locale.ROOT))) {
                AppFeedback.makeText(requireContext(), "El SKU de la Variante #$numero está repetido", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                return
            }

            val precioVenta = precioVentaTexto.toDoubleOrNull()
            val precioCosto = if (precioCostoTexto.isEmpty()) null else precioCostoTexto.toDoubleOrNull()
            val precioMinimo = if (precioMinimoTexto.isEmpty()) null else precioMinimoTexto.toDoubleOrNull()
            val stock = stockTexto.toIntOrNull()
            val stockMinimo = if (stockMinimoTexto.isEmpty()) 0 else stockMinimoTexto.toIntOrNull()

            if (precioVenta == null || !precioVenta.isFinite() || precioVenta <= 0.0 ||
                precioCosto == null || !precioCosto.isFinite() || precioCosto <= 0.0 ||
                stock == null || stock < 0
            ) {
                AppFeedback.makeText(requireContext(), "Precios o stock inválidos en la Variante #$numero", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                return
            }

            if (precioVenta < precioCosto) {
                AppFeedback.makeText(requireContext(), "El precio de venta no puede ser menor al costo en la Variante #$numero", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                return
            }

            if (precioMinimo != null && (precioMinimo <= 0 || precioMinimo > precioVenta)) {
                AppFeedback.makeText(requireContext(), "El precio mínimo debe ser mayor a 0 y menor o igual al precio de venta en la Variante #$numero", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                return
            }

            variantesAInsertar.add(
                VarianteInsertDto(
                    sku = sku,
                    talla = v.talla.trim().takeIf { it.isNotEmpty() },
                    color = v.color.trim().takeIf { it.isNotEmpty() },
                    precio_costo = precioCosto,
                    precio_venta = precioVenta,
                    precio_minimo = precioMinimo,
                    stock_actual = stock,
                    stock_minimo = stockMinimo
                )
            )
        }

        btnCrearProducto.isEnabled = false

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val negocioId = userNegocioId ?: getNegocioId()
                if (negocioId == null) {
                    AppFeedback.makeText(requireContext(), "No se pudo identificar tu negocio. Vuelve a Inicio y comprueba tu acceso.", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                    return@launch
                }

                val params = buildJsonObject {
                    put("p_negocio", negocioId)
                    put("p_nombre", nombre)
                    put("p_marca", marca.takeIf { it.isNotEmpty() })
                    put("p_categoria", selectedCategoriaId)
                    put("p_temporada", selectedTemporadaId)
                    put("p_variantes", buildJsonArray {
                        variantesAInsertar.forEach { variante ->
                            add(buildJsonObject {
                                put("sku", variante.sku)
                                put("talla", variante.talla)
                                put("color", variante.color)
                                put("precio_costo", variante.precio_costo)
                                put("precio_venta", variante.precio_venta)
                                put("precio_minimo", variante.precio_minimo)
                                put("stock_actual", variante.stock_actual)
                                put("stock_minimo", variante.stock_minimo)
                            })
                        }
                    })
                }

                require(BusinessSession.selectedId==negocioId && BusinessSession.branchFor(negocioId)==branch && SyncManager.ownerFor(negocioId)==owner) {"La sesión, negocio o sucursal cambiaron"}
                val reqId = requestId
                val rpcPayload = buildJsonObject {
                    put("p_negocio", negocioId)
                    put("p_solicitud", reqId)
                    put("p_datos", params)
                    put("_sucursal",branch)
                    put("_ficha",ScreenArgs.json.encodeToJsonElement(contentEditor?.value ?: contentDraft))
                }

                SyncManager.enqueueAndTrySync(requireContext(), negocioId, "crear_producto_offline", rpcPayload, reqId)

                AppFeedback.makeText(requireContext(), getString(R.string.sync_product_saved), AppFeedback.LENGTH_SHORT, AppFeedback.Kind.PENDING).show()
                parentFragmentManager.setFragmentResult(
                    "request_inventario_actualizado",
                    bundleOf("actualizado" to true)
                )
                dismiss()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.e("NuevoProducto", "Error al crear producto" + ": " + e.userMessage())
                AppFeedback.makeText(requireContext(), e.userMessage("guardar el producto"), AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
            } finally {
                btnCrearProducto.isEnabled = true
            }
        }
    }

    override fun onCreateDialog(state:Bundle?):Dialog=(super.onCreateDialog(state) as BottomSheetDialog).also {expandRetailDialog(it)}
}
