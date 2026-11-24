package com.example.dajho

import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.core.view.ViewCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.card.MaterialCardView
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class HomeFragment : Fragment() {

    private lateinit var layoutFechas: LinearLayout
    private lateinit var tvSalesAmount: TextView
    private lateinit var tvBalanceAmount: TextView
    private lateinit var tvExpensesAmount: TextView
    private lateinit var btnRegistrarVenta: Button
    private var fechaSeleccionada: LocalDate = LocalDate.now(java.time.ZoneId.of("America/Guayaquil"))
    private var metricasJob: Job? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_home, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        ViewCompat.setAccessibilityHeading(view.findViewById(R.id.tvTodayLabel), true)
        ViewCompat.setAccessibilityHeading(view.findViewById(R.id.homeManageTitle), true)

        val today = LocalDate.now(java.time.ZoneId.of("America/Guayaquil"))
        fechaSeleccionada = savedInstanceState?.getString("home_date")?.let {
            runCatching { LocalDate.parse(it) }.getOrNull()
        }?.takeIf { !it.isAfter(today) && !it.isBefore(today.minusDays(4)) } ?: today

        layoutFechas = view.findViewById(R.id.layoutFechas)
        tvSalesAmount = view.findViewById(R.id.tvSalesAmount)
        tvBalanceAmount = view.findViewById(R.id.tvBalanceAmount)
        tvExpensesAmount = view.findViewById(R.id.tvExpensesAmount)
        btnRegistrarVenta = view.findViewById(R.id.btnRegistrarVenta)

        val cardCatalog = view.findViewById<View>(R.id.cardCatalog)

        fun actualizarAccesosAdministrativos() {
            val propietario = (activity as? HomeActivity)?.esPropietario() == true
            cardCatalog?.visibility = if (propietario) View.VISIBLE else View.GONE
        }

        actualizarAccesosAdministrativos()
        parentFragmentManager.setFragmentResultListener(
            HomeActivity.RESULTADO_ROL,
            viewLifecycleOwner
        ) { _, _ ->
            actualizarAccesosAdministrativos()
        }

        cardCatalog?.setOnClickListener {
            (activity as? HomeActivity)?.replaceFragment(ManagementFragment.newInstance("catalogo"))
        }

        view.findViewById<View>(R.id.cardClients)?.setOnClickListener {
            (activity as? HomeActivity)?.replaceFragment(ManagementFragment.newInstance("cliente"))
        }
        view.findViewById<View>(R.id.cardProviders)?.setOnClickListener {
            (activity as? HomeActivity)?.replaceFragment(ManagementFragment.newInstance("proveedor"))
        }
        view.findViewById<View>(R.id.cardCash)?.setOnClickListener {
            (activity as? HomeActivity)?.replaceFragment(ManagementFragment.newInstance("caja"))
        }
        view.findViewById<View>(R.id.cardExpenses)?.setOnClickListener {
            GastoBottomSheet().show(parentFragmentManager, "GastoBottomSheet")
        }
        view.findViewById<View>(R.id.cardDebts)?.setOnClickListener {
            (activity as? HomeActivity)?.replaceFragment(DeudasOverviewFragment())
        }
        view.findViewById<View>(R.id.btnTodasHerramientas)?.setOnClickListener {
            (activity as? HomeActivity)?.replaceFragment(GestionNegocioFragment())
        }

        generateDynamicDates()

        btnRegistrarVenta.setOnClickListener {
            showSaleTypeDialog()
        }
        view.findViewById<View>(R.id.btnVerBalance)?.setOnClickListener {
            (activity as? HomeActivity)?.replaceFragment(BalanceFragment())
        }

        parentFragmentManager.setFragmentResultListener(HomeActivity.RESULTADO_CONEXION, viewLifecycleOwner) { _, _ ->
            cargarMetricasDelDia(fechaSeleccionada)
            actualizarEstadoSincronizacion()
        }
        cargarMetricasDelDia(fechaSeleccionada)
        actualizarEstadoSincronizacion()
    }

    private suspend fun getNegocioId(): Long? {
        val ctx = context ?: return BusinessSession.selectedId
        return runCatching { BusinessSession.current(ctx)?.negocio_id }.getOrNull()
            ?: BusinessSession.selectedId
    }

    private fun actualizarEstadoSincronizacion() {
        val ctx = context ?: return
        val db = DajhoDatabase.getInstance(ctx)
        val tvStatus = view?.findViewById<TextView>(R.id.tvSyncStatus) ?: return
        val ivIcon = view?.findViewById<ImageView>(R.id.ivSyncIcon)

        viewLifecycleOwner.lifecycleScope.launch {
            val pendingCount = db.getPendingSyncCount()
            val hasInternet = ctx.hasInternetConnection()

            when {
                pendingCount > 0 -> {
                    tvStatus.text = "Sincronización pendiente ($pendingCount operaciones)"
                    ivIcon?.setImageResource(R.drawable.ic_sync)
                    ivIcon?.setColorFilter(androidx.core.content.ContextCompat.getColor(ctx, R.color.warning))
                }
                !hasInternet -> {
                    tvStatus.text = "Modo offline (Sin conexión a Internet)"
                    ivIcon?.setImageResource(R.drawable.ic_warning)
                    ivIcon?.setColorFilter(androidx.core.content.ContextCompat.getColor(ctx, R.color.warning))
                }
                else -> {
                    tvStatus.text = "Sincronizado con la nube"
                    ivIcon?.setImageResource(R.drawable.ic_sync)
                    ivIcon?.setColorFilter(androidx.core.content.ContextCompat.getColor(ctx, R.color.success))
                }
            }
        }
    }

    private fun cargarMetricasDelDia(fechaSeleccionada: LocalDate) {
        metricasJob?.cancel()
        val ctx = context ?: return
        val db = DajhoDatabase.getInstance(ctx)
        val fechaStr = fechaSeleccionada.toString()

        val idRapido = BusinessSession.selectedId
        if (idRapido != null) {
            val localRapido = db.getResumenDia(idRapido, fechaStr) ?: ResumenDiaDto(0.0, 0.0, 0.0)
            mostrarResumen(localRapido)
        }

        metricasJob = viewLifecycleOwner.lifecycleScope.launch {
            val negocioId = getNegocioId() ?: return@launch
            val localResumen = db.getResumenDia(negocioId, fechaStr) ?: ResumenDiaDto(0.0, 0.0, 0.0)
            mostrarResumen(localResumen)

            if (ctx.hasInternetConnection()) {
                try {
                    val resumen = SupabaseModule.client.postgrest.rpc("resumen_dia", buildJsonObject {
                        put("p_negocio", negocioId)
                        put("p_fecha", fechaStr)
                    }).decodeAs<ResumenDiaDto>()

                    if (!db.hasLocalPending(negocioId)) {
                        db.saveResumenDia(negocioId, fechaStr, resumen.ventas, resumen.ayer, resumen.gastos)
                        mostrarResumen(resumen)
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    Log.e("HomeFragment", "Error al cargar métricas de red: " + e.userMessage())
                }
            }
        }
    }

    private fun mostrarResumen(resumen: ResumenDiaDto) {
        val sales = Money.decimal(resumen.ventas)
        val previousSales = Money.decimal(resumen.ayer)
        val expenses = Money.decimal(resumen.gastos)
        val balance = sales - expenses
        val change = reportChange(sales, previousSales)
        val comparison = view?.findViewById<TextView>(R.id.tvVsAyer) ?: return
        val comparisonCard = view?.findViewById<MaterialCardView>(R.id.cardComparison)

        val text: String
        val background: Int
        val foreground: Int
        when {
            change != null && change.signum() > 0 -> {
                text = getString(R.string.home_increase, change.abs().toPlainString())
                background = R.color.feedback_success_bg
                foreground = R.color.feedback_success_fg
            }
            change != null && change.signum() < 0 -> {
                text = getString(R.string.home_decrease, change.abs().toPlainString())
                background = R.color.feedback_error_bg
                foreground = R.color.feedback_error_fg
            }
            else -> {
                text = getString(if (change == null && sales.signum() != 0)
                    R.string.home_no_previous_base else R.string.home_no_change)
                background = R.color.surface_variant
                foreground = R.color.on_surface_variant
            }
        }
        comparison.text = text
        comparison.contentDescription = getString(R.string.home_comparison_description, text)
        comparisonCard?.setCardBackgroundColor(androidx.core.content.ContextCompat.getColor(requireContext(), background))
        comparison.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), foreground))

        tvSalesAmount.text = getString(R.string.home_money_amount, sales.toPlainString())
        tvExpensesAmount.text = getString(R.string.home_money_amount, expenses.toPlainString())
        tvBalanceAmount.text = getString(R.string.home_money_amount, balance.toPlainString())
        val balanceColor = when (balance.signum()) {
            1 -> R.color.success
            -1 -> R.color.error
            else -> R.color.on_surface
        }
        tvBalanceAmount.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), balanceColor))
        tvExpensesAmount.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(),
            if (expenses.signum() == 0) R.color.on_surface else R.color.error))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("home_date", fechaSeleccionada.toString())
        super.onSaveInstanceState(outState)
    }

    private fun generateDynamicDates() {
        layoutFechas.removeAllViews()
        val today = LocalDate.now(java.time.ZoneId.of("America/Guayaquil"))
        val formatter = DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("es-EC"))

        for (i in -4..0) {
            val date = today.plusDays(i.toLong())
            val textView = TextView(requireContext()).apply {
                text = date.format(formatter)
                textSize = 14f
                val density = resources.displayMetrics.density
                setPadding((16 * density).toInt(), (8 * density).toInt(), (16 * density).toInt(), (8 * density).toInt())
                minimumHeight = (48 * density).toInt()
                minimumWidth = (64 * density).toInt()
                isFocusable = true
                contentDescription = getString(R.string.home_consult_date,
                    date.format(DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-EC"))))
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = (8 * density).toInt()
                }
                tag = date
                setOnClickListener {
                    fechaSeleccionada = date
                    actualizarSeleccionFechas()
                    cargarMetricasDelDia(date)
                }
            }
            layoutFechas.addView(textView)
        }

        actualizarSeleccionFechas()
    }

    private fun actualizarSeleccionFechas() {
        val today = LocalDate.now(java.time.ZoneId.of("America/Guayaquil"))
        val label = fechaSeleccionada.format(DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("es-EC")))
        view?.findViewById<TextView>(R.id.tvSummaryDate)?.text =
            getString(if (fechaSeleccionada == today) R.string.home_today_date else R.string.home_selected_date, label)
        for (i in 0 until layoutFechas.childCount) {
            val pill = layoutFechas.getChildAt(i) as TextView
            pill.isSelected = pill.tag == fechaSeleccionada
            if (pill.tag == fechaSeleccionada) {
                pill.background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 12 * resources.displayMetrics.density
                    setColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.primary_container))
                    setStroke((1.5 * resources.displayMetrics.density).toInt(), androidx.core.content.ContextCompat.getColor(requireContext(), R.color.primary))
                }
                pill.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.on_primary_container))
                pill.setTypeface(null, android.graphics.Typeface.BOLD)
            } else {
                pill.setBackgroundColor(Color.TRANSPARENT)
                pill.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.ui_header_text))
                pill.setTypeface(null, android.graphics.Typeface.NORMAL)
            }
        }
    }
}
