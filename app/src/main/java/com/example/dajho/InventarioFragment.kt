package com.example.dajho

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.drop
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle

class InventarioFragment : Fragment() {

    private lateinit var etSearch: TextInputEditText
    private lateinit var rvInventario: RecyclerView
    private lateinit var fabAgregarProducto: FloatingActionButton
    private lateinit var productoGrupoAdapter: ProductoGrupoAdapter

    private lateinit var tvSummaryTotalProds: TextView
    private lateinit var tvSummaryTotalUnits: TextView
    private lateinit var tvSummaryLowStock: TextView
    private lateinit var tvSummaryOutStock: TextView

    private var inventarioCargado = false
    private var todasLasVariantes = listOf<VarianteDto>()
    private var todosLosGrupos = listOf<ProductoGrupoItem>()
    private var filtroActual: String = "TODOS"
    private var isGridView: Boolean = false

    private var searchJob: Job? = null
    private var cargaInventarioJob: Job? = null
    private var userNegocioId: Long? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return retailBranchRoot(inflater.inflate(R.layout.fragment_inventario, container, false))
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        etSearch = view.findViewById(R.id.etSearch)
        rvInventario = view.findViewById(R.id.rvInventario)
        fabAgregarProducto = view.findViewById(R.id.fabAgregarProducto)

        tvSummaryTotalProds = view.findViewById(R.id.tvSummaryTotalProds)
        tvSummaryTotalUnits = view.findViewById(R.id.tvSummaryTotalUnits)
        tvSummaryLowStock = view.findViewById(R.id.tvSummaryLowStock)
        tvSummaryOutStock = view.findViewById(R.id.tvSummaryOutStock)

        fun actualizarAccionesAdministrativas() {
            fabAgregarProducto.visibility =
                if ((activity as? HomeActivity)?.esPropietario() == true) View.VISIBLE else View.GONE
        }

        actualizarAccionesAdministrativas()
        parentFragmentManager.setFragmentResultListener(
            HomeActivity.RESULTADO_ROL,
            viewLifecycleOwner
        ) { _, _ ->
            actualizarAccionesAdministrativas()
        }

        fabAgregarProducto.setOnClickListener {
            if ((activity as? HomeActivity)?.esPropietario() == true) {
                NuevoProductoBottomSheet()
                    .show(childFragmentManager, "NuevoProductoBottomSheet")
            }
        }

        view.findViewById<View>(R.id.btnScanQr)?.setOnClickListener {
            (activity as? HomeActivity)?.replaceFragment(ProductQrFragment())
        }

        val btnToggleViewMode = view.findViewById<MaterialButton>(R.id.btnToggleViewMode)
        btnToggleViewMode?.setOnClickListener {
            isGridView = !isGridView
            btnToggleViewMode.setIconResource(if (isGridView) R.drawable.ic_list else R.drawable.ic_grid)
            configurarLayoutManager()
            view.findViewById<SkeletonLoadingView>(R.id.progressCargaLista).shape = if (isGridView) SkeletonLoadingView.Shape.PRODUCT_GRID else SkeletonLoadingView.Shape.PRODUCT_LIST
            aplicarFiltroInventario()
        }

        configurarLayoutManager()

        // Escuchar cuando un producto sea editado o creado para recargar el inventario
        childFragmentManager.setFragmentResultListener("request_inventario_actualizado", viewLifecycleOwner) { _, _ ->
            cargarInventario(forceRefresh = true)
        }

        productoGrupoAdapter = ProductoGrupoAdapter { grupo ->
            val primerVariante = grupo.variantes.firstOrNull() ?: return@ProductoGrupoAdapter
            if ((activity as? HomeActivity)?.esPropietario() == true) {
                if (grupo.variantes.size == 1) {
                    abrirEditorVariante(primerVariante)
                } else {
                    seleccionarVarianteParaEditar(grupo)
                }
            } else {
                BusinessSession.selectedId?.let {
                    ProductContentSheet.create(it, primerVariante, true).show(childFragmentManager, "product_view")
                }
            }
        }

        rvInventario.adapter = productoGrupoAdapter
        view.findViewById<View>(R.id.btnReintentarCarga).setOnClickListener {
            cargarInventario(forceRefresh = true)
        }

        configurarChipsFiltros(view)

        parentFragmentManager.setFragmentResultListener(HomeActivity.RESULTADO_CONEXION, viewLifecycleOwner) { _, _ -> cargarInventario() }
        cargarInventario()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                SyncManager.changes.drop(1).collect { cargarInventario() }
            }
        }
        bindRetailBranch(view) {
            todasLasVariantes = emptyList()
            todosLosGrupos = emptyList()
            inventarioCargado = false
            productoGrupoAdapter.updateList(emptyList(), isGridView)
            actualizarMetricasResumen()
            cargarInventario(true)
        }

        // Filtrado en tiempo real
        etSearch.doAfterTextChanged {
            searchJob?.cancel()
            searchJob = viewLifecycleOwner.lifecycleScope.launch {
                delay(200)
                aplicarFiltroInventario()
            }
        }
    }

    private fun configurarLayoutManager() {
        if (isGridView) {
            rvInventario.layoutManager = GridLayoutManager(requireContext(), 2)
        } else {
            rvInventario.layoutManager = LinearLayoutManager(requireContext())
        }
    }

    private fun seleccionarVarianteParaEditar(grupo: ProductoGrupoItem) {
        val context = requireContext()
        lateinit var dialog: androidx.appcompat.app.AlertDialog
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 0, 20, 0)
        }
        val variants = grupo.variantes

        if (variants.any { !it.talla.isNullOrBlank() && !it.color.isNullOrBlank() }) {
            content.addView(TextView(context).apply {
                text = "Matriz de talla y color. Toca una celda para editar esa variante."
                setPadding(0, 12, 0, 8)
            })
            content.addView(TallaColorMatrixView(context).apply {
                renderMatrix(variants) { variante ->
                    dialog.dismiss()
                    abrirEditorVariante(variante)
                }
            })
        }

        content.addView(TextView(context).apply {
            text = "Todas las variantes"
            setPadding(0, 16, 0, 8)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })

        variants.forEach { variante ->
            val opciones = listOfNotNull(variante.talla, variante.color)
                .filter(String::isNotBlank)
                .joinToString(" / ")
                .ifBlank { "Sin talla ni color" }
            val sku = variante.sku?.takeIf(String::isNotBlank)?.let { " · SKU $it" }.orEmpty()
            content.addView(MaterialButton(context).apply {
                text = "$opciones$sku · Stock: ${variante.stock_actual ?: 0}"
                isAllCaps = false
                setOnClickListener {
                    dialog.dismiss()
                    abrirEditorVariante(variante)
                }
            })
        }

        val scrollView = ScrollView(context).apply { addView(content) }
        dialog = MaterialAlertDialogBuilder(context)
            .setTitle(grupo.nombre)
            .setView(scrollView)
            .setNegativeButton("Cerrar", null)
            .create()
        dialog.show()
    }

    private fun abrirEditorVariante(variante: VarianteDto) {
        EditarProductoBottomSheet(variante)
            .show(childFragmentManager, "EditarProductoBottomSheet")
    }

    private fun configurarChipsFiltros(view: View) {
        val chipTodos = view.findViewById<MaterialButton>(R.id.chipFiltroTodos)
        val chipRopa = view.findViewById<MaterialButton>(R.id.chipFiltroRopa)
        val chipCalzado = view.findViewById<MaterialButton>(R.id.chipFiltroCalzado)
        val chipStockBajo = view.findViewById<MaterialButton>(R.id.chipFiltroStockBajo)
        val chipAgotados = view.findViewById<MaterialButton>(R.id.chipFiltroAgotados)

        fun resetChipStyles() {
            listOf(chipTodos, chipRopa, chipCalzado, chipStockBajo, chipAgotados).forEach { chip ->
                chip?.strokeColor = androidx.core.content.ContextCompat.getColorStateList(requireContext(), R.color.outline)
                chip?.backgroundTintList = androidx.core.content.ContextCompat.getColorStateList(requireContext(), R.color.surface)
                chip?.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.on_surface))
            }
        }

        fun selectChip(selectedChip: MaterialButton?, filtro: String) {
            resetChipStyles()
            filtroActual = filtro
            selectedChip?.backgroundTintList = androidx.core.content.ContextCompat.getColorStateList(requireContext(), R.color.primary_container)
            selectedChip?.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.on_primary_container))
            aplicarFiltroInventario()
        }

        selectChip(chipTodos, "TODOS")

        chipTodos?.setOnClickListener { selectChip(chipTodos, "TODOS") }
        chipRopa?.setOnClickListener { selectChip(chipRopa, "ROPA") }
        chipCalzado?.setOnClickListener { selectChip(chipCalzado, "CALZADO") }
        chipStockBajo?.setOnClickListener { selectChip(chipStockBajo, "STOCK_BAJO") }
        chipAgotados?.setOnClickListener { selectChip(chipAgotados, "AGOTADOS") }

        val cardProds = view.findViewById<View>(R.id.tvSummaryTotalProds)?.parent as? View
        val cardUnits = view.findViewById<View>(R.id.tvSummaryTotalUnits)?.parent as? View
        val cardLowStock = view.findViewById<View>(R.id.tvSummaryLowStock)?.parent as? View
        val cardOutStock = view.findViewById<View>(R.id.tvSummaryOutStock)?.parent as? View

        cardProds?.setOnClickListener { selectChip(chipTodos, "TODOS") }
        cardUnits?.setOnClickListener { selectChip(chipTodos, "TODOS") }
        cardLowStock?.setOnClickListener { selectChip(chipStockBajo, "STOCK_BAJO") }
        cardOutStock?.setOnClickListener { selectChip(chipAgotados, "AGOTADOS") }
    }

    private suspend fun getNegocioId(): Long? = BusinessSession.current()?.negocio_id

    private fun cargarInventario(forceRefresh: Boolean = false) {
        cargaInventarioJob?.cancel()
        cargaInventarioJob = viewLifecycleOwner.lifecycleScope.launch {
            val ctx = requireContext().applicationContext
            val skeleton = view?.findViewById<SkeletonLoadingView>(R.id.progressCargaLista)
            view?.findViewById<View>(R.id.btnReintentarCarga)?.visibility = View.GONE
            try {
                val negocioId = getNegocioId() ?: error("Selecciona un negocio para consultar el inventario")
                userNegocioId = negocioId
                val scope = CatalogRepository.scope(ctx, negocioId)
                val startedAt = android.os.SystemClock.elapsedRealtime()
                var first = true
                CatalogRepository.observe(ctx, scope).collect { state ->
                    if (!scope.isCurrent()) return@collect
                    skeleton?.shape = if (isGridView) SkeletonLoadingView.Shape.PRODUCT_GRID else SkeletonLoadingView.Shape.PRODUCT_LIST
                    skeleton?.visibility = if (state.initialLoading) View.VISIBLE else View.GONE
                    state.value?.let { variantes ->
                        if (!inventarioCargado || todasLasVariantes != variantes) {
                            todasLasVariantes = variantes
                            todosLosGrupos = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                ProductoGrupoItem.agrupar(variantes)
                            }
                        }
                        inventarioCargado = true
                        actualizarMetricasResumen()
                        aplicarFiltroInventario()
                        if (first) {
                            Log.d("InventoryLoad", "Primer catálogo: " + (android.os.SystemClock.elapsedRealtime() - startedAt) + " ms; actualización=" + state.refreshing)
                            first = false
                        }
                    }
                    view?.findViewById<TextView>(R.id.inventoryLoadingStatus)?.apply {
                        text = state.statusText()
                        visibility = if (text.isNotEmpty()) View.VISIBLE else View.GONE
                    }
                    if (state.value == null) {
                        view?.findViewById<TextView>(R.id.tvEstadoVacio)?.apply {
                            text = state.statusText()
                            visibility = if (state.initialLoading) View.GONE else View.VISIBLE
                        }
                    }
                    view?.findViewById<View>(R.id.btnReintentarCarga)?.visibility =
                        if (state.error != null || (state.offline && state.value == null)) View.VISIBLE else View.GONE
                }
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                Log.e("InventarioFragment", "Error al cargar inventario: " + e.userMessage())
                view?.findViewById<TextView>(R.id.inventoryLoadingStatus)?.apply { text=e.userMessage();visibility=View.VISIBLE }
                view?.findViewById<View>(R.id.btnReintentarCarga)?.visibility=View.VISIBLE
            } finally {
                skeleton?.visibility = View.GONE
            }
        }
    }

    private fun actualizarMetricasResumen() {
        val totalProds = todosLosGrupos.size
        val totalUnidades = todosLosGrupos.sumOf { it.totalStock }
        val bajoStockCount = todosLosGrupos.count { it.stockStatus == RetailStockStatus.LOW }
        val agotadosCount = todosLosGrupos.count { it.stockStatus == RetailStockStatus.OUT }

        tvSummaryTotalProds.text = totalProds.toString()
        tvSummaryTotalUnits.text = totalUnidades.toString()
        tvSummaryLowStock.text = bajoStockCount.toString()
        tvSummaryOutStock.text = agotadosCount.toString()
    }

    private fun aplicarFiltroInventario() {
        val query = etSearch.text.toString().trim().lowercase()

        val filtrados = todosLosGrupos.filter { grupo ->
            val coincideTexto = query.isEmpty() ||
                grupo.nombre.lowercase().contains(query) ||
                grupo.marca.orEmpty().lowercase().contains(query) ||
                grupo.variantes.any { v ->
                    v.sku.orEmpty().lowercase().contains(query) ||
                    v.codigo_barras.orEmpty().lowercase().contains(query) ||
                    v.talla.orEmpty().lowercase().contains(query) ||
                    v.color.orEmpty().lowercase().contains(query)
                }

            val coincideTipo = when (filtroActual) {
                "ROPA" -> ClothingFootwearHelper.isApparel(grupo.categoriaNombre, grupo.nombre, grupo.variantes)
                "CALZADO" -> ClothingFootwearHelper.isFootwear(grupo.categoriaNombre, grupo.nombre, grupo.variantes)
                "STOCK_BAJO" -> grupo.stockStatus == RetailStockStatus.LOW
                "AGOTADOS" -> grupo.stockStatus == RetailStockStatus.OUT
                else -> true
            }

            coincideTexto && coincideTipo
        }

        productoGrupoAdapter.updateList(filtrados, isGridView)
        view?.findViewById<TextView>(R.id.tvEstadoVacio)?.apply {
            text = if (query.isEmpty() && filtroActual == "TODOS") {
                "No hay productos registrados en el inventario. Presiona (+) para agregar un producto."
            } else {
                "No se encontraron productos que coincidan con la búsqueda o filtro seleccionado."
            }
            visibility = if (inventarioCargado && filtrados.isEmpty()) View.VISIBLE else View.GONE
        }
    }
}
