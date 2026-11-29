package com.example.dajho

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*
import java.util.Locale

/** Business management screens share navigation and forms, while server RPCs enforce each operation. */
class ManagementFragment : Fragment() {
    companion object {
        fun newInstance(module: String) = ManagementFragment().apply {
            arguments = Bundle().apply { putString("module", module) }
        }
    }
    private val module get() = requireArguments().getString("module")!!
    private lateinit var content: LinearLayout
    private var business = 0L
    private var offset = 0
    private var loading = false
    private var rows = mutableListOf<JsonObject>()
    private var directoryQuery=""
    override fun onCreate(state:Bundle?) {super.onCreate(state);directoryQuery=state?.getString("directory_query").orEmpty()}
    override fun onSaveInstanceState(out:Bundle) {super.onSaveInstanceState(out);out.putString("directory_query",directoryQuery)}
    private suspend fun directoryRows():JsonArray {
        val db=DajhoDatabase.getInstance(requireContext())
        if(requireContext().hasInternetConnection()) {
            try {
                val all=mutableListOf<JsonElement>()
                do {
                    val page=SupabaseModule.client.postgrest.rpc("listar_gestion",buildJsonObject {put("p_negocio",business);put("p_modulo",module);put("p_offset",all.size)}).decodeAs<JsonArray>()
                    all.addAll(page)
                } while(page.size==200)
                return JsonArray(all).also {db.saveGestionItems(business,module,it.toString())}
            } catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;if(db.getGestionItems(business,module)==null) throw e}
        }
        return db.getGestionItems(business,module)?.let {ScreenArgs.json.parseToJsonElement(it).jsonArray} ?: JsonArray(emptyList())
    }
    private val titles = mapOf(
        "cliente" to "Clientes", "proveedor" to "Proveedores", "categoria" to "Categorías",
        "temporada" to "Temporadas", "compra" to "Compras", "caja" to "Caja", "ventas" to "Historial de ventas",
        "movimiento_inventario" to "Movimientos de inventario", "planes" to "Planes y pagos",
        "acceso_soporte" to "Acceso de soporte", "catalogo" to "Catálogo",
        "reportes" to "Reportes y Rentabilidad", "sucursales" to "Sucursales del negocio"
    )

    private val moduleIcons = mapOf(
        "caja" to Pair(R.drawable.ic_balance, "#DCFCE7"),
        "cliente" to Pair(R.drawable.ic_clients, "#DBEAFE"),
        "proveedor" to Pair(R.drawable.ic_providers, "#E0E7FF"),
        "categoria" to Pair(R.drawable.ic_catalog, "#F3E8FF"),
        "temporada" to Pair(R.drawable.ic_inventory, "#FCE7F3"),
        "compra" to Pair(R.drawable.ic_cart, "#D1FAE5"),
        "ventas" to Pair(R.drawable.ic_sale, "#DCFCE7"),
        "movimiento_inventario" to Pair(R.drawable.ic_inventory, "#E0E7FF"),
        "planes" to Pair(R.drawable.ic_shopping_bag, "#FEF3C7"),
        "acceso_soporte" to Pair(R.drawable.ic_privacy, "#FEF3C7"),
        "catalogo" to Pair(R.drawable.ic_catalog, "#FEF3C7"),
        "reportes" to Pair(R.drawable.ic_catalog, "#FEF3C7"),
        "sucursales" to Pair(R.drawable.ic_home, "#E0E7FF")
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        content = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp, 16.dp, 16.dp, 32.dp)
        }
        return ScrollView(requireContext()).apply {
            isFillViewport = true
            setBackgroundColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.bg_app))
            addView(content)
        }
    }

    override fun onViewCreated(view: View, state: Bundle?) {
        parentFragmentManager.setFragmentResultListener(HomeActivity.RESULTADO_CONEXION, viewLifecycleOwner) { _, _ -> load() }
        load()
    }

    private val Int.dp: Int get() = (this * resources.displayMetrics.density).toInt()

    private fun load(more: Boolean = false, refresh: Boolean = false) {
        if (loading) return
        loading = true
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                business = BusinessSession.requireId()
                if(module in setOf("cotizaciones","pedidos")) {
                    (activity as? HomeActivity)?.replaceFragment(CommercialDocumentsFragment.create(if(module=="cotizaciones") "cotizacion" else "pedido"));return@launch
                }
                if(module=="movimiento_inventario") {(activity as? HomeActivity)?.replaceFragment(StockMovementsFragment());return@launch}
                if(module=="avisos") {(activity as? HomeActivity)?.replaceFragment(RetailNotificationsFragment());return@launch}
                if(module=="traslados") {(activity as? HomeActivity)?.replaceFragment(StockTransfersFragment());return@launch}
                if(module=="cuentas_pagar") {(activity as? HomeActivity)?.replaceFragment(DeudasOverviewFragment().apply {arguments=Bundle().apply {putBoolean("payables",true)}});return@launch}
                if(module=="inventario_avanzado") {(activity as? HomeActivity)?.replaceFragment(InventoryOperationsFragment());return@launch}
                if (module == "sincronizacion") {
                    (activity as? HomeActivity)?.replaceFragment(SyncConflictsFragment())
                    return@launch
                }
                if (module == "reportes") {
                    val businessName = (activity as? HomeActivity)?.findViewById<TextView>(R.id.tvBusinessName)?.text?.toString()?.replace(" ▾", "")?.trim() ?: "DAJHO"
                    (activity as? HomeActivity)?.replaceFragment(ReportesFragment(business, businessName))
                    return@launch
                }
                if (module == "sucursales") {
                    SucursalesBottomSheet(business, owner()).show(childFragmentManager, "SucursalesBottomSheet")
                    return@launch
                }
                if (module == "catalogo") {
                    val variants = CatalogRepository.load(business, context = requireContext()).filter { it.producto?.visible_catalogo != false }
                    val grupos = ProductoGrupoItem.agrupar(variants)
                    content.removeAllViews()
                    renderHeaderCard("Catálogo Virtual", "Muestra tus productos y comparte con tus clientes") {
                        addHeaderButton("Ver pedidos", R.drawable.ic_cart) { (activity as? HomeActivity)?.replaceFragment(CommercialDocumentsFragment.create("pedido")) }
                        addHeaderButton("Crear cotización", R.drawable.ic_catalog) { (activity as? HomeActivity)?.replaceFragment(CommercialDocumentsFragment.create("cotizacion")) }
                        addHeaderButton("Exportar catálogo (.xlsx)", R.drawable.ic_catalog, isPrimary = true) {
                            val businessName = (activity as? HomeActivity)?.findViewById<TextView>(R.id.tvBusinessName)?.text?.toString()?.replace(" ▾", "")?.trim() ?: "DAJHO"
                            val excelFile = ExcelReportExporter.generateCatalogReportXlsx(requireContext(), businessName, variants)
                            ExcelReportExporter.shareXlsxReport(requireContext(), excelFile, "Catálogo $businessName")
                        }
                        addHeaderButton("Imprimir catálogo", R.drawable.ic_printer) {
                            val lines = variants.map { "${it.producto?.nombre} · ${it.talla.orEmpty()} ${it.color.orEmpty()} · $${it.precio_venta}" }
                            ReceiptPrinter.print(requireActivity(), "Catálogo", lines.joinToString("\n"))
                        }
                        addHeaderButton("Compartir WhatsApp", R.drawable.ic_share) {
                            val businessName = (activity as? HomeActivity)?.findViewById<TextView>(R.id.tvBusinessName)?.text?.toString()?.replace(" ▾", "")?.trim() ?: "DAJHO"
                            val msg = buildString {
                                append("*Catálogo de ").append(businessName).append("*\n\n")
                                grupos.forEach { g ->
                                    append(ClothingFootwearHelper.formatearCatalogoPrenda(g.nombre, g.marca, g.variantes)).append("\n---\n")
                                }
                            }
                            WhatsappHelper.send(requireContext(), null, msg)
                        }
                    }
                    if (grupos.isEmpty()) {
                        renderEmptyState("Sin productos en el catálogo", "Registra productos en el inventario para visualizarlos aquí.")
                    } else {
                        grupos.forEach { grupo -> renderCatalogGroupCard(grupo) }
                    }
                    return@launch
                }

                if (module in setOf("cliente","proveedor")) {
                    val ctx=requireContext().applicationContext
                    val requestedBusiness=business
                    val account=SyncManager.ownerFor(business)
                    val db=DajhoDatabase.getInstance(ctx)
                    cacheFirstLoad(
                        local={
                            (db.retailCache(account,requestedBusiness,"directory:$module")
                                ?: db.getGestionItems(requestedBusiness,module))
                                ?.let { ScreenArgs.json.parseToJsonElement(it).jsonArray }
                        },
                        online={ ctx.hasInternetConnection() },
                        remote={
                            val result=directoryRows()
                            require(SyncManager.ownerFor(requestedBusiness)==account) { "La cuenta cambió" }
                            db.saveRetailCache(account,requestedBusiness,"directory:$module",result.toString())
                            result
                        }
                    ).collect { snapshot ->
                        if (BusinessSession.selectedId!=requestedBusiness || BusinessSession.localUserId!=account) return@collect
                        snapshot.value?.let { values -> rows.clear();rows.addAll(values.map { it.jsonObject }) }
                        renderDirectory(snapshot.value != null || !snapshot.refreshing)
                        content.loadingStatus(snapshot.statusText())
                        if(snapshot.initialLoading) content.initialSkeleton(SkeletonLoadingView.Shape.CONTACTS)
                        if(snapshot.value==null && !snapshot.refreshing)
                            content.addView(retailButton("Reintentar") { load() })
                    }
                    return@launch
                }

                if (!more) { offset = 0; rows.clear() }
                val directory=module in setOf("cliente","proveedor")
                val value = if(directory) directoryRows() else rpc("listar_gestion", buildJsonObject { put("p_modulo", module); put("p_offset", offset) }).decodeAs<JsonElement>()
                content.removeAllViews()

                if (module == "planes") { renderPlan(value.jsonObject); return@launch }

                val page = value.jsonArray.map { it.jsonObject }
                rows.addAll(page); offset += value.jsonArray.size

                val moduleTitle = titles[module] ?: module
                renderHeaderCard(moduleTitle, "Gestión y administración del módulo") {
                    if(module in setOf("cliente","proveedor")) addHeaderButton("Buscar: ${directoryQuery.ifBlank {"todos"}}",R.drawable.ic_search) {
                        showForm("Buscar en ${titles[module]?.lowercase()}",listOf(FormField("Nombre, teléfono o identificación",directoryQuery))) {values ->directoryQuery=values[0];load()}
                    }
                    addHeaderButton("Inicio", R.drawable.ic_home) {
                        (activity as? HomeActivity)?.replaceFragment(HomeFragment())
                    }

                    if (module in listOf("cliente", "proveedor", "categoria", "temporada") && (module == "cliente" || owner())) {
                        addHeaderButton("Agregar ${titles[module]?.lowercase()}", R.drawable.ic_plus, isPrimary = true) {
                            catalogForm()
                        }
                    }
                    if (module == "compra" && owner()) {
                        addHeaderButton("Registrar compra", R.drawable.ic_plus, isPrimary = true) { purchaseForm() }
                    }
                    if (module == "caja") {
                        val open = rows.firstOrNull { it.str("estado") == "abierta" }
                        if (open == null) {
                            addHeaderButton("Abrir caja", R.drawable.ic_balance, isPrimary = true) { cashForm(false) }
                        } else {
                            addHeaderButton("Cerrar caja #${open.str("id")}", R.drawable.ic_check, isPrimary = true) { cashForm(true) }
                        }
                    }
                }

                val visibleRows=rows.filter {row ->directoryQuery.isBlank() || module !in setOf("cliente","proveedor") || listOf("nombre","telefono","cedula","identificacion").any {row.str(it).contains(directoryQuery,true)}}
                if (visibleRows.isEmpty()) {
                    renderEmptyState("No hay coincidencias", "Agrega registros o cambia tu búsqueda.")
                } else {
                    visibleRows.forEach {row ->renderRow(row)}
                }

                if (!directory && page.size == 200) {
                    content.addView(MaterialButton(requireContext()).apply {
                        text = "CARGAR MÁS REGISTROS"
                        backgroundTintList = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_action))
                        setOnClickListener { load(true) }
                    })
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                content.removeAllViews()
                val moduleTitle = titles[module] ?: module
                renderHeaderCard(moduleTitle, "Gestión y administración del módulo") {
                    if(module in setOf("cliente","proveedor")) addHeaderButton("Buscar: ${directoryQuery.ifBlank {"todos"}}",R.drawable.ic_search) {
                        showForm("Buscar en ${titles[module]?.lowercase()}",listOf(FormField("Nombre, teléfono o identificación",directoryQuery))) {values ->directoryQuery=values[0];load()}
                    }
                    addHeaderButton("Inicio", R.drawable.ic_home) {
                        (activity as? HomeActivity)?.replaceFragment(HomeFragment())
                    }
                }
                val visibleRows=rows.filter {row ->directoryQuery.isBlank() || module !in setOf("cliente","proveedor") || listOf("nombre","telefono","cedula","identificacion").any {row.str(it).contains(directoryQuery,true)}}
                if (visibleRows.isEmpty()) {
                    renderEmptyState("No hay coincidencias", "Agrega registros o cambia tu búsqueda.")
                } else {
                    visibleRows.forEach {row ->renderRow(row)}
                }
            } finally { loading = false }
        }
    }

    private fun renderDirectory(loaded: Boolean) {
        content.removeAllViews()
        renderHeaderCard(titles[module] ?: module,"Gestión de contactos") {
            addHeaderButton("Buscar: ${directoryQuery.ifBlank {"todos"}}",R.drawable.ic_search) {
                showForm("Buscar en ${titles[module]?.lowercase()}",listOf(FormField("Nombre, teléfono o identificación",directoryQuery))) {
                    directoryQuery=it[0];load()
                }
            }
            addHeaderButton("Inicio",R.drawable.ic_home) { (activity as? HomeActivity)?.replaceFragment(HomeFragment()) }
            if (module=="cliente" || owner())
                addHeaderButton("Agregar ${titles[module]?.lowercase()}",R.drawable.ic_plus,isPrimary=true) { catalogForm() }
        }
        val visible=rows.filter { row -> directoryQuery.isBlank() ||
            listOf("nombre","telefono","cedula","identificacion").any { row.str(it).contains(directoryQuery,true) } }
        if (visible.isEmpty()) {
            if(loaded) renderEmptyState(if(directoryQuery.isBlank()) "Todavía no hay registros" else "No hay coincidencias",if(directoryQuery.isBlank()) "Agrega un contacto para comenzar." else "Cambia tu búsqueda.")
        } else visible.forEach(::renderRow)
    }

    private fun owner() = (activity as? HomeActivity)?.esPropietario() == true

    private suspend fun rpc(name: String, data: JsonObject): io.github.jan.supabase.postgrest.result.PostgrestResult {
        val db = DajhoDatabase.getInstance(requireContext())
        val params = buildJsonObject {
            put("p_negocio", business)
            data.forEach { (key, value) -> put(key, value) }
        }

        if (name == "listar_gestion") {
            val modulo = data["p_modulo"]?.jsonPrimitive?.content ?: ""
            if (requireContext().hasInternetConnection()) {
                try {
                    val res = SupabaseModule.client.postgrest.rpc(name, params)
                    db.saveGestionItems(business, modulo, res.data)
                    return res
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    val localStr = db.getGestionItems(business, modulo)
                    if (localStr != null) {
                        return io.github.jan.supabase.postgrest.result.PostgrestResult(
                            data = localStr,
                            headers = io.ktor.http.Headers.Empty,
                            postgrest = SupabaseModule.client.postgrest
                        )
                    }
                    throw e
                }
            } else {
                val localStr = db.getGestionItems(business, modulo) ?: "[]"
                return io.github.jan.supabase.postgrest.result.PostgrestResult(
                    data = localStr,
                    headers = io.ktor.http.Headers.Empty,
                    postgrest = SupabaseModule.client.postgrest
                )
            }
        } else {
            if(name in setOf("guardar_catalogo","anular_venta")) {
                val request=java.util.UUID.randomUUID().toString()
                val payload=buildJsonObject {put("p_negocio",business);put("p_solicitud",request);put("p_operacion",name);put("p_datos",data)}
                SyncManager.enqueueAndTrySync(requireContext(),business,"gestion_idempotente",payload,request)
                AppFeedback.makeText(requireContext(),"Cambio guardado en el dispositivo. Sincronización automática.",AppFeedback.LENGTH_LONG,AppFeedback.Kind.PENDING).show()
                return io.github.jan.supabase.postgrest.result.PostgrestResult(data="{\"pendiente\":true}",headers=io.ktor.http.Headers.Empty,postgrest=SupabaseModule.client.postgrest)
            }
            require(requireContext().hasInternetConnection()) {"Conéctate para confirmar esta operación"}
            return SupabaseModule.client.postgrest.rpc(name,params)
        }
    }

    // --- RENDERIZADO DE CABECERA Y TARJETAS ---

    private fun renderHeaderCard(title: String, subtitle: String, buildActions: HeaderActionsBuilder.() -> Unit) {
        val card = MaterialCardView(requireContext()).apply {
            radius = 16.dp.toFloat()
            cardElevation = 2.dp.toFloat()
            setCardBackgroundColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.card_bg))
            strokeWidth = 1.dp
            strokeColor = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_outline)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 16.dp }
        }

        val layout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp, 16.dp, 16.dp, 16.dp)
        }

        val topRow = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val iconData = moduleIcons[module] ?: Pair(R.drawable.ic_settings, "#F5F7FA")
        val iconContainer = MaterialCardView(requireContext()).apply {
            radius = 22.dp.toFloat()
            cardElevation = 0f
            setCardBackgroundColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_product_bg))
            strokeWidth = 0
            layoutParams = LinearLayout.LayoutParams(44.dp, 44.dp)
            addView(ImageView(requireContext()).apply {
                setImageResource(iconData.first)
                setPadding(10.dp, 10.dp, 10.dp, 10.dp)
                setColorFilter(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
            })
        }

        val titleLayout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 12.dp
            }
            addView(TextView(requireContext()).apply {
                text = title
                textSize = 18f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
            })
            addView(TextView(requireContext()).apply {
                text = subtitle
                textSize = 14f
                setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
            })
        }

        topRow.addView(iconContainer)
        topRow.addView(titleLayout)
        layout.addView(topRow)

        val actionsLayout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 12.dp }
        }

        val scrollView = HorizontalScrollView(requireContext()).apply {
            isHorizontalScrollBarEnabled = false
            addView(actionsLayout)
        }

        val builder = HeaderActionsBuilder(actionsLayout)
        builder.buildActions()

        if (actionsLayout.childCount > 0) {
            layout.addView(scrollView)
        }

        card.addView(layout)
        content.addView(card)
    }

    inner class HeaderActionsBuilder(private val container: LinearLayout) {
        fun addHeaderButton(textLabel: String, iconRes: Int? = null, isPrimary: Boolean = false, action: () -> Unit) {
            val btn = MaterialButton(
                requireContext(),
                null,
                if (isPrimary) com.google.android.material.R.attr.materialButtonStyle else com.google.android.material.R.attr.materialButtonOutlinedStyle
            ).apply {
                text = textLabel
                textSize = 13f
                isAllCaps = false
                cornerRadius = 10.dp
                minHeight = 44.dp
                if (isPrimary) {
                    backgroundTintList = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.primary))
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.on_primary))
                    iconRes?.let {
                        setIconResource(it)
                        iconTint = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.on_primary))
                    }
                } else {
                    strokeColor = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.outline))
                    strokeWidth = 1.dp
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.on_surface))
                    iconRes?.let {
                        setIconResource(it)
                        iconTint = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.on_surface))
                    }
                }
                setOnClickListener { action() }
            }
            btn.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = 8.dp }
            container.addView(btn)
        }
    }

    private fun renderEmptyState(title: String, subtitle: String) {
        val card = MaterialCardView(requireContext()).apply {
            radius = 16.dp.toFloat()
            cardElevation = 0f
            setCardBackgroundColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.card_bg))
            strokeWidth = 1.dp
            strokeColor = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_outline)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 16.dp
                bottomMargin = 16.dp
            }
        }

        val layout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24.dp, 32.dp, 24.dp, 32.dp)

            addView(ImageView(requireContext()).apply {
                setImageResource(R.drawable.ic_search)
                setColorFilter(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
                layoutParams = LinearLayout.LayoutParams(48.dp, 48.dp).apply { bottomMargin = 12.dp }
            })

            addView(TextView(requireContext()).apply {
                text = title
                textSize = 16f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                gravity = Gravity.CENTER
            })

            addView(TextView(requireContext()).apply {
                text = subtitle
                textSize = 14f
                setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 4.dp }
            })
        }

        card.addView(layout)
        content.addView(card)
    }

    private fun createBadge(textVal: String, @androidx.annotation.ColorRes backgroundColor: Int, @androidx.annotation.ColorRes foreground: Int): TextView {
        return TextView(requireContext()).apply {
            text = textVal.uppercase()
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), foreground))
            setPadding(8.dp, 3.dp, 8.dp, 3.dp)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(androidx.core.content.ContextCompat.getColor(requireContext(), backgroundColor))
                cornerRadius = 6.dp.toFloat()
            }
        }
    }

    private fun createCardContainer(): Pair<MaterialCardView, LinearLayout> {
        val card = MaterialCardView(requireContext()).apply {
            radius = 12.dp.toFloat()
            cardElevation = 1.dp.toFloat()
            setCardBackgroundColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.card_bg))
            strokeWidth = 1.dp
            strokeColor = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_outline)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 10.dp }
        }
        val layout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14.dp, 12.dp, 14.dp, 12.dp)
        }
        card.addView(layout)
        return Pair(card, layout)
    }

    // --- RENDERIZADO POR FILA Y MÓDULO ---

    private fun renderRow(row: JsonObject) {
        when (module) {
            "cliente", "proveedor", "categoria", "temporada" -> {
                val (card, layout) = createCardContainer()
                val topRow = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }

                val titleTv = TextView(requireContext()).apply {
                    text = row.str("nombre").ifEmpty { "Sin nombre" }
                    textSize = 15f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                topRow.addView(titleTv)

                val contactInfo = listOf(row.str("telefono"), row.str("cedula"), row.str("identificacion"))
                    .filter { it.isNotBlank() }.joinToString(" · ")
                val dates = listOf(row.str("inicio"), row.str("fin"))
                    .filter { it.isNotBlank() }.joinToString(" a ")

                layout.addView(topRow)

                if (module == "cliente") {
                    val tel = row.str("telefono").takeIf { it.isNotBlank() }
                    val ced = listOf(row.str("cedula"), row.str("identificacion")).firstOrNull { it.isNotBlank() }

                    val labels = mutableListOf<String>()
                    if (tel != null) labels.add("Teléfono: $tel")
                    if (ced != null) labels.add("Cédula/RUC: $ced")

                    if (labels.isNotEmpty()) {
                        layout.addView(TextView(requireContext()).apply {
                            text = labels.joinToString("  ·  ")
                            textSize = 14f
                            setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { topMargin = 2.dp }
                        })
                    }
                } else if (contactInfo.isNotEmpty()) {
                    layout.addView(TextView(requireContext()).apply {
                        text = "Contacto: $contactInfo"
                        textSize = 14f
                        setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = 2.dp }
                    })
                }

                if (dates.isNotEmpty()) {
                    layout.addView(TextView(requireContext()).apply {
                        text = "Vigencia: $dates"
                        textSize = 14f
                        setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = 2.dp }
                    })
                }

                if (module == "cliente") {
                    val cId = row.str("id").toLongOrNull() ?: 0L
                    val cNombre = row.str("nombre").ifEmpty { "Cliente" }

                    card.setOnClickListener {
                        HistorialComprasClienteBottomSheet(business, cId, cNombre).show(childFragmentManager, "HistorialComprasClienteBottomSheet")
                    }

                    val btnRow = LinearLayout(requireContext()).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = 8.dp }
                    }

                    val btnEdit = MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                        text = "Editar"
                        textSize = 14f
                        setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                        strokeColor = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_outline))
                        cornerRadius = 8.dp
                        setIconResource(R.drawable.ic_edit)
                        iconTint = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                        setOnClickListener { catalogForm(row) }
                    }

                    val btnHistorial = MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                        text = "Ver Historial"
                        textSize = 14f
                        setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_accent))
                        strokeColor = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_outline))
                        cornerRadius = 8.dp
                        setIconResource(R.drawable.ic_cart)
                        iconTint = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_accent))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { marginStart = 8.dp }
                        setOnClickListener {
                            HistorialComprasClienteBottomSheet(business, cId, cNombre).show(childFragmentManager, "HistorialComprasClienteBottomSheet")
                        }
                    }

                    btnRow.addView(btnEdit)
                    btnRow.addView(btnHistorial)
                    layout.addView(btnRow)
                } else if (owner()) {
                    val btnEdit = MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                        text = "Editar"
                        textSize = 14f
                        setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                        strokeColor = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_outline))
                        cornerRadius = 8.dp
                        setIconResource(R.drawable.ic_edit)
                        iconTint = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = 8.dp }
                        setOnClickListener { catalogForm(row) }
                    }
                    layout.addView(btnEdit)
                }

                content.addView(card)
            }

            "caja" -> {
                val (card, layout) = createCardContainer()
                val estado = row.str("estado")
                val isOpen = estado == "abierta"

                val topRow = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }

                val titleTv = TextView(requireContext()).apply {
                    text = "Caja #${row.str("id")}"
                    textSize = 15f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }

                val badge = if (isOpen) {
                    createBadge("Abierta", R.color.feedback_success_bg, R.color.feedback_success_fg)
                } else {
                    createBadge("Cerrada", R.color.bg_app, R.color.text_secondary)
                }

                topRow.addView(titleTv)
                topRow.addView(badge)
                layout.addView(topRow)

                layout.addView(TextView(requireContext()).apply {
                    text = "Apertura: ${row.str("apertura")}"
                    textSize = 14f
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 4.dp }
                })

                val details = cashRegisterSummary(row)
                layout.addView(TextView(requireContext()).apply {
                    text = details
                    textSize = 14f
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 4.dp }
                })

                val dif = row.str("diferencia")
                if (dif.isNotEmpty() && dif != "0" && dif != "0.00") {
                    layout.addView(TextView(requireContext()).apply {
                        text = "Diferencia: $$dif"
                        textSize = 14f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.feedback_error_fg))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = 2.dp }
                    })
                }

                content.addView(card)
            }

            "compra" -> {
                val (card, layout) = createCardContainer()
                val compraId = row.str("id").toLongOrNull() ?: 0L
                val totalVal = row.str("total").toDoubleOrNull() ?: 0.0
                val fechaStr = row.str("fecha")
                val provId = row.str("proveedor_id").ifEmpty { row.str("proveedor") }
                val itemsJson = row["detalles"]?.toString() ?: row["items"]?.toString() ?: "[]"

                val provNombre = if (provId.isNotBlank()) "Proveedor #$provId" else "Proveedor no especificado"

                val topRow = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }

                topRow.addView(TextView(requireContext()).apply {
                    text = "Compra #$compraId"
                    textSize = 15f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })

                topRow.addView(TextView(requireContext()).apply {
                    text = "$${String.format(Locale.US, "%.2f", totalVal)}"
                    textSize = 16f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                })

                layout.addView(topRow)

                if (provId.isNotBlank()) {
                    layout.addView(TextView(requireContext()).apply {
                        text = "Proveedor: $provNombre"
                        textSize = 14f
                        setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = 4.dp }
                    })
                }

                layout.addView(TextView(requireContext()).apply {
                    text = "Fecha: $fechaStr  ·  Toca para ver detalle"
                    textSize = 14f
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 2.dp }
                })

                card.setOnClickListener {
                    DetalleCompraBottomSheet(compraId, provNombre, fechaStr, totalVal, itemsJson)
                        .show(childFragmentManager, "DetalleCompraBottomSheet")
                }

                content.addView(card)
            }

            "ventas" -> {
                val (card, layout) = createCardContainer()
                val estado = row.str("estado")
                val isCompletada = estado == "completada"

                val topRow = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }

                topRow.addView(TextView(requireContext()).apply {
                    text = "Venta #${row.str("id")}"
                    textSize = 15f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })

                val badge = if (isCompletada) {
                    createBadge("Completada", R.color.feedback_success_bg, R.color.feedback_success_fg)
                } else {
                    createBadge(estado.ifEmpty { "Anulada" }, R.color.feedback_error_bg, R.color.feedback_error_fg)
                }
                topRow.addView(badge)
                layout.addView(topRow)

                val bottomRow = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 4.dp }
                }

                bottomRow.addView(TextView(requireContext()).apply {
                    text = "Fecha de venta: ${row.str("fecha_dispositivo").take(10).ifBlank {row.str("registrada").take(10)}}"
                    textSize = 14f
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })

                bottomRow.addView(TextView(requireContext()).apply {
                    text = "$${row.str("total")}"
                    textSize = 16f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(if (isCompletada) androidx.core.content.ContextCompat.getColor(requireContext(), R.color.feedback_success_fg) else androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
                })

                layout.addView(bottomRow)

                row.str("nota_interna").takeIf {it.isNotBlank()}?.let {layout.addView(retailText("Nota interna: $it",14f))}
                row.str("sucursal_id").takeIf {it.isNotBlank()}?.let {layout.addView(retailText("Sucursal #$it",14f))}
                if (owner() && isCompletada) {
                    val btnAnular = MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                        text = "Anular Venta"
                        textSize = 14f
                        setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.feedback_error_fg))
                        strokeColor = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_outline))
                        cornerRadius = 8.dp
                        setIconResource(R.drawable.ic_trash)
                        iconTint = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.feedback_error_fg))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = 8.dp }
                        setOnClickListener {
                            showForm("Anular venta #${row.str("id")}", listOf(FormField("Motivo (mínimo 5 caracteres)")), { load() }) { values ->
                                require(values[0].length >= 5) { "Explica el motivo de anulación" }
                                rpc("anular_venta", buildJsonObject { put("p_venta", row["id"]!!); put("p_motivo", values[0]) })
                            }
                        }
                    }
                    layout.addView(btnAnular)
                }

                content.addView(card)
            }

            "movimiento_inventario" -> {
                val (card, layout) = createCardContainer()
                val tipo = row.str("tipo")

                val topRow = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }

                topRow.addView(TextView(requireContext()).apply {
                    text = "Tipo: $tipo"
                    textSize = 15f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })

                val badge = createBadge("Variante #${row.str("variante_id")}", R.color.feedback_info_bg, R.color.feedback_info_fg)
                topRow.addView(badge)
                layout.addView(topRow)

                val changeText = "Stock: ${row.str("stock_anterior")} → ${row.str("stock_nuevo")}"
                layout.addView(TextView(requireContext()).apply {
                    text = changeText
                    textSize = 14f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_accent))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 4.dp }
                })

                val motive = row.str("motivo")
                if (motive.isNotEmpty()) {
                    layout.addView(TextView(requireContext()).apply {
                        text = "Motivo: $motive"
                        textSize = 14f
                        setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = 2.dp }
                    })
                }

                layout.addView(TextView(requireContext()).apply {
                    text = row.str("fecha")
                    textSize = 14f
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 2.dp }
                })

                content.addView(card)
            }



            "acceso_soporte" -> {
                val (card, layout) = createCardContainer()
                val estado = row.str("estado")

                val topRow = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }

                topRow.addView(TextView(requireContext()).apply {
                    text = "Solicitud #${row.str("id")}"
                    textSize = 15f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })

                val badge = when (estado) {
                    "autorizado" -> createBadge(estado, R.color.feedback_info_bg, R.color.feedback_info_fg)
                    "solicitado" -> createBadge(estado, R.color.sale_product_bg, R.color.sale_accent)
                    else -> createBadge(estado, R.color.bg_app, R.color.text_secondary)
                }
                topRow.addView(badge)
                layout.addView(topRow)

                val motivo = row.str("motivo")
                if (motivo.isNotEmpty()) {
                    layout.addView(TextView(requireContext()).apply {
                        text = "Motivo: $motivo"
                        textSize = 14f
                        setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = 4.dp }
                    })
                }

                layout.addView(TextView(requireContext()).apply {
                    text = "Vigente hasta: ${row.str("fin")}"
                    textSize = 14f
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 2.dp }
                })

                if (owner() && row["autorizado_propietario_id"] == JsonNull && estado in listOf("solicitado", "autorizado")) {
                    val btnAutorizar = MaterialButton(requireContext()).apply {
                        text = "Autorizar solicitud #${row.str("id")}"
                        textSize = 14f
                        backgroundTintList = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_action))
                        setTextColor(Color.WHITE)
                        cornerRadius = 8.dp
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = 8.dp }
                        setOnClickListener {
                            MaterialAlertDialogBuilder(requireContext()).setTitle("Autorizar acceso de soporte")
                                .setMessage("Permitirás el acceso temporal cuando también lo autorice un administrador de mayor jerarquía.")
                                .setNegativeButton("Cancelar", null).setPositiveButton("Autorizar") { _, _ ->
                                    viewLifecycleOwner.lifecycleScope.launch { try {
                                        SupabaseModule.client.postgrest.rpc("autorizar_soporte_propietario", buildJsonObject { put("p_acceso", row["id"]!!) }); load()
                                    } catch (e: Exception) { AppFeedback.makeText(context, e.userMessage("completar la acción seleccionada"), AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show() } }
                                }.show()
                        }
                    }
                    layout.addView(btnAutorizar)
                }

                content.addView(card)
            }
        }
    }

    private fun renderCatalogGroupCard(grupo: ProductoGrupoItem) {
        val (card, layout) = createCardContainer()

        val topRow = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        topRow.addView(TextView(requireContext()).apply {
            text = grupo.nombre
            textSize = 16f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.on_surface))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })

        topRow.addView(TextView(requireContext()).apply {
            text = grupo.precioDisplay
            textSize = 15f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.on_surface))
        })

        layout.addView(topRow)

        if (!grupo.fotoUrl.isNullOrBlank()) {
            layout.addView(ImageView(requireContext()).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                contentDescription = "Foto de ${grupo.nombre}"
                layoutParams = LinearLayout.LayoutParams(-1, 180.dp).apply { topMargin = 8.dp }
                ProductImageLoader.load(this, business, grupo.fotoUrl)
            })
        }

        grupo.descripcion?.takeIf { it.isNotBlank() }?.let { desc ->
            layout.addView(TextView(requireContext()).apply {
                text = desc
                textSize = 13f
                setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.on_surface_variant))
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 4.dp }
            })
        }

        val marcaStr = grupo.marca?.takeIf { it.isNotBlank() }?.let { "Marca: $it" } ?: ""
        val varsSummary = "${grupo.tallasCount} tallas · ${grupo.coloresCount} colores (${grupo.totalStock} uds. disponibles)"
        val subtitle = listOfNotNull(marcaStr.takeIf { it.isNotBlank() }, varsSummary).joinToString("  |  ")

        layout.addView(TextView(requireContext()).apply {
            text = subtitle
            textSize = 13f
            setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.on_surface_variant))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 6.dp }
        })

        val primeraVariante = grupo.variantes.firstOrNull()
        if (primeraVariante != null) {
            layout.setOnClickListener {
                ProductContentSheet.create(business, primeraVariante, !owner()).show(childFragmentManager, "catalog_product")
            }
        }

        content.addView(card)
    }

    private fun renderPlan(data: JsonObject) {
        val subscription = data["suscripcion"]?.takeUnless { it == JsonNull }?.jsonObject
        val plans = data["planes"]!!.jsonArray
        val current = plans.firstOrNull { it.jsonObject["id"] == subscription?.get("plan_id") }?.jsonObject

        // Tarjeta de Plan Actual
        val currentPlanCard = MaterialCardView(requireContext()).apply {
            radius = 16.dp.toFloat()
            cardElevation = 2.dp.toFloat()
            setCardBackgroundColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.ui_header_bg))
            strokeWidth = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 16.dp }
        }

        val currentLayout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp, 16.dp, 16.dp, 16.dp)

            addView(TextView(requireContext()).apply {
                text = "TU PLAN ACTUAL"
                textSize = 14f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.ui_header_muted))
            })

            val planName = (current?.str("nombre")).orEmpty().ifEmpty { "Sin suscripción" }
            addView(TextView(requireContext()).apply {
                text = planName
                textSize = 22f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 2.dp }
            })

            val estado = subscription?.str("estado").orEmpty()
            val fin = subscription?.str("fin").orEmpty()
            val statusLine = listOf(
                if (estado.isNotEmpty()) "Estado: $estado" else "",
                if (fin.isNotEmpty()) "Vigencia: $fin" else ""
            ).filter { it.isNotBlank() }.joinToString("  ·  ")

            if (statusLine.isNotEmpty()) {
                addView(TextView(requireContext()).apply {
                    text = statusLine
                    textSize = 14f
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.ui_header_muted))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 4.dp }
                })
            }
        }
        currentPlanCard.addView(currentLayout)
        content.addView(currentPlanCard)

        // Título Planes Disponibles
        content.addView(TextView(requireContext()).apply {
            text = "Planes de suscripción"
            textSize = 16f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
            setPadding(0, 8.dp, 0, 8.dp)
        })

        plans.forEach { planElem ->
            val p = planElem.jsonObject
            val (card, layout) = createCardContainer()

            val topRow = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            topRow.addView(TextView(requireContext()).apply {
                text = p.str("nombre")
                textSize = 16f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })

            topRow.addView(TextView(requireContext()).apply {
                text = "$${p.str("precio_mensual_con_iva")} / mes"
                textSize = 15f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_accent))
            })

            layout.addView(topRow)

            val users = p.str("max_usuarios").ifEmpty { "Sin límite" }
            val products = p.str("max_productos").ifEmpty { "Sin límite" }
            val clients = p.str("max_clientes").ifEmpty { "Sin límite" }

            layout.addView(TextView(requireContext()).apply {
                text = "Usuarios: $users  ·  Productos: $products  ·  Clientes: $clients"
                textSize = 14f
                setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 4.dp }
            })

            content.addView(card)
        }

        // Historial de Pagos
        val pagos = data["pagos"]!!.jsonArray
        if (pagos.isNotEmpty()) {
            content.addView(TextView(requireContext()).apply {
                text = "Historial de pagos"
                textSize = 16f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                setPadding(0, 16.dp, 0, 8.dp)
            })

            pagos.forEach { pagoElem ->
                val p = pagoElem.jsonObject
                val (card, layout) = createCardContainer()

                val topRow = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }

                topRow.addView(TextView(requireContext()).apply {
                    text = "Pago #${p.str("id")}"
                    textSize = 14f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })

                val estado = p.str("estado")
                val badge = if (estado == "completado" || estado == "aprobado") {
                    createBadge(estado, R.color.feedback_success_bg, R.color.feedback_success_fg)
                } else {
                    createBadge(estado, R.color.sale_product_bg, R.color.sale_accent)
                }
                topRow.addView(badge)
                layout.addView(topRow)

                val methodRef = listOf(p.str("metodo"), p.str("referencia")).filter { it.isNotBlank() }.joinToString(" · Ref: ")
                layout.addView(TextView(requireContext()).apply {
                    text = "$${p.str("total")}  ·  $methodRef"
                    textSize = 14f
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 4.dp }
                })

                content.addView(card)
            }
        }

        if (owner()) {
            val btnSubmit = MaterialButton(requireContext()).apply {
                text = "ENVIAR COMPROBANTE DE PAGO PRO"
                textSize = 14f
                backgroundTintList = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_action))
                setTextColor(Color.WHITE)
                cornerRadius = 12.dp
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    52.dp
                ).apply { topMargin = 16.dp }
                setOnClickListener {
                    MaterialAlertDialogBuilder(requireContext()).setTitle("Método de pago")
                        .setItems(arrayOf("Transferencia / QR")) { _, _ ->
                            showForm("Referencia del pago realizado", listOf(FormField("Referencia")), { load() }) { values ->
                                require(values[0].isNotBlank())
                                rpc("solicitar_pago_pro", buildJsonObject { put("p_metodo", "transferencia"); put("p_referencia", values[0]) })
                            }
                        }.show()
                }
            }
            content.addView(btnSubmit)
        }
    }

    // --- FORMULARIOS Y DIÁLOGOS DE OPERACIÓN ---

    private fun catalogForm(row: JsonObject? = null) {
        val keys = when (module) {
            "cliente" -> listOf("nombre", "cedula", "telefono")
            "proveedor" -> listOf("nombre", "identificacion", "telefono")
            "temporada" -> listOf("nombre", "inicio", "fin")
            else -> listOf("nombre")
        }
        val formTitle = when (module) {
            "cliente" -> if (row == null) "Agregar Cliente" else "Editar Cliente"
            "proveedor" -> if (row == null) "Agregar Proveedor" else "Editar Proveedor"
            "categoria" -> if (row == null) "Agregar Categoría" else "Editar Categoría"
            "temporada" -> if (row == null) "Agregar Temporada" else "Editar Temporada"
            else -> if (row == null) "Agregar Registro" else "Editar Registro"
        }
        val fields = keys.map { key ->
            val label = when (key) {
                "nombre" -> "Nombre"
                "cedula" -> "Cédula / RUC"
                "identificacion" -> "Identificación / RUC"
                "telefono" -> "Teléfono de contacto"
                "inicio" -> "Fecha de inicio (AAAA-MM-DD, opcional)"
                "fin" -> "Fecha de fin (AAAA-MM-DD, opcional)"
                else -> key.replaceFirstChar(Char::uppercase)
            }
            FormField(label, row.str(key))
        }
        showForm(formTitle, fields, { load() }) { values ->
            val nombreVal = values[0].trim()
            when (module) {
                "cliente" -> require(InputSanitizer.isValidName(nombreVal, 40)) { "El nombre solo debe contener letras (máximo 40 caracteres)" }
                "proveedor" -> require(InputSanitizer.isValidBusinessName(nombreVal, 60)) { "El nombre no es válido (máximo 60 caracteres)" }
                else -> require(nombreVal.isNotBlank() && nombreVal.length <= 60) { "Nombre requerido (máximo 60 caracteres)" }
            }
            keys.forEachIndexed { i, key ->
                val valTrim = values[i].trim()
                if (key in listOf("cedula", "identificacion") && valTrim.isNotBlank()) {
                    require(EcuadorIdentification.isValid(valTrim)) { "Cédula o RUC inválido" }
                }
                if (key == "telefono" && valTrim.isNotBlank()) {
                    require(InputSanitizer.isValidPhone(valTrim)) { "El teléfono debe contener máximo 10 dígitos" }
                }
            }
            keys.forEachIndexed { i, key -> if (key in listOf("inicio", "fin") && values[i].isNotEmpty()) java.time.LocalDate.parse(values[i]) }
            rpc("guardar_catalogo", buildJsonObject {
                put("p_modulo", module); put("p_id", row?.get("id") ?: JsonNull)
                put("p_datos", buildJsonObject { keys.forEachIndexed { i, key -> put(key, values[i]) } })
            })
        }
    }

    private fun cashForm(close: Boolean) {
        showForm(if (close) "Cerrar caja" else "Abrir caja", listOf(FormField(if (close) "Efectivo contado" else "Efectivo inicial", numeric = true)), { load() }) {
            val amount = Money.amount(it[0]); require(amount.signum() >= 0) { "El monto no puede ser negativo" }
            require(requireContext().hasInternetConnection()) { "Confirma apertura o cierre con conexión; las ventas ya guardadas seguirán pendientes" }
            SyncManager.ownerFor(business)
            require(!DajhoDatabase.getInstance(requireContext()).hasSharedPending(business,PendingResource.CASH)) { "Sincroniza o revisa los movimientos de caja pendientes antes de cambiar la caja" }
            val result = rpc(if (close) "cerrar_caja" else "abrir_caja", buildJsonObject {
                put(if (close) "p_monto_declarado" else "p_monto_inicial", Money.json(amount))
            })
            DajhoDatabase.getInstance(requireContext()).setCajaEstado(business, !close)
            if (close) AppFeedback.makeText(requireContext(), "Caja cerrada. Diferencia: $${result.data}", AppFeedback.LENGTH_LONG, AppFeedback.Kind.SUCCESS).show()
        }
    }

    private fun purchaseForm() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val providers = rpc("listar_gestion", buildJsonObject { put("p_modulo", "proveedor") }).decodeAs<JsonArray>()
                require(providers.isNotEmpty()) { "Registra primero un proveedor" }
                val variants = CatalogRepository.load(business, context = requireContext()).filter {it.producto?.visible_catalogo!=false}
                require(variants.isNotEmpty()) { "Registra primero un producto" }
                MaterialAlertDialogBuilder(requireContext()).setTitle("Proveedor")
                    .setItems(providers.map { it.jsonObject.str("nombre") }.toTypedArray()) { _, provider ->
                        choosePurchaseItem(providers[provider].jsonObject, variants, mutableListOf())
                    }.show()
            } catch (e: Exception) { AppFeedback.makeText(context, e.userMessage("completar la acción seleccionada"), AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show() }
        }
    }

    private fun choosePurchaseItem(provider: JsonObject, variants: List<VarianteDto>, items: MutableList<JsonObject>) {
        MaterialAlertDialogBuilder(requireContext()).setTitle("Seleccionar producto")
            .setItems(variants.map { "${it.producto?.nombre} · ${it.sku}" }.toTypedArray()) { _, index ->
                showForm("Entrada de ${variants[index].sku}", listOf(FormField("Cantidad", numeric = true), FormField("Costo unitario", numeric = true))) { values ->
                    val quantity = values[0].toInt(); require(quantity > 0)
                    val cost = Money.amount(values[1]); require(cost.signum() > 0)
                    items.add(buildJsonObject { put("variante_id", variants[index].id); put("cantidad", quantity); put("costo_unitario", Money.json(cost)) })
                    reviewPurchase(provider, variants, items)
                }
            }.show()
    }

    private fun reviewPurchase(provider: JsonObject, variants: List<VarianteDto>, items: MutableList<JsonObject>) {
        val summary = items.joinToString("\n") { item ->
            val variant = variants.firstOrNull { it.id == item["variante_id"]?.jsonPrimitive?.longOrNull }
            "${variant?.producto?.nombre} · ${variant?.sku}: ${item.str("cantidad")} × $${item.str("costo_unitario")}"
        }
        MaterialAlertDialogBuilder(requireContext()).setTitle("Compra a ${provider.str("nombre")}").setMessage(summary)
            .setNegativeButton("Agregar producto") { _, _ -> choosePurchaseItem(provider, variants, items) }
            .setPositiveButton("Confirmar compra") { _, _ ->
                val requestId = java.util.UUID.randomUUID().toString()
                showForm("Registrar compra revisada", emptyList(), { load() }) {
                    BusinessOperations.execute(requireContext(), business, "compra", buildJsonObject {
                        put("proveedor", provider["id"]!!); put("items", JsonArray(items))
                    }, requestId)
                }
            }.show()
    }
}

internal fun JsonObject?.str(key: String): String =
    this?.get(key)?.let { (it as? JsonPrimitive)?.contentOrNull } .orEmpty()
