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

    private fun cargarDeudas() {
        viewLifecycleOwner.lifecycleScope.launch {
            view?.findViewById<View>(R.id.progressCargaLista)?.visibility = View.VISIBLE
            view?.findViewById<View>(R.id.btnReintentarCarga)?.visibility = View.GONE
            view?.findViewById<View>(R.id.tvEstadoVacio)?.visibility = View.GONE
            try {
                val negocioId = userNegocioId ?: getNegocioId()
                if (negocioId == null) {
                    AppFeedback.makeText(requireContext(), "No se pudo identificar tu negocio. Vuelve a Inicio y comprueba tu acceso.", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                    return@launch
                }

                val deudasRaw = CustomerRepository.debts(negocioId, context = requireContext())
                mostrarDeudas(deudasRaw)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.e("DeudasFragment", "Error al cargar deudas: " + e.userMessage())
                if (deudaAdapter.itemCount == 0) {
                    view?.findViewById<android.widget.TextView>(R.id.tvEstadoVacio)?.apply {
                        setText(R.string.ui_debts_error)
                        visibility = View.VISIBLE
                    }
                    view?.findViewById<View>(R.id.btnReintentarCarga)?.visibility = View.VISIBLE
                } else {
                    AppFeedback.makeText(context, R.string.ui_debts_error, AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
                }
            } finally {
                view?.findViewById<View>(R.id.progressCargaLista)?.visibility = View.GONE
            }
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
