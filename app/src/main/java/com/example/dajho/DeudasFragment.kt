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
    private lateinit var debtSummary: android.widget.TextView
    override fun onSaveInstanceState(out:Bundle) {super.onSaveInstanceState(out);out.putString("debt_query",query);out.putInt("debt_aging",aging)}

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        query=savedInstanceState?.getString("debt_query").orEmpty();aging=savedInstanceState?.getInt("debt_aging") ?: 0
        val root=android.widget.LinearLayout(requireContext()).apply {orientation=android.widget.LinearLayout.VERTICAL;setPadding(16,0,16,0)}
        val search=com.google.android.material.textfield.TextInputEditText(requireContext()).apply {hint="Buscar cliente o teléfono";setText(query);isSingleLine=true}
        val box=com.google.android.material.textfield.TextInputLayout(requireContext());box.addView(search);root.addView(box)
        search.addTextChangedListener(object:android.text.TextWatcher {
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
            override fun afterTextChanged(s:android.text.Editable?) {query=s.toString();renderDebts()}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) {}
        })
        root.addView(com.google.android.material.button.MaterialButton(requireContext(),null,com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            val labels=arrayOf("Todas las deudas","Vencidas","Vencen en 7 días","Sin vencimiento")
            text=labels[aging]
            setOnClickListener {com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext()).setTitle("Vencimiento").setItems(labels) {_,i ->aging=i;text=labels[i];renderDebts()}.show()}
        })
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
                        val rows=db.getDeudas(business)
                        if(rows.isNotEmpty() || db.retailCache(owner,business,"debts_loaded")!=null) rows else null
                    },
                    online={ctx.hasInternetConnection()},
                    remote={
                        val rows=CustomerRepository.debts(business,ctx)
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
                debtSummary.text="Saldo: ${"$"+Money.decimal(deudasRaw.sumOf {it.saldo ?: 0.0}).toPlainString()} · ${deudasRaw.size} deudas"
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
                    setText(R.string.ui_debts_empty)
                    visibility = if (deudasAgrupadas.isEmpty()) View.VISIBLE else View.GONE
                }

    }
}
