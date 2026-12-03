package com.example.dajho

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.collectLatest
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
data class DetalleVentaBalanceDto(
    val cantidad: Int? = null,
    val precio_unitario: Double? = null,
    val variante: VarianteSimpleDto? = null,
    val subtotal: Double? = null
)

@Serializable
data class VentaBalanceDto(
    val id: Long? = null,
    val total: Double? = null,
    val fecha_dispositivo: String? = null,
    val detalle_venta: List<DetalleVentaBalanceDto>? = null
)

class BalanceFragment : Fragment() {

    private lateinit var tvBalanceNeto: TextView
    private lateinit var tvTotalIngresos: TextView
    private lateinit var tvTotalEgresos: TextView
    private lateinit var rvMovimientos: RecyclerView
    private lateinit var progressBar: SkeletonLoadingView
    private lateinit var fabAgregarGasto: FloatingActionButton

    private lateinit var balanceAdapter: BalanceAdapter
    private var userNegocioId: Long? = null
    private var balanceJob: Job? = null
    private var allMovements=emptyList<MovimientoDto>()
    private var fromDate: String?=null
    private var toDate: String?=null
    private var method: String?=null
    private var kind: String?=null
    private var person: String?=null
    private var supplier: Long?=null
    private var customer: Long?=null
    private lateinit var filterButton: com.google.android.material.button.MaterialButton

    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        fromDate=state?.getString("from");toDate=state?.getString("to");method=state?.getString("method");kind=state?.getString("kind");person=state?.getString("person")
        supplier=state?.getLong("supplier")?.takeIf {it!=0L}
        customer=state?.getLong("customer")?.takeIf {it!=0L}
    }
    override fun onSaveInstanceState(out:Bundle) {
        super.onSaveInstanceState(out)
        out.putLong("supplier",supplier ?: 0);out.putString("from",fromDate);out.putString("to",toDate);out.putString("method",method);out.putString("kind",kind);out.putString("person",person);out.putLong("customer",customer ?: 0L)
    }
    private fun filterMenu() {
        val initial=Bundle().apply {
            putString("from",fromDate);putString("to",toDate);putString("method",method)
            putString("kind",kind);putString("person",person)
            putString("customer",customer?.toString());putString("supplier",supplier?.toString())
        }
        // Options come from the already-authorized displayed snapshot, with no extra data disclosure.
        fun ids(values:List<Long>,label:String)=listOf("" to "Todos")+values.distinct().sorted().map {it.toString() to "$label #$it"}
        val users=allMovements.mapNotNull {it.usuario_id}.distinct()
        FinancialFiltersSheet.create("Filtros de balance","balance_filters",initial,listOf(
            FinancialFiltersSheet.field("method","Método de pago",listOf("" to "Todos","efectivo" to "Efectivo","transferencia" to "Transferencia","qr" to "QR")),
            FinancialFiltersSheet.field("kind","Ingresos o gastos",listOf("" to "Todos","ingreso" to "Ingresos","egreso" to "Gastos")),
            FinancialFiltersSheet.field("person","Usuario",listOf("" to "Todos")+users.map {it to if(it==BusinessSession.localUserId) "Mi usuario" else "Usuario ${it.take(8)}"}),
            FinancialFiltersSheet.field("customer","Cliente",ids(allMovements.mapNotNull {it.cliente_id},"Cliente")),
            FinancialFiltersSheet.field("supplier","Proveedor",ids(allMovements.mapNotNull {it.proveedor_id},"Proveedor"))
        ),period=true).show(childFragmentManager,"balance_filters")
    }
    private fun applyFilters() {
        val rows=OperationalFilters.balance(allMovements,fromDate,toDate,method,kind,person,customer,supplier)
        filterButton.text=listOfNotNull(fromDate?.let {"Desde $it"},toDate?.let {"Hasta $it"},method,kind,person?.let {"Usuario"},customer?.let {"Cliente"},supplier?.let {"Proveedor"}).joinToString(" · ").ifBlank {"Filtrar balance · Todos los movimientos"}
        renderBalance(OperationalFilters.balanceTotals(rows))
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val root=android.widget.LinearLayout(requireContext()).apply {orientation=android.widget.LinearLayout.VERTICAL}
        filterButton=com.google.android.material.button.MaterialButton(requireContext(),null,com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {text="Filtrar balance";setIconResource(R.drawable.ic_filter);setOnClickListener {filterMenu()}}
        root.addView(filterButton)
        root.addView(inflater.inflate(R.layout.fragment_balance,root,false),android.widget.LinearLayout.LayoutParams(-1,0,1f))
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tvBalanceNeto = view.findViewById(R.id.tvBalanceNeto)
        tvTotalIngresos = view.findViewById(R.id.tvTotalIngresos)
        tvTotalEgresos = view.findViewById(R.id.tvTotalEgresos)
        rvMovimientos = view.findViewById(R.id.rvMovimientos)
        progressBar = view.findViewById<SkeletonLoadingView>(R.id.progressBar).apply { shape=SkeletonLoadingView.Shape.MOVEMENTS }
        fabAgregarGasto = view.findViewById(R.id.fabAgregarGasto)

        fun actualizarAccionesAdministrativas() {
            fabAgregarGasto.visibility =
                if ((activity as? HomeActivity)?.esPropietario() == true) View.VISIBLE else View.GONE
        }

        actualizarAccionesAdministrativas()
        parentFragmentManager.setFragmentResultListener(
            HomeActivity.RESULTADO_ROL,
            viewLifecycleOwner
        ) { _, _ ->
            actualizarAccionesAdministrativas()
        }

        childFragmentManager.setFragmentResultListener("balance_filters",viewLifecycleOwner) {_,data ->
            fromDate=data.getString("from");toDate=data.getString("to");method=data.getString("method")
            kind=data.getString("kind");person=data.getString("person")
            customer=data.getString("customer")?.toLongOrNull();supplier=data.getString("supplier")?.toLongOrNull()
            applyFilters()
        }
        balanceAdapter = BalanceAdapter { movimiento ->
            DetalleVentaBottomSheet.create(SaleDetail.fromMovement(movimiento), userNegocioId)
                .show(childFragmentManager, "DetalleVentaBottomSheet")
        }
        rvMovimientos.layoutManager = LinearLayoutManager(requireContext())
        rvMovimientos.adapter = balanceAdapter
        view.findViewById<View>(R.id.btnReintentarCarga).setOnClickListener { cargarDatosBalance() }

        // Escuchar cuando se guarde un nuevo gasto para recargar
        childFragmentManager.setFragmentResultListener("request_balance_actualizado", viewLifecycleOwner) { _, _ ->
            cargarDatosBalance()
        }

        fabAgregarGasto.setOnClickListener {
            if ((activity as? HomeActivity)?.esPropietario() != true) return@setOnClickListener

            val negocioId = userNegocioId
            if (negocioId != null) {
                GastoBottomSheet(negocioId)
                    .show(childFragmentManager, "GastoBottomSheet")
            } else {
                AppFeedback.makeText(requireContext(), "Cargando negocio...", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.INFO).show()
            }
        }

        parentFragmentManager.setFragmentResultListener(HomeActivity.RESULTADO_CONEXION, viewLifecycleOwner) { _, _ -> cargarDatosBalance() }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                SyncManager.changes.collectLatest { cargarDatosBalance() }
            }
        }
    }

    private suspend fun getNegocioId(): Long? = BusinessSession.current()?.negocio_id

    private fun mostrarBalance(display: BalanceDisplay) {
        allMovements=display.balance.movimientos
        applyFilters()
        view?.findViewById<TextView>(R.id.tvResumenPendientes)?.apply {
            text=if(display.localOnly) "Solo operaciones locales. Conéctate para obtener el balance completo."
                else "Incluye cobros y gastos guardados en este dispositivo. Los fiados se reflejan al cobrar; revisa el estado de cada movimiento."
            visibility=if(display.localOnly || display.hasLocal) View.VISIBLE else View.GONE
        }
    }
    private fun renderBalance(balance:BalanceNegocioDto) {
        balanceAdapter.updateList(balance.movimientos)
        view?.findViewById<TextView>(R.id.tvEstadoBalance)?.apply {
            text=if(fromDate!=null || toDate!=null || method!=null || kind!=null || person!=null || customer!=null || supplier!=null) "No hay movimientos para estos filtros." else getString(R.string.ui_balance_empty)
            visibility = if (balance.movimientos.isEmpty()) View.VISIBLE else View.GONE
        }
        tvTotalIngresos.text = "$${String.format(Locale.US, "%.2f", balance.ingresos)}"
        tvTotalEgresos.text = "$${String.format(Locale.US, "%.2f", balance.egresos)}"
        tvBalanceNeto.text = "$${String.format(Locale.US, "%.2f", balance.ingresos - balance.egresos)}"
    }

    private fun mostrarBalanceNoDisponible() {
        if (balanceAdapter.itemCount == 0) {
            view?.findViewById<TextView>(R.id.tvEstadoBalance)?.apply {
                setText(R.string.ui_balance_unavailable)
                visibility = View.VISIBLE
            }
            view?.findViewById<View>(R.id.btnReintentarCarga)?.visibility = View.VISIBLE
        } else {
            AppFeedback.makeText(context, R.string.ui_balance_unavailable, AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
        }
    }

    private fun cargarDatosBalance() {
        balanceJob?.cancel()
        balanceJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                val negocioId = userNegocioId ?: getNegocioId() ?: return@launch
                userNegocioId = negocioId
                val ctx = requireContext().applicationContext
                val owner = SyncManager.ownerFor(negocioId)
                cacheFirstLoad(
                    local = { BalanceRepository.cached(ctx, negocioId, owner) },
                    online = { ctx.hasInternetConnection() },
                    remote = { BalanceRepository.load(ctx, negocioId, owner) }
                ).collect { state ->
                    if (BusinessSession.selectedId != negocioId || BusinessSession.localUserId != owner) return@collect
                    progressBar.visibility = if (state.initialLoading) View.VISIBLE else View.GONE
                    state.value?.let(::mostrarBalance)
                    if (state.value == null && !state.refreshing) mostrarBalanceNoDisponible()
                    if (state.error != null && state.value != null) mostrarBalanceNoDisponible()
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.e("BalanceFragment", "Error al cargar balance: " + e.userMessage())
                mostrarBalanceNoDisponible()
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }
}
