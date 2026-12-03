package com.example.dajho

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class DeudasFragment : Fragment() {

    private lateinit var rvDeudas: RecyclerView
    private lateinit var deudaAdapter: DeudaAdapter
    private var userNegocioId: Long? = null
    private var allDebts=emptyList<DeudaDto>()
    private var query=""
    private var aging=0
    private lateinit var filterButton:com.google.android.material.button.MaterialButton
    private lateinit var debtSummary: android.widget.TextView
    override fun onSaveInstanceState(out:Bundle) {super.onSaveInstanceState(out);out.putString("debt_query",query);out.putInt("debt_aging",aging)}

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        if(savedInstanceState!=null) {query=savedInstanceState.getString("debt_query").orEmpty();aging=savedInstanceState.getInt("debt_aging").coerceIn(0,5)}
        val root=android.widget.LinearLayout(requireContext()).apply {orientation=android.widget.LinearLayout.VERTICAL;setPadding(16,0,16,0)}
        val search=com.google.android.material.textfield.TextInputEditText(requireContext()).apply {hint="Buscar cliente o teléfono";setText(query);isSingleLine=true}
        val box=com.google.android.material.textfield.TextInputLayout(requireContext());box.addView(search);root.addView(box)
        search.addTextChangedListener(object:android.text.TextWatcher {
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
            override fun afterTextChanged(s:android.text.Editable?) {query=s.toString();renderDebts()}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) {}
        })
        filterButton=com.google.android.material.button.MaterialButton(requireContext(),null,com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text="Estado: ${OperationalFilters.debtLabels[aging]}"
            setOnClickListener {FinancialFiltersSheet.debt("Filtros de cuentas por cobrar","receivable_filters",aging).show(childFragmentManager,"receivable_filters")}
        }
        filterButton.setIconResource(R.drawable.ic_filter)
        root.addView(filterButton)
        debtSummary=android.widget.TextView(requireContext()).apply {setPadding(16,16,16,16)};root.addView(debtSummary)
        root.addView(inflater.inflate(R.layout.fragment_deudas,root,false),android.widget.LinearLayout.LayoutParams(-1,0,1f))
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        rvDeudas = view.findViewById(R.id.rvDeudas)

        deudaAdapter = DeudaAdapter { deudaAgrupada ->
            val detalleBottomSheet = DeudasDetalleBottomSheet(
                clienteNombre = deudaAgrupada.clienteNombre,
                listaDeudas = deudaAgrupada.listaDeudasIndividuales
            )
            detalleBottomSheet.show(childFragmentManager, "DeudasDetalleBottomSheet")
        }

        rvDeudas.layoutManager = LinearLayoutManager(requireContext())
        rvDeudas.adapter = deudaAdapter
        view.findViewById<View>(R.id.btnReintentarCarga).setOnClickListener { cargarDeudas() }

        childFragmentManager.setFragmentResultListener("receivable_filters",viewLifecycleOwner) {_,data ->
            aging=data.getString("aging")?.toIntOrNull()?.takeIf {it in 0..5} ?: 0
            filterButton.text="Estado: ${OperationalFilters.debtLabels[aging]}${if(aging!=0) " · Filtro activo" else ""}"
            renderDebts()
        }
        childFragmentManager.setFragmentResultListener("deudas_actualizadas", viewLifecycleOwner) { _, _ -> cargarDeudas() }
        parentFragmentManager.setFragmentResultListener(HomeActivity.RESULTADO_CONEXION, viewLifecycleOwner) { _, _ -> cargarDeudas() }
        cargarDeudas()
    }

    private suspend fun getNegocioId(): Long? = BusinessSession.current()?.negocio_id

    private var loadJob: kotlinx.coroutines.Job? = null
    private fun cargarDeudas() {
        loadJob?.cancel()
        loadJob=viewLifecycleOwner.lifecycleScope.launch {
            val skeleton=view?.findViewById<SkeletonLoadingView>(R.id.progressCargaLista)
            skeleton?.shape=SkeletonLoadingView.Shape.DEBTS
            try {
                val business=getNegocioId() ?: error("Selecciona un negocio")
                userNegocioId=business
                val owner=SyncManager.ownerFor(business)
                val ctx=requireContext().applicationContext
                val db=DajhoDatabase.getInstance(ctx)
                cacheFirstLoad(
                    local={
                        val rows=DebtHistoryRepository.cached(db,owner,business)
                        if(rows.isNotEmpty() || db.retailCache(owner,business,"debts_loaded")!=null) rows else null
                    },
                    online={ctx.hasInternetConnection()},
                    remote={
                        val rows=DebtHistoryRepository.load(ctx,business,owner)
                        require(SyncManager.ownerFor(business)==owner) { "La cuenta cambió" }
                        db.saveRetailCache(owner,business,"debts_loaded","true")
                        rows
                    }
                ).collect { state ->
                    if(BusinessSession.selectedId!=business || BusinessSession.localUserId!=owner) return@collect
                    skeleton?.visibility=if(state.initialLoading) View.VISIBLE else View.GONE
                    state.value?.let(::mostrarDeudas)
                    if(state.statusText().isNotBlank()) debtSummary.text=state.statusText()
                    view?.findViewById<View>(R.id.btnReintentarCarga)?.visibility=if(state.error!=null || state.value==null&&!state.refreshing) View.VISIBLE else View.GONE
                    if(state.value==null) view?.findViewById<android.widget.TextView>(R.id.tvEstadoVacio)?.apply {
                        text=state.statusText();visibility=if(state.initialLoading) View.GONE else View.VISIBLE
                    }
                }
            } catch(e:Exception) {
                if(e is kotlinx.coroutines.CancellationException) throw e
                debtSummary.text=e.userMessage()
            } finally { skeleton?.visibility=View.GONE }
        }
    }

    private fun mostrarDeudas(deudasRaw: List<DeudaDto>) {allDebts=deudasRaw;renderDebts()}
    private fun renderDebts() {
                if(!::deudaAdapter.isInitialized) return
                val deudasRaw=OperationalFilters.debts(allDebts,query,aging)
                val complete=BusinessSession.localUserId?.let {owner ->userNegocioId?.let {business ->
                    DebtHistoryRepository.completeCache(DajhoDatabase.getInstance(requireContext()),owner,business)
                }}==true
                val pending=userNegocioId?.let {DajhoDatabase.getInstance(requireContext()).hasSharedPending(it,PendingResource.DEBTS)}==true
                debtSummary.text="Saldo: ${"$"+Money.decimal(deudasRaw.sumOf {it.saldo ?: 0.0}).toPlainString()} · ${deudasRaw.size} deudas"+
                    (if(pending) "\nDatos locales · Hay operaciones pendientes de sincronizar." else "")+
                    (if(!complete && aging in setOf(4,5)) "\nHistorial incompleto · Conéctate para cargar las cuentas pagadas." else "")
                // Agrupar por cliente_id
                val deudasAgrupadas = deudasRaw.groupBy { it.cliente_id }.map { (clienteId, fiadosCliente) ->
                    val primerCliente = fiadosCliente.firstOrNull()?.cliente
                    val saldoSumado = fiadosCliente.sumOf { it.saldo ?: it.monto_original ?: 0.0 }
                    DeudaClienteAgrupadaDto(
                        clienteId = clienteId,
                        clienteNombre = primerCliente?.nombre ?: "Cliente",
                        clienteTelefono = primerCliente?.telefono ?: "Sin número",
                        saldoTotal = saldoSumado,
                        cantidadDeudas = fiadosCliente.size,
                        listaDeudasIndividuales = fiadosCliente
                    )
                }

                deudaAdapter.updateList(deudasAgrupadas)

                view?.findViewById<android.widget.TextView>(R.id.tvEstadoVacio)?.apply {
                    text=if(query.isNotBlank() || aging!=0) "No hay cuentas por cobrar para estos filtros." else getString(R.string.ui_debts_empty)
                    visibility = if (deudasAgrupadas.isEmpty()) View.VISIBLE else View.GONE
                }

    }
}
