package com.example.dajho

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

typealias ReportesBottomSheet = ReportesFragment

class ReportesFragment() : Fragment() {
    constructor(negocioId: Long, negocioNombre: String) : this() {
        arguments = Bundle().apply {
            putLong("negocio_id", negocioId)
            putString("negocio_nombre", negocioNombre)
        }
    }
    private val negocioId get() = arguments?.getLong("negocio_id") ?: BusinessSession.selectedId ?: 0L
    private val negocioNombre get() = arguments?.getString("negocio_nombre") ?: "DAJHO"
    private lateinit var model: BusinessReportsViewModel
    private lateinit var rootContainer: LinearLayout
    private lateinit var controls: LinearLayout
    private lateinit var content: LinearLayout
    private lateinit var periodInput: AutoCompleteTextView
    private lateinit var employeeInput: AutoCompleteTextView
    private lateinit var productInput: AutoCompleteTextView
    private lateinit var methodInput: AutoCompleteTextView
    private lateinit var extraFiltersContainer: LinearLayout
    private lateinit var btnToggleExtraFilters: MaterialButton

    private var employees = emptyList<ReportOption>()
    private var products = emptyList<ReportOption>()
    private var variants = false
    private var extraFiltersVisible = false

    private val Int.dp: Int get() = (this * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model = ViewModelProvider(this)[BusinessReportsViewModel::class.java]
        if (savedInstanceState != null && !model.hasStarted) {
            model.periodName = savedInstanceState.getString("period_name") ?: "Este mes"
            val start = savedInstanceState.getString("start")?.let(LocalDate::parse)
            val end = savedInstanceState.getString("end")?.let(LocalDate::parse)
            val period = if (model.periodName == "Personalizado") ReportPeriod(start, end)
            else ReportPeriod.resolve(model.periodName)
            model.query = ReportQuery(period, savedInstanceState.getString("employee"),
                savedInstanceState.getString("product")?.toLongOrNull(), savedInstanceState.getString("method"))
        }
        variants = savedInstanceState?.getBoolean("variants") ?: false
        extraFiltersVisible = savedInstanceState?.getBoolean("extra_filters") ?: false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("period_name", model.periodName)
        outState.putString("start", model.query.period.start?.toString())
        outState.putString("end", model.query.period.end?.toString())
        outState.putString("employee", model.query.employee)
        outState.putString("product", model.query.product?.toString())
        outState.putString("method", model.query.method)
        outState.putBoolean("variants", variants)
        outState.putBoolean("extra_filters", extraFiltersVisible)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        rootContainer = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp, 16.dp, 16.dp, 32.dp)
        }
        return ScrollView(requireContext()).apply {
            isFillViewport = true
            setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.bg_app))
            addView(rootContainer)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        rootContainer.removeAllViews()

        // Header Card del Módulo
        val headerCard = MaterialCardView(requireContext()).apply {
            radius = 16.dp.toFloat()
            cardElevation = 2.dp.toFloat()
            setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.card_bg))
            strokeWidth = 1.dp
            strokeColor = ContextCompat.getColor(requireContext(), R.color.sale_outline)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 16.dp }

            val headerLayout = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(16.dp, 16.dp, 16.dp, 16.dp)

                val topRow = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL

                    val iconCard = MaterialCardView(requireContext()).apply {
                        radius = 22.dp.toFloat()
                        setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.sky_light))
                        cardElevation = 0f
                        strokeWidth = 0
                        layoutParams = LinearLayout.LayoutParams(44.dp, 44.dp).apply { marginEnd = 12.dp }

                        val icon = android.widget.ImageView(requireContext()).apply {
                            setImageResource(R.drawable.ic_catalog)
                            setPadding(10.dp, 10.dp, 10.dp, 10.dp)
                            setColorFilter(ContextCompat.getColor(requireContext(), R.color.text_primary))
                        }
                        addView(icon)
                    }

                    val titleLayout = LinearLayout(requireContext()).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

                        addView(TextView(requireContext()).apply {
                            text = "Reportes del negocio"
                            textSize = 17f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
                        })

                        addView(TextView(requireContext()).apply {
                            text = "Ventas, rentabilidad y flujo de caja"
                            textSize = 13f
                            setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary))
                        })
                    }

                    addView(iconCard)
                    addView(titleLayout)
                }

                val actionsRow = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 12.dp }

                    val btnHome = MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                        text = "Inicio"
                        textSize = 13f
                        cornerRadius = 10.dp
                        strokeColor = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.sale_outline))
                        setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
                        iconTint = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.text_primary))
                        setIconResource(R.drawable.ic_home)
                        setOnClickListener {
                            (activity as? HomeActivity)?.replaceFragment(HomeFragment())
                        }
                    }

                    addView(btnHome)
                }

                addView(topRow)
                addView(actionsRow)
            }
            addView(headerLayout)
        }
        rootContainer.addView(headerCard)

        controls = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        content = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL }
        rootContainer.addView(controls)
        rootContainer.addView(content)

        // 1. Selector principal de Período con opción de Calendario
        val periodOptions = ReportPeriod.options + "Seleccionar en calendario..."
        val initialSelectedPeriod = if (model.periodName == "Personalizado") model.query.period.label else model.periodName

        periodInput = selector("Período del reporte", periodOptions, initialSelectedPeriod) { index ->
            val name = periodOptions[index]
            if (name.contains("calendario") || name == "Personalizado") {
                showDateRange()
            } else {
                model.periodName = name
                model.query = model.query.copy(period = ReportPeriod.resolve(name))
                refresh()
            }
        }

        // Contenedor desplegable para filtros secundarios
        extraFiltersContainer = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (extraFiltersVisible) View.VISIBLE else View.GONE
        }

        val methods = listOf("Todos", "efectivo", "transferencia", "qr", "fiado")

        employeeInput = selector("Vendedor", listOf("Todos"), "Todos", extraFiltersContainer) { index ->
            model.query = model.query.copy(employee = employees.getOrNull(index - 1)?.id)
            refresh()
        }
        productInput = selector("Filtrar por producto", listOf("Todos"), "Todos", extraFiltersContainer) { index ->
            model.query = model.query.copy(product = products.getOrNull(index - 1)?.id?.toLongOrNull())
            refresh()
        }
        methodInput = selector("Filtrar por método de pago", methods, model.query.method ?: "Todos", extraFiltersContainer) { index ->
            model.query = model.query.copy(method = methods[index].takeUnless { index == 0 })
            refresh()
        }

        btnToggleExtraFilters = MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            textSize = 13f
            cornerRadius = dp(10)
            strokeColor = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(context, R.color.sale_outline))
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            iconTint = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(context, R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
            setOnClickListener {
                extraFiltersVisible = !extraFiltersVisible
                extraFiltersContainer.visibility = if (extraFiltersVisible) View.VISIBLE else View.GONE
                updateToggleFilterButtonText()
            }
        }

        controls.addView(btnToggleExtraFilters)
        controls.addView(extraFiltersContainer)
        updateToggleFilterButtonText()

        controls.addView(TextView(requireContext()).apply {
            text = "Los reportes se actualizan automáticamente al cambiar filtros. Ventas en zona horaria local."
            textSize = 12f
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setPadding(0, 0, 0, dp(10))
        })

        @Suppress("UNCHECKED_CAST")
        val restoredPicker = parentFragmentManager.findFragmentByTag("report_dates") as? MaterialDatePicker<androidx.core.util.Pair<Long, Long>>
        restoredPicker?.let(::attachDateListener)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.state.collect { state ->
                    when (state) {
                        BusinessReportsState.Loading -> {
                            content.removeAllViews()
                            content.addView(text("Consultando reporte...", bold = false, sizeSp = 14f))
                            content.addView(LinearProgressIndicator(requireContext()).apply {
                                isIndeterminate = true
                                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4)).apply { topMargin = dp(8) }
                            })
                        }
                        BusinessReportsState.Failure -> {
                            content.removeAllViews()
                            content.addView(text("No se pudo cargar el reporte. Comprueba la conexión y el acceso al negocio.", colorRes = R.color.feedback_error_fg))
                            content.addView(button("Reintentar") { refresh() })
                        }
                        is BusinessReportsState.Ready -> render(state)
                    }
                }
            }
        }
        if (!model.hasStarted) refresh()
    }

    private fun updateToggleFilterButtonText() {
        if (!::btnToggleExtraFilters.isInitialized) return
        val activeCount = listOfNotNull(model.query.employee, model.query.product, model.query.method).size
        val badge = if (activeCount > 0) " ($activeCount activo${if (activeCount > 1) "s" else ""})" else ""
        btnToggleExtraFilters.text = if (extraFiltersVisible) "Ocultar filtros avanzados$badge" else "Más filtros (Vendedor, Producto, Método)$badge"
        btnToggleExtraFilters.setIconResource(if (extraFiltersVisible) R.drawable.ic_minus else R.drawable.ic_plus)
    }

    private fun refresh() = model.load(requireContext(), negocioId)

    private fun selector(
        label: String,
        options: List<String>,
        selected: String,
        targetContainer: LinearLayout = controls,
        onSelect: (Int) -> Unit
    ): AutoCompleteTextView {
        val layout = TextInputLayout(requireContext(), null, com.google.android.material.R.attr.textInputStyle).apply {
            hint = label
            endIconMode = TextInputLayout.END_ICON_DROPDOWN_MENU
            setBoxCornerRadii(dp(12).toFloat(), dp(12).toFloat(), dp(12).toFloat(), dp(12).toFloat())
            setBoxStrokeColorStateList(android.content.res.ColorStateList.valueOf(ContextCompat.getColor(context, R.color.sale_outline)))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        val input = AutoCompleteTextView(layout.context).apply {
            inputType = android.text.InputType.TYPE_NULL
            isFocusable = false
            isClickable = true
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            textSize = 14f
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setAdapter(ArrayAdapter(context, android.R.layout.simple_dropdown_item_1line, options))
            setText(selected, false)
            setOnClickListener { showDropDown() }
            setOnItemClickListener { _, _, position, _ -> onSelect(position) }
        }
        layout.addView(input)
        targetContainer.addView(layout)
        return input
    }

    private fun showDateRange() {
        periodInput.setText(if (model.periodName == "Personalizado") model.query.period.label else model.periodName, false)
        val picker = MaterialDatePicker.Builder.dateRangePicker().setTitleText("Seleccionar período en calendario").build()
        attachDateListener(picker)
        picker.show(parentFragmentManager, "report_dates")
    }

    private fun attachDateListener(picker: MaterialDatePicker<androidx.core.util.Pair<Long, Long>>) {
        picker.clearOnPositiveButtonClickListeners()
        picker.addOnPositiveButtonClickListener { range ->
            val start = Instant.ofEpochMilli(range.first).atZone(ZoneOffset.UTC).toLocalDate()
            val end = Instant.ofEpochMilli(range.second).atZone(ZoneOffset.UTC).toLocalDate().plusDays(1)
            model.periodName = "Personalizado"
            model.query = model.query.copy(period = ReportPeriod(start, end))
            periodInput.setText(model.query.period.label, false)
            refresh()
        }
    }

    private fun formatTimestamp(timestampStr: String): String {
        return runCatching {
            val instant = Instant.parse(timestampStr)
            val zone = ZoneId.of("America/Guayaquil")
            val localDateTime = instant.atZone(zone).toLocalDateTime()
            val today = LocalDate.now(zone)
            val datePart = if (localDateTime.toLocalDate() == today) {
                "hoy"
            } else {
                localDateTime.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.forLanguageTag("es-EC")))
            }
            val timePart = localDateTime.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT))
            "$datePart, $timePart"
        }.getOrDefault(timestampStr)
    }

    private fun render(state: BusinessReportsState.Ready) {
        val loaded = state.report
        val r = loaded.snapshot.current
        employees = r.opcionesEmpleado
        products = r.opcionesProducto

        fun populate(input: AutoCompleteTextView, options: List<ReportOption>, id: String?) {
            val labels = listOf("Todos") + options.map { it.nombre }
            input.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, labels))
            val selected = options.indexOfFirst { it.id == id }
            input.setText(if (id == null) "Todos" else labels.getOrNull(selected + 1)?.takeUnless { selected < 0 } ?: id, false)
        }
        populate(employeeInput, employees, state.query.employee)
        populate(productInput, products, state.query.product?.toString())
        updateToggleFilterButtonText()

        val filterText = listOf("Vendedor: ${employeeInput.text}", "Producto: ${productInput.text}",
            "Método: ${state.query.method ?: "Todos"}").joinToString(" · ")
        val doc = BusinessReportDocument(negocioNombre, state.query.period.label, filterText,
            loaded.snapshot, state.query.period.previous()?.label, loaded.offline)

        content.removeAllViews()

        // Bar de estado sin botón de actualización manual (actualización automática)
        val statusHeader = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }

            val tvStatus = TextView(requireContext()).apply {
                val timeStr = formatTimestamp(loaded.snapshot.generatedAt)
                text = if (loaded.offline) "Copia sin conexión · $timeStr" else "Actualizado $timeStr"
                textSize = 13f
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            }

            addView(tvStatus)
        }
        content.addView(statusHeader)

        if (r.cantidad == 0L) {
            content.addView(TextView(requireContext()).apply {
                text = "Sin ventas completadas para el período y filtros seleccionados."
                textSize = 14f
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                setPadding(0, dp(8), 0, dp(12))
            })
        }

        // --- TARJETA 1: HERO - VENTAS NETAS ---
        val heroCard = MaterialCardView(requireContext()).apply {
            radius = dp(16).toFloat()
            setCardBackgroundColor(ContextCompat.getColor(context, R.color.card_bg))
            strokeColor = ContextCompat.getColor(context, R.color.sale_outline)
            strokeWidth = dp(1)
            cardElevation = dp(2).toFloat()
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }

            val layout = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(16), dp(16), dp(16))

                addView(TextView(requireContext()).apply {
                    text = "VENTAS NETAS (INCLUYE FIADO)"
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                })

                addView(TextView(requireContext()).apply {
                    text = reportMoney(r.ventas)
                    textSize = 26f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(ContextCompat.getColor(context, R.color.feedback_success_fg))
                    setPadding(0, dp(4), 0, dp(4))
                })

                // Variación con período anterior
                val varText = doc.previousPeriod?.let { prev ->
                    val prevVentas = loaded.snapshot.previous?.ventas
                    val change = prevVentas?.let { reportChange(r.ventas, it) }
                    if (change != null) "$change% vs período anterior ($prev)" else "Sin base de comparación vs $prev"
                } ?: "Período actual"

                addView(TextView(requireContext()).apply {
                    text = varText
                    textSize = 13f
                    setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                })

                addView(View(requireContext()).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply { setMargins(0, dp(10), 0, dp(10)) }
                    setBackgroundColor(ContextCompat.getColor(context, R.color.sale_outline))
                })

                addView(keyValueRow("Tickets completados", "${r.cantidad} tickets"))
                addView(keyValueRow("Ticket promedio", reportMoney(r.ticketPromedio)))
            }
            addView(layout)
        }
        content.addView(heroCard)

        // --- TARJETA 2: RESULTADO OPERATIVO & RENTABILIDAD ---
        card("Resultado Operativo y Rentabilidad") { section ->
            val margenStr = r.margenBruto?.let { String.format(Locale.US, "%.1f%%", it) } ?: "N/A"
            section.addView(keyValueRow("Utilidad bruta", "${reportMoney(r.utilidadBruta)} (Margen: $margenStr)", isBold = true, valueColorRes = R.color.feedback_success_fg))
            section.addView(keyValueRow("Costo histórico de lo vendido", reportMoney(r.costo)))
            r.gastos?.let { section.addView(keyValueRow("Gastos operativos registrados", reportMoney(it))) }
            r.utilidadOperativa?.let {
                section.addView(View(requireContext()).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply { setMargins(0, dp(6), 0, dp(6)) }
                    setBackgroundColor(ContextCompat.getColor(context, R.color.sale_outline))
                })
                section.addView(keyValueRow("Resultado operativo final", reportMoney(it), isBold = true, valueColorRes = if (it.signum() >= 0) R.color.feedback_success_fg else R.color.feedback_error_fg))
            }
        }

        // --- TARJETA 3: COBROS Y SALIDAS DE CAJA ---
        card("Cobros y Entradas / Salidas de Caja") { section ->
            section.addView(keyValueRow("Cobros al vender (contado)", reportMoney(r.cobros)))
            section.addView(keyValueRow("Abonos recibidos en el período", reportMoney(r.abonos)))
            section.addView(keyValueRow("Ventas a crédito (Fiado)", reportMoney(r.fiado)))
            r.compras?.let { section.addView(keyValueRow("Compras de inventario", reportMoney(it))) }
            r.flujo?.let {
                section.addView(View(requireContext()).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply { setMargins(0, dp(6), 0, dp(6)) }
                    setBackgroundColor(ContextCompat.getColor(context, R.color.sale_outline))
                })
                section.addView(keyValueRow("Balance de entradas y salidas", reportMoney(it), isBold = true))
            }
        }

        // --- GRÁFICO 1: VENTAS POR DÍA ---
        card("Ventas por día · Últimos 31 días con ventas") { section ->
            if (r.dias.isEmpty()) section.addView(text("Sin ventas registradas en el período."))
            val max = r.dias.maxOfOrNull { it.monto } ?: java.math.BigDecimal.ONE
            r.dias.takeLast(31).forEach { d ->
                val fechaForm = runCatching {
                    val date = LocalDate.parse(d.fecha)
                    date.format(DateTimeFormatter.ofPattern("EEE dd MMM", Locale.forLanguageTag("es-EC")))
                }.getOrDefault(d.fecha)

                section.addView(keyValueRow(fechaForm, "${d.cantidad} tickets  ·  ${reportMoney(d.monto)}", isBold = false))
                section.addView(bar(d.monto.toDouble(), max.toDouble()))
            }
        }

        // --- GRÁFICO 2: PRODUCTOS MÁS VENDIDOS ---
        card("Productos más vendidos · 10 primeros") { section ->
            val btnToggleVariants = MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = if (variants) "Agrupar por Producto" else "Ver Desglose por Variante"
                textSize = 12f
                cornerRadius = dp(8)
                strokeColor = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(context, R.color.sale_outline))
                setTextColor(ContextCompat.getColor(context, R.color.sale_accent))
                iconTint = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(context, R.color.sale_accent))
                setIconResource(R.drawable.ic_catalog)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
                setOnClickListener {
                    variants = !variants
                    render(state)
                }
            }
            section.addView(btnToggleVariants)

            val items = if (variants) r.variantes else r.productos
            if (items.isEmpty()) section.addView(text("Sin productos vendidos."))
            val maxUnidades = items.firstOrNull()?.unidades?.toDouble() ?: 1.0

            items.take(10).forEachIndexed { index, p ->
                val label = if (variants) "${p.nombre} (${listOfNotNull(p.talla, p.color, p.sku).filter { it.isNotBlank() }.joinToString(" / ")})" else p.nombre
                val rankText = "#${index + 1}. $label"
                val metricsText = "${p.unidades} unidades  ·  ${reportMoney(p.ingresos)}"

                section.addView(keyValueRow(rankText, metricsText, isBold = (index == 0)))
                section.addView(bar(p.unidades.toDouble(), maxUnidades))
            }
        }

        // --- DESGLOSE MÉTODOS Y VENDEDORES ---
        card("Métodos de pago al vender") { section ->
            r.pagos.forEach { p ->
                val metNombre = p.metodo.replaceFirstChar { it.uppercase() }
                section.addView(keyValueRow(metNombre, reportMoney(p.monto)))
            }
        }

        if (r.empleados.isNotEmpty()) {
            card("Ventas por vendedor") { section ->
                r.empleados.forEach { e ->
                    section.addView(keyValueRow(e.nombre, "${e.cantidad} tickets  ·  ${reportMoney(e.monto)}"))
                }
            }
        }

        // --- BOTONES DE ACCIÓN PRINCIPALES ---
        val actionsContainer = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(8))

            // Botón principal de Exportar Reporte
            val btnExport = MaterialButton(requireContext()).apply {
                text = "Exportar Reporte"
                setIconResource(R.drawable.ic_catalog)
                textSize = 15f
                cornerRadius = dp(12)
                backgroundTintList = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(context, R.color.sale_action))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                }
                setOnClickListener {
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Exportar Reporte del Negocio")
                        .setMessage("Selecciona el formato de exportación:")
                        .setPositiveButton("Excel (.xlsx)") { _, _ -> export(doc, pdf = false) }
                        .setNegativeButton("Documento PDF (.pdf)") { _, _ -> export(doc, pdf = true) }
                        .setNeutralButton("Cancelar", null)
                        .show()
                }
            }

            // Botón secundario para compartir
            val btnShare = MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = "Compartir Resumen"
                setIconResource(R.drawable.ic_catalog)
                textSize = 14f
                cornerRadius = dp(12)
                strokeColor = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(context, R.color.sale_outline))
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                iconTint = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(context, R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                setOnClickListener {
                    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, doc.shareText())
                    }, "Compartir reporte"))
                }
            }

            addView(btnExport)
            addView(btnShare)
        }

        content.addView(actionsContainer)
    }

    private fun export(document: BusinessReportDocument, pdf: Boolean) {
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    if (pdf) PdfReportExporter.generateBusinessReport(context, document)
                    else ExcelReportExporter.generateBusinessReport(context, document)
                }
                if (pdf) PdfReportExporter.sharePdfReport(requireContext(), file, "Reporte ${document.period}")
                else ExcelReportExporter.shareXlsxReport(requireContext(), file, "Reporte ${document.period}")
            } catch (e: CancellationException) { throw e
            } catch (_: Exception) {
                Toast.makeText(context, "No se pudo exportar el reporte.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun text(value: String, bold: Boolean = false, colorRes: Int = R.color.text_primary, sizeSp: Float = 14f) = TextView(requireContext()).apply {
        text = value
        textSize = sizeSp
        setTextColor(ContextCompat.getColor(context, colorRes))
        if (bold) setTypeface(null, Typeface.BOLD)
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun keyValueRow(key: String, value: String, isBold: Boolean = false, valueColorRes: Int = R.color.text_primary) = LinearLayout(requireContext()).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(4), 0, dp(4))

        val tvKey = TextView(context).apply {
            text = key
            textSize = 14f
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            if (isBold) setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val tvValue = TextView(context).apply {
            text = value
            textSize = 14f
            setTextColor(ContextCompat.getColor(context, valueColorRes))
            setTypeface(null, if (isBold) Typeface.BOLD else Typeface.NORMAL)
        }

        addView(tvKey)
        addView(tvValue)
    }

    private fun button(label: String, action: () -> Unit) = MaterialButton(requireContext()).apply {
        text = label
        layoutParams = LinearLayout.LayoutParams(-1, -2)
        setOnClickListener { action() }
    }

    private fun bar(value: Double, max: Double) = LinearProgressIndicator(requireContext()).apply {
        isIndeterminate = false
        progress = if (max > 0) (value / max * 100).toInt().coerceIn(0, 100) else 0
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4)).apply { bottomMargin = dp(8) }
    }

    private fun card(title: String, fill: (LinearLayout) -> Unit) {
        val section = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            addView(text(title, bold = true, sizeSp = 15f))
            addView(View(requireContext()).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply { setMargins(0, dp(6), 0, dp(8)) }
                setBackgroundColor(ContextCompat.getColor(context, R.color.sale_outline))
            })
        }
        fill(section)
        content.addView(MaterialCardView(requireContext()).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
                bottomMargin = dp(4)
            }
            radius = dp(12).toFloat()
            setCardBackgroundColor(ContextCompat.getColor(context, R.color.bg_app))
            strokeColor = ContextCompat.getColor(context, R.color.sale_outline)
            strokeWidth = dp(1)
            cardElevation = 0f
            addView(section)
        })
    }
}
