package com.example.dajho

import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString

import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.Locale
import kotlinx.serialization.json.JsonObject

class CobroBottomSheet() : BottomSheetDialogFragment() {
    constructor(totalOriginal: Double, listaCarrito: List<ItemCarritoDto>) : this() {
        arguments = android.os.Bundle().apply {
            putString("totalOriginal", ScreenArgs.json.encodeToString(totalOriginal))
            putString("listaCarrito", ScreenArgs.json.encodeToString(listaCarrito))
        }
    }
    private val freeConcept: String? get()=arguments?.getString("free_concept")
    private fun baseTotal()=if(freeConcept!=null) Money.decimal(totalOriginal) else Money.total(listaCarrito)
    private val totalOriginal: Double get() = ScreenArgs.json.decodeFromString(requireArguments().getString("totalOriginal")!!)
    private val listaCarrito: List<ItemCarritoDto> get() = ScreenArgs.json.decodeFromString(requireArguments().getString("listaCarrito")!!)


    private lateinit var tvTotalOriginal: TextView
    private lateinit var etDescuento: TextInputEditText
    private lateinit var tvTotalFinal: TextView

    private lateinit var btnEfectivo: MaterialButton
    private lateinit var btnTransferencia: MaterialButton
    private lateinit var btnFiado: MaterialButton

    private lateinit var layoutEfectivo: LinearLayout
    private lateinit var etMontoRecibido: TextInputEditText
    private lateinit var tvCambio: TextView

    private lateinit var layoutReferencia: LinearLayout
    private lateinit var etReferencia: TextInputEditText

    private lateinit var layoutFiado: LinearLayout
    private lateinit var btnSeleccionarCliente: MaterialButton

    private lateinit var btnConfirmarVenta: MaterialButton

    private var saleRequestId = ""
    private var saleDeviceDate = ""
    private var saleBranch:Long?=null
    private var saleOwner:String?=null
    override fun onCreate(state:Bundle?) {super.onCreate(state);saleBranch=state?.getLong("sale_branch")?.takeIf {it>0};userNegocioId=state?.getLong("sale_business")?.takeIf {it>0};saleOwner=state?.getString("sale_owner")}

    private lateinit var internalNote:TextInputEditText
    private var buyerWarningAccepted = false
    private val splitPayments = mutableListOf<PaymentPart>()
    private lateinit var splitSummary: TextView
    private lateinit var qrButton: MaterialButton
    private lateinit var mixedButton: MaterialButton
    private lateinit var etNotaPreimpresa: TextInputEditText
    private lateinit var etIdentificacionComprador: TextInputEditText

    private var metodoPagoSeleccionado: String = "Efectivo"
    private var totalCalculado: Double = 0.0

    private var clienteSeleccionadoId: Long? = null
    private var clienteSeleccionadoNombre: String? = null
    private var userNegocioId: Long? = null
    private lateinit var etAbonoInicial: android.widget.EditText
    private lateinit var etVencimiento: android.widget.EditText

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return fixedRetailFooter(inflater.inflate(R.layout.bottom_sheet_cobro, container, false),R.id.btnConfirmarVenta)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tvTotalOriginal = view.findViewById(R.id.tvTotalOriginal)
        etDescuento = view.findViewById(R.id.etDescuento)
        tvTotalFinal = view.findViewById(R.id.tvTotalFinal)

        btnEfectivo = view.findViewById(R.id.btnEfectivo)
        btnTransferencia = view.findViewById(R.id.btnTransferencia)
        btnFiado = view.findViewById(R.id.btnFiado)

        layoutEfectivo = view.findViewById(R.id.layoutEfectivo)
        etMontoRecibido = view.findViewById(R.id.etMontoRecibido)
        tvCambio = view.findViewById(R.id.tvCambio)

        layoutReferencia = view.findViewById(R.id.layoutReferencia)
        etReferencia = view.findViewById(R.id.etReferencia)

        layoutFiado = view.findViewById(R.id.layoutFiado)
        btnSeleccionarCliente = view.findViewById(R.id.btnSeleccionarCliente)
        etAbonoInicial = android.widget.EditText(requireContext()).apply {
            hint = "Abono inicial en efectivo (opcional)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            id = R.id.etAbonoInicial
        }
        etVencimiento = android.widget.EditText(requireContext()).apply {
            hint = "Vencimiento AAAA-MM-DD (opcional)"; id = R.id.etVencimientoFiado
        }
        layoutFiado.addView(etAbonoInicial)
        layoutFiado.addView(etVencimiento)
        metodoPagoSeleccionado = savedInstanceState?.getString("metodo") ?: "Efectivo"
        clienteSeleccionadoId = savedInstanceState?.getLong("cliente")?.takeIf { it > 0 } ?: arguments?.getLong("document_client")?.takeIf {it>0}
        clienteSeleccionadoNombre = savedInstanceState?.getString("cliente_nombre") ?: arguments?.getString("document_client_name")
        clienteSeleccionadoNombre?.let { btnSeleccionarCliente.text = "Cliente: $it" }

        btnConfirmarVenta = view.findViewById(R.id.btnConfirmarVenta)

        // Cargar negocio_id
        btnConfirmarVenta.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
            val currentBusiness=getNegocioId();require(userNegocioId==null || userNegocioId==currentBusiness) {"El negocio cambió. Abre un cobro nuevo"}
            userNegocioId = currentBusiness
            currentBusiness?.let {val owner=SyncManager.ownerFor(it);require(saleOwner==null || saleOwner==owner) {"La cuenta cambió. Abre un cobro nuevo"};saleOwner=owner}
            if (userNegocioId == null) return@launch
            val chosen=StockBranchRepository.ensureSelected(requireContext(),userNegocioId!!)
            val cartBranches=listaCarrito.mapNotNull {it.variante.sucursal_id}.distinct()
            require(cartBranches.size<=1 && (cartBranches.isEmpty() || cartBranches.single()==chosen.id)) {"Los productos son de otra sucursal. Vuelve al carrito"}
            require(saleBranch==null || saleBranch==chosen.id) {"La sucursal cambió. Vuelve a abrir el cobro"};saleBranch=chosen.id
            btnConfirmarVenta.isEnabled = true
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                AppFeedback.makeText(context, e.userMessage("registrar la venta"), AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
            }
        }

        // Inicializar total y estilos por defecto
        tvTotalOriginal.text = "$${String.format(Locale.US, "%.2f", totalOriginal)}"
        recalcularTotalFinal()
        seleccionarMetodo(metodoPagoSeleccionado)

        // Recalcular total al ingresar descuento
        etDescuento.doAfterTextChanged {
            recalcularTotalFinal()
        }

        // Recalcular cambio al ingresar monto recibido
        etMontoRecibido.doAfterTextChanged {
            recalcularCambio()
        }

        // Selección de Métodos de Pago
        btnEfectivo.setOnClickListener { seleccionarMetodo("Efectivo") }
        btnTransferencia.text="Transferencia"
        btnTransferencia.setOnClickListener { seleccionarMetodo("Transferencia / QR") }
        btnFiado.setOnClickListener { seleccionarMetodo("Fiado") }

        // Seleccionar cliente mediante ClientesBottomSheet
        btnSeleccionarCliente.setOnClickListener {
            abrirBottomSheetClientes()
        }

        configureOperationalCheckout(view, savedInstanceState)
        if(freeConcept!=null) {etDescuento.setText("0");etDescuento.isEnabled=false;tvTotalOriginal.contentDescription="Venta libre: $freeConcept"}
        btnConfirmarVenta.setOnClickListener {
            confirmarVenta()
        }
    }

    private suspend fun getNegocioId(): Long? = BusinessSession.current()?.negocio_id

    private fun abrirBottomSheetClientes() {
        viewLifecycleOwner.lifecycleScope.launch {
            val negocioId = userNegocioId ?: getNegocioId()
            if (negocioId == null) {
                AppFeedback.makeText(requireContext(), "No se pudo identificar tu negocio. Vuelve a Inicio y comprueba tu acceso.", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                return@launch
            }

            childFragmentManager.setFragmentResultListener("request_cliente_seleccionado", viewLifecycleOwner) { _, bundle ->
                val id = bundle.getLong("cliente_id", -1L)
                val nombre = bundle.getString("cliente_nombre", "")
                if (id != -1L) {
                    clienteSeleccionadoId = id
                    clienteSeleccionadoNombre = nombre
                    btnSeleccionarCliente.text = "Cliente: $nombre"
                }
            }

            val clientesBottomSheet = ClientesBottomSheet(negocioId)
            clientesBottomSheet.show(childFragmentManager, "ClientesBottomSheet")
        }
    }

    private fun recalcularTotalFinal() {
        val descuentoStr = etDescuento.text.toString().trim()
        val descuento = descuentoStr.toDoubleOrNull() ?: 0.0
        totalCalculado = (baseTotal() - Money.decimal(descuento)).max(java.math.BigDecimal.ZERO).toDouble()
        tvTotalFinal.text = "$${String.format(Locale.US, "%.2f", totalCalculado)}"
        recalcularCambio()
    }

    private fun recalcularCambio() {
        val recibidoStr = etMontoRecibido.text.toString().trim()
        val recibido = recibidoStr.toDoubleOrNull() ?: 0.0
        val cambio = (recibido - totalCalculado).coerceAtLeast(0.0)
        tvCambio.text = "Cambio: $${String.format(Locale.US, "%.2f", cambio)}"
    }

    private fun seleccionarMetodo(metodo: String) {
        metodoPagoSeleccionado = metodo
        actualizarEstilosBotones(metodo)
        updateSplitSummary()

        when (metodo) {
            "Mixto" -> {
                layoutEfectivo.visibility = View.GONE
                layoutReferencia.visibility = View.GONE
                layoutFiado.visibility = View.GONE
            }
            "Efectivo" -> {
                layoutEfectivo.visibility = View.VISIBLE
                layoutReferencia.visibility = View.GONE
                layoutFiado.visibility = View.GONE
            }
            "Transferencia", "QR", "Transferencia / QR" -> {
                layoutEfectivo.visibility = View.GONE
                layoutReferencia.visibility = View.VISIBLE
                layoutFiado.visibility = View.GONE
            }
            "Fiado" -> {
                layoutEfectivo.visibility = View.GONE
                layoutReferencia.visibility = View.GONE
                layoutFiado.visibility = View.VISIBLE
            }
        }
    }

    private fun actualizarEstilosBotones(metodoSeleccionado: String) {
        val colorSelected = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.treinta_green)
        val colorWhite = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.white)
        val colorGrayText = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary)
        val colorGrayStroke = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_outline)
        val colorTransparent = Color.TRANSPARENT

        val botones = mapOf(
            "Efectivo" to btnEfectivo,
            "Transferencia / QR" to btnTransferencia,
            "Fiado" to btnFiado
        )

        botones.forEach { (metodo, btn) ->
            btn.isCheckable = true
            btn.isChecked = metodo == metodoSeleccionado
            if (metodo == metodoSeleccionado) {
                btn.backgroundTintList = ColorStateList.valueOf(colorSelected)
                btn.setTextColor(colorWhite)
                btn.strokeColor = ColorStateList.valueOf(colorSelected)
            } else {
                btn.backgroundTintList = ColorStateList.valueOf(colorTransparent)
                btn.setTextColor(colorGrayText)
                btn.strokeColor = ColorStateList.valueOf(colorGrayStroke)
            }
        }
    }

    private fun confirmarVenta() {
        val total=runCatching {baseTotal()-Money.amount(etDescuento.text.toString().ifBlank {"0"})}.getOrNull()
        if(total==null || total.signum()<=0 || total>baseTotal()) {
            AppFeedback.makeText(requireContext(),"Revisa el total y el descuento",AppFeedback.LENGTH_LONG,AppFeedback.Kind.ERROR).show();return
        }
        val parts=try {
            when(metodoPagoSeleccionado) {
                "Mixto" -> splitPayments.toList()
                "Fiado" -> {
                    val initial=Money.amount(etAbonoInicial.text.toString().ifBlank {"0"})
                    require(initial.signum()>=0 && initial<total) {"El abono inicial debe ser menor al total"}
                    buildList {
                        if(initial.signum()>0) add(PaymentPart("efectivo",initial.toPlainString()))
                        add(PaymentPart("fiado",(total-initial).toPlainString(),dueDate=etVencimiento.text.toString().trim().ifBlank {null}))
                    }
                }
                "Efectivo" -> {
                    require(Money.amount(etMontoRecibido.text.toString().ifBlank {"0"})>=total) {"El efectivo recibido no cubre el total"}
                    listOf(PaymentPart("efectivo",total.toPlainString()))
                }
                "QR" -> listOf(PaymentPart("qr",total.toPlainString(),etReferencia.text.toString()))
                else -> listOf(PaymentPart("transferencia",total.toPlainString(),etReferencia.text.toString()))
            }
        } catch(error:Exception) {
            AppFeedback.makeText(requireContext(),error.message ?: "Revisa los pagos",AppFeedback.LENGTH_LONG,AppFeedback.Kind.ERROR).show();return
        }
        val payments=try {PaymentDraft.validate(total,parts,clienteSeleccionadoId,java.time.LocalDate.parse(saleDeviceDate.take(10)))} catch(error:Exception) {
            AppFeedback.makeText(requireContext(),error.message ?: "Revisa los pagos",AppFeedback.LENGTH_LONG,AppFeedback.Kind.ERROR).show();return
        }
        val note=etNotaPreimpresa.text.toString().trim()
        if(note.isNotBlank() && !note.matches(Regex("[0-9]{3}-[0-9]{3}-[0-9]{1,9}"))) {
            etNotaPreimpresa.error="Usa establecimiento-punto-secuencial, por ejemplo 001-001-123";return
        }
        if(total>java.math.BigDecimal("200") && !buyerWarningAccepted) {
            com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle("Identificación en tu nota física")
                .setMessage("El total supera $200. Revisa la identificación del comprador y anótala en la nota de tu talonario. DAJHO solo conserva la referencia.")
                .setNegativeButton("Revisar",null).setPositiveButton("Continuar") {_,_ -> buyerWarningAccepted=true;confirmarVenta()}.show()
            return
        }
        btnConfirmarVenta.isEnabled=false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val business=userNegocioId ?: getNegocioId() ?: error("Selecciona un negocio")
                require(SyncManager.ownerFor(business)==saleOwner) {"La cuenta cambió"}
                val db=DajhoDatabase.getInstance(requireContext())
                val discount=Money.amount(etDescuento.text.toString().ifBlank {"0"})
                val session=BusinessSession.current(requireContext()) ?: error("Selecciona un negocio")
                require(BusinessSession.branchFor(business)==saleBranch) {"La sucursal cambió. Vuelve al carrito"}
                require(session.negocio_id==business) {"El negocio cambió. Vuelve a abrir el cobro"}
                if(session.rol=="vendedor") require(discount<=Money.decimal(session.tope_descuento_usd ?: 0.0)) {"El descuento supera tu límite autorizado"}
                if(freeConcept==null) {
                    listaCarrito.forEach {item ->
                        val minimum=item.variante.precio_minimo ?: item.variante.precio_costo
                        if(minimum!=null) require(Money.decimal(requireNotNull(item.variante.precio_venta))*total>=Money.decimal(minimum)*baseTotal()) {"El descuento deja ${item.variante.sku} por debajo de su precio mínimo"}
                    }
                }
                if(!db.hasLocalPending(business)) CashRegisterRepository.refresh(requireContext(),business)
                require(db.isCajaAbierta(business)) {"Abre la caja desde Gestión del negocio antes de registrar la venta"}
                val payload=buildJsonObject {
                    put("_sucursal",requireNotNull(saleBranch));put("_nota",internalNote.text.toString().trim());put("p_negocio",business);put("p_uuid_dispositivo",saleRequestId);put("p_fecha_dispositivo",saleDeviceDate)
                    put("p_cliente",clienteSeleccionadoId);put("p_nota_preimpresa",note.ifBlank {null})
                    put("p_identificacion_comprador",etIdentificacionComprador.text.toString().trim().ifBlank {null})
                    put("p_descuento",Money.json(Money.amount(etDescuento.text.toString().ifBlank {"0"})))
                    put("p_descuento_motivo",null as String?)
                    put("p_items",buildJsonArray {listaCarrito.forEach {item -> add(buildJsonObject {
                        put("variante_id",item.variante.id);put("cantidad",item.cantidad)
                    })}})
                    put("p_pagos",payments)
                    freeConcept?.let {put("p_concepto",it);put("p_monto",Money.json(total))}
                    arguments?.getString("document_id")?.let {put("_documento",it)}
                }
                db.saveSaleLocal(business,SyncManager.ownerFor(business),payload,total)
                SyncManager.notifyChanged();SyncManager.triggerSync(requireContext())
                parentFragmentManager.setFragmentResult("request_venta_exitosa",bundleOf("exito" to true))
                AppFeedback.makeText(requireContext(),"Venta guardada en el dispositivo. Consulta su estado en Sincronización.",AppFeedback.LENGTH_LONG,AppFeedback.Kind.PENDING).show()
                com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Resumen de venta")
                    .setMessage("Total: $${total.toPlainString()}\n"+parts.joinToString("\n") {"${it.method}: $${it.amount}"}+"\nNota física: ${note.ifBlank {"Sin referencia"}}\nEste resumen no es un comprobante de venta.")
                    .setPositiveButton("Cerrar",null).show()
                dismiss()
            } catch(error:Exception) {
                if(error is kotlinx.coroutines.CancellationException) throw error
                btnConfirmarVenta.isEnabled=true
                AppFeedback.makeText(requireContext(),error.userMessage("guardar la venta"),AppFeedback.LENGTH_LONG,AppFeedback.Kind.ERROR).show()
            }
        }
    }

    private fun configureOperationalCheckout(root:View,saved:Bundle?) {
        saleRequestId=saved?.getString("sale_request") ?: java.util.UUID.randomUUID().toString()
        saleDeviceDate=saved?.getString("sale_date") ?: java.time.OffsetDateTime.now(java.time.ZoneId.of("America/Guayaquil")).toString()
        saved?.getString("split_payments")?.let {splitPayments.addAll(ScreenArgs.json.decodeFromString<List<PaymentPart>>(it))}
        val methods=btnEfectivo.parent as LinearLayout
        val content=methods.parent as LinearLayout
        fun button(label:String,action:()->Unit)=MaterialButton(requireContext(),null,com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {text=label;isAllCaps=false;setOnClickListener {action()}}
        val extraMethods=LinearLayout(requireContext()).apply {orientation=LinearLayout.HORIZONTAL}
        qrButton=button("QR") {seleccionarMetodo("QR")}.apply {isCheckable=true}
        mixedButton=button("Pagos combinados") {seleccionarMetodo("Mixto");editSplitPayments()}.apply {isCheckable=true}
        extraMethods.addView(qrButton,LinearLayout.LayoutParams(0,-2,1f));extraMethods.addView(mixedButton,LinearLayout.LayoutParams(0,-2,1f))
        content.addView(extraMethods,content.indexOfChild(methods)+1)
        splitSummary=TextView(requireContext()).apply {textSize=15f;setPadding(0,12,0,12);setTextColor(androidx.core.content.ContextCompat.getColor(context,R.color.text_secondary))}
        content.addView(splitSummary,content.indexOfChild(methods)+1)
        splitSummary.setOnClickListener {editSplitPayments()}
        // A customer may also be associated with a fully paid sale.
        (btnSeleccionarCliente.parent as ViewGroup).removeView(btnSeleccionarCliente)
        content.addView(btnSeleccionarCliente,content.indexOfChild(methods))
        btnSeleccionarCliente.isAllCaps=false
        btnSeleccionarCliente.maxLines=2
        btnSeleccionarCliente.contentDescription="Seleccionar cliente. Opcional para pagos completos y obligatorio para fiado."
        if(clienteSeleccionadoId==null) btnSeleccionarCliente.text="Seleccionar cliente (opcional)"
        fun input(label:String,id:Int,numeric:Boolean=false):TextInputEditText {
            val box=com.google.android.material.textfield.TextInputLayout(requireContext()).apply {hint=label;setPadding(0,8,0,0)}
            val field=TextInputEditText(box.context).apply {this.id=id;inputType=if(numeric) android.text.InputType.TYPE_CLASS_NUMBER else android.text.InputType.TYPE_CLASS_TEXT}
            box.addView(field);content.addView(box,content.indexOfChild(btnConfirmarVenta));return field
        }
        etNotaPreimpresa=input("Referencia de nota física: 001-001-123 (opcional)",R.id.etNotaFisica)
        etIdentificacionComprador=input("Identificación del comprador (opcional)",R.id.etBuyerIdentification,true)
        internalNote=input("Nota interna de la venta (opcional)",R.id.retailSaleNote).apply {filters=arrayOf(android.text.InputFilter.LengthFilter(1000))}
        val dateButton=button("Fecha de venta: ${saleDeviceDate.take(10)}") {RetailDateDialog.show(this,"sale_calendar",saleDeviceDate.take(10))}
        content.addView(dateButton)
        childFragmentManager.setFragmentResultListener("sale_calendar",viewLifecycleOwner) {_,result ->
            val date=java.time.LocalDate.parse(result.getString("date"));require(!date.isAfter(RetailDates.today()))
            saleDeviceDate=date.atTime(12,0).atZone(java.time.ZoneId.of("America/Guayaquil")).toOffsetDateTime().toString();dateButton.text="Fecha de venta: $date"
        }
        etVencimiento.isFocusable=false;etVencimiento.hint="Elegir vencimiento (opcional)";etVencimiento.setOnClickListener {RetailDateDialog.show(this,"sale_due",etVencimiento.text.toString().ifBlank {RetailDates.today().toString()},true)}
        childFragmentManager.setFragmentResultListener("sale_due",viewLifecycleOwner) {_,result ->etVencimiento.setText(result.getString("date"))}
        updateSplitSummary()
    }

    private fun updateSplitSummary() {
        if(::qrButton.isInitialized && ::mixedButton.isInitialized) listOf(qrButton to "QR",mixedButton to "Mixto").forEach {(button,method) ->
            button.backgroundTintList=ColorStateList.valueOf(if(metodoPagoSeleccionado==method) androidx.core.content.ContextCompat.getColor(requireContext(),R.color.sale_action_background) else Color.TRANSPARENT)
            button.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(),if(metodoPagoSeleccionado==method) R.color.sale_action_foreground else R.color.text_primary))
        }
        if(::qrButton.isInitialized) {qrButton.isChecked=metodoPagoSeleccionado=="QR";qrButton.isSelected=metodoPagoSeleccionado=="QR";qrButton.contentDescription="QR"+if(qrButton.isSelected) ", seleccionado" else ""}
        if(::mixedButton.isInitialized) {mixedButton.isChecked=metodoPagoSeleccionado=="Mixto";mixedButton.isSelected=metodoPagoSeleccionado=="Mixto";mixedButton.contentDescription="Pagos combinados"+if(mixedButton.isSelected) ", seleccionado" else ""}
        if(::splitSummary.isInitialized) splitSummary.text=if(splitPayments.isEmpty()) "Sin pagos combinados. Toca para agregar." else splitPayments.joinToString("\n") {"${it.method}: $${it.amount}"}+"\nToca para editar pagos"
        if(::splitSummary.isInitialized) splitSummary.visibility=if(metodoPagoSeleccionado=="Mixto") View.VISIBLE else View.GONE
    }

    private fun editSplitPayments() {
        val labels=splitPayments.map {"Quitar ${it.method}: $${it.amount}"}+"Agregar pago"
        com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext()).setTitle("Pagos combinados")
            .setItems(labels.toTypedArray()) {_,index ->
                if(index<splitPayments.size) {splitPayments.removeAt(index);updateSplitSummary();return@setItems}
                com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext()).setTitle("Método")
                    .setItems(arrayOf("Efectivo","Transferencia","QR","Fiado")) {_,method ->
                        val remaining=Money.decimal(totalCalculado)-splitPayments.fold(java.math.BigDecimal.ZERO) {sum,p -> sum+Money.amount(p.amount)}
                        val fields=mutableListOf(FormField("Monto",remaining.max(java.math.BigDecimal.ZERO).toPlainString(),numeric=true))
                        if(method in 1..2) fields.add(FormField("Referencia obligatoria"))
                        if(method==3) fields.add(FormField("Vencimiento AAAA-MM-DD (vacío: sin fecha)"))
                        showForm("Agregar pago",fields) {values ->
                            require(splitPayments.size<8) {"Máximo ocho pagos"}
                            val amount=Money.amount(values[0]);require(amount.signum()>0 && amount<=remaining) {"Revisa el monto pendiente"}
                            if(method in 1..2) require(values[1].isNotBlank()) {"Referencia requerida"}
                            splitPayments.add(PaymentPart(PaymentDraft.methods[method],amount.toPlainString(),if(method in 1..2) values[1] else "",if(method==3) values[1].ifBlank {null} else null))
                            updateSplitSummary()
                        }
                    }.show()
            }.setNegativeButton("Cerrar",null).show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("sale_request", saleRequestId)
        outState.putString("sale_date", saleDeviceDate)
        outState.putLong("sale_branch",saleBranch ?: 0)
        outState.putLong("sale_business",userNegocioId ?: 0);outState.putString("sale_owner",saleOwner)
        outState.putString("split_payments", ScreenArgs.json.encodeToString(splitPayments))
        outState.putString("metodo", metodoPagoSeleccionado)
        clienteSeleccionadoId?.let { outState.putLong("cliente", it) }
        outState.putString("cliente_nombre", clienteSeleccionadoNombre)
        super.onSaveInstanceState(outState)
    }

    override fun onCreateDialog(state:Bundle?):Dialog=(super.onCreateDialog(state) as BottomSheetDialog).also {expandRetailDialog(it)}
}
