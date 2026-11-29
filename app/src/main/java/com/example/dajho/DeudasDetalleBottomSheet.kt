package com.example.dajho

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import java.util.Locale
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class DeudasDetalleBottomSheet() : BottomSheetDialogFragment() {
    constructor(clienteNombre: String, listaDeudas: List<DeudaDto>) : this() {
        arguments = android.os.Bundle().apply {
            putString("clienteNombre", ScreenArgs.json.encodeToString(clienteNombre))
            putString("listaDeudas", ScreenArgs.json.encodeToString(listaDeudas))
        }
    }
    private val clienteNombre: String get() = ScreenArgs.json.decodeFromString(requireArguments().getString("clienteNombre")!!)
    private val listaDeudas: List<DeudaDto> get() = ScreenArgs.json.decodeFromString(requireArguments().getString("listaDeudas")!!)


    private lateinit var tvClienteTitulo: TextView
    private lateinit var rvDeudasDetalle: RecyclerView
    private lateinit var tvTotalDeuda: TextView
    private lateinit var btnRegistrarAbono: MaterialButton

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.bottom_sheet_detalle_deudas, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tvClienteTitulo = view.findViewById(R.id.tvClienteTitulo)
        rvDeudasDetalle = view.findViewById(R.id.rvDeudasDetalle)
        tvTotalDeuda = view.findViewById(R.id.tvTotalDeuda)
        btnRegistrarAbono = view.findViewById(R.id.btnRegistrarAbono)

        tvClienteTitulo.text = "Historial de $clienteNombre"

        val adapter = DeudaDetalleAdapter(listaDeudas)
        rvDeudasDetalle.layoutManager = LinearLayoutManager(requireContext())
        rvDeudasDetalle.adapter = adapter

        val totalSaldo = listaDeudas.sumOf { it.saldo ?: it.monto_original ?: 0.0 }
        tvTotalDeuda.text = "$${String.format(Locale.US, "%.2f", totalSaldo)}"

        val btnVerHistorialCompras = view.findViewById<MaterialButton>(R.id.btnVerHistorialCompras)
        btnVerHistorialCompras?.setOnClickListener {
            val businessId = BusinessSession.selectedId ?: 0L
            val cId = listaDeudas.firstOrNull()?.cliente_id ?: 0L
            HistorialComprasClienteBottomSheet(businessId, cId, clienteNombre).show(childFragmentManager, "HistorialComprasClienteBottomSheet")
        }

        // Botón Recordatorio por WhatsApp
        val container = rvDeudasDetalle.parent as? android.widget.LinearLayout
        if (container != null && totalSaldo > 0) {
            val btnWhatsapp = MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = "Recordatorio por WhatsApp"
                setIconResource(R.drawable.ic_catalog)
                textSize = 14f
                cornerRadius = (12 * resources.displayMetrics.density).toInt()
                strokeColor = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(context, R.color.sale_outline))
                setTextColor(androidx.core.content.ContextCompat.getColor(context, R.color.text_primary))
                iconTint = android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(context, R.color.text_primary))
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (8 * resources.displayMetrics.density).toInt() }
                setOnClickListener {
                    val negocioNombre = (activity as? HomeActivity)?.findViewById<TextView>(R.id.tvBusinessName)?.text?.toString()?.replace(" ▾", "")?.trim() ?: "DAJHO"
                    val phone = listaDeudas.firstOrNull()?.cliente?.telefono
                    val cantDeudas = listaDeudas.count { (it.estado ?: "").lowercase(Locale.ROOT) != "pagado" }
                    val msg = "Hola $clienteNombre, te saludamos de $negocioNombre. Te compartimos el resumen de tu cuenta: tienes un saldo pendiente de $${String.format(Locale.US, "%.2f", totalSaldo)} por $cantDeudas deuda(s) registrada(s). ¡Agradecemos tu preferencia!"
                    WhatsappHelper.send(requireContext(), phone, msg)
                }
            }
            container.addView(btnWhatsapp, container.indexOfChild(btnVerHistorialCompras))
        }

        container?.addView(MaterialButton(requireContext(),null,com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text="Historial de abonos"
            setOnClickListener {showPaymentHistory()}
        })
        btnRegistrarAbono.isEnabled=totalSaldo>0
        btnRegistrarAbono.setOnClickListener {
            com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle("Método de pago")
                .setItems(arrayOf("Efectivo", "Transferencia", "QR")) { _, method ->
                    val metodoStr = listOf("efectivo","transferencia","qr")[method]
                    val fields = mutableListOf(FormField("Monto del abono ($)", String.format(Locale.US, "%.2f", totalSaldo), numeric = true))
                    if (method != 0) fields.add(FormField("Referencia de pago"))

                    val requestId = java.util.UUID.randomUUID().toString()
                    showForm("Registrar Abono a $clienteNombre", fields, {
                        parentFragmentManager.setFragmentResult("deudas_actualizadas", Bundle.EMPTY)
                        dismiss()
                    }) { values ->
                        val amount = Money.amount(values[0])
                        val maxDecimal = Money.decimal(totalSaldo)
                        require(amount.signum() > 0 && amount <= maxDecimal) {
                            "El monto del abono debe ser mayor que cero y no superar el saldo total de $${String.format(Locale.US, "%.2f", totalSaldo)}"
                        }
                        val ref = if (method != 0) values.getOrNull(1).orEmpty().trim() else ""
                        if (method != 0) require(ref.isNotBlank()) { "Referencia requerida" }

                        val clientId = requireNotNull(listaDeudas.firstOrNull()?.cliente_id) { "No se pudo identificar al cliente" }
                        require(listaDeudas.all { it.cliente_id == clientId }) { "Las deudas corresponden a distintos clientes" }
                        val negocioId = BusinessSession.requireId(requireContext())

                        val params = buildJsonObject {
                            put("p_negocio", negocioId)
                            put("p_cliente", clientId)
                            put("p_solicitud", requestId)
                            put("p_monto", Money.json(amount))
                            put("p_metodo", metodoStr)
                            put("p_referencia", ref.takeIf { it.isNotBlank() })
                        }

                        val db=DajhoDatabase.getInstance(requireContext())
                        val account=SyncManager.ownerFor(negocioId)
                        if(metodoStr=="efectivo" && requireContext().hasInternetConnection() && !db.hasSharedPending(negocioId,PendingResource.CASH)) CashRegisterRepository.refresh(requireContext(),negocioId,account)
                        // Local update & offline queueing
                        require(SyncManager.ownerFor(negocioId)==account) {"La cuenta cambió"}
                        db.saveCustomerPaymentLocal(negocioId, account, params, requestId)
                        SyncManager.notifyChanged()
                        SyncManager.triggerSync(requireContext())
                    }
                }.show()
        }
    }

    private fun showPaymentHistory() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val business=BusinessSession.requireId(requireContext())
                val client=requireNotNull(listaDeudas.firstOrNull()?.cliente_id)
                val db=DajhoDatabase.getInstance(requireContext());val cacheKey="abonos_cliente_$client"
                val cached=db.getGestionItems(business,cacheKey)
                val rows=if(requireContext().hasInternetConnection()) {
                    val value=SupabaseModule.client.postgrest.rpc("historial_abonos_cliente",buildJsonObject {put("p_negocio",business);put("p_cliente",client)}).decodeAs<JsonArray>()
                    db.saveGestionItems(business,cacheKey,value.toString());value
                } else cached?.let {ScreenArgs.json.parseToJsonElement(it).jsonArray} ?: error("Conéctate para cargar el historial por primera vez")
                val message=if(rows.isEmpty()) "No hay abonos confirmados." else rows.joinToString("\n\n") {element ->
                    val row=element.jsonObject
                    "${DajhoDateFormatter.format(row.str("fecha"))} · ${row.str("metodo")}\n$${row.str("monto")} · ${row.str("referencia").ifBlank {"Sin referencia"}}"
                }
                com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext()).setTitle("Abonos de $clienteNombre")
                    .setMessage(message+"\n\nSincronización automática al conectar a Internet.").setPositiveButton("Cerrar",null).show()
            } catch(e:Exception) {
                if(e is kotlinx.coroutines.CancellationException) throw e
                AppFeedback.makeText(requireContext(),e.userMessage("cargar los abonos"),AppFeedback.LENGTH_LONG,AppFeedback.Kind.ERROR).show()
            }
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        dialog.setOnShowListener { dialogInterface ->
            val bottomSheetDialog = dialogInterface as BottomSheetDialog
            val bottomSheet = bottomSheetDialog.findViewById<View>(
                com.google.android.material.R.id.design_bottom_sheet
            )
            bottomSheet?.let { sheet ->
                val behavior = BottomSheetBehavior.from(sheet)
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                behavior.skipCollapsed = true
            }
        }
        return dialog
    }
}
