package com.example.dajho

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.serialization.json.*
import java.time.LocalDate

class PayablesFragment:Fragment() {
    private lateinit var content:LinearLayout;private lateinit var results:LinearLayout;private lateinit var summary:TextView
    private var all=emptyList<PayableDto>();private var query="";private var filter=0;private var business=0L;private var owner="";private var job:Job?=null
    override fun onCreate(state:Bundle?) {super.onCreate(state);query=state?.getString("payable_query").orEmpty();filter=state?.getInt("payable_filter") ?: 0}
    override fun onSaveInstanceState(out:Bundle) {super.onSaveInstanceState(out);out.putString("payable_query",query);out.putInt("payable_filter",filter)}
    override fun onCreateView(inflater:LayoutInflater,container:ViewGroup?,state:Bundle?):View {
        content=LinearLayout(requireContext()).apply {orientation=LinearLayout.VERTICAL;setPadding(16.retailDp,12.retailDp,16.retailDp,24.retailDp)}
        return ScrollView(requireContext()).apply {setBackgroundResource(R.color.bg_app);addView(content)}
    }
    override fun onViewCreated(view:View,state:Bundle?) {
        content.addView(retailText("Cuentas por pagar",22f));content.addView(retailText("Controla lo que debes a tus proveedores y registra cada abono.",14f))
        val box=TextInputLayout(requireContext()).apply {hint="Buscar proveedor o concepto"};box.addView(TextInputEditText(box.context).apply {id=R.id.retailPayableSearch;setText(query);isSingleLine=true;doAfterTextChanged {query=it.toString();render()}});content.addView(box)
        val labels=arrayOf("Pendientes","Vencidas","Vencen en 7 días","Sin vencimiento","Pagadas","Todas")
        content.addView(retailButton(labels[filter]) {}.apply {setOnClickListener {MaterialAlertDialogBuilder(requireContext()).setTitle("Estado y vencimiento").setItems(labels) {_,i ->filter=i;text=labels[i];render()}.show()}})
        content.addView(retailButton("Registrar cuenta por pagar",true) {if(business>0) GastoBottomSheet(business).apply {requireArguments().putBoolean("unpaid",true)}.show(childFragmentManager,"new_payable")})
        content.addView(retailButton("Actualizar") {load()});summary=retailText("");content.addView(summary)
        results=LinearLayout(requireContext()).apply {orientation=LinearLayout.VERTICAL};content.addView(results)
        childFragmentManager.setFragmentResultListener("request_balance_actualizado",viewLifecycleOwner) {_,_ ->load()}
        childFragmentManager.setFragmentResultListener("payables_updated",viewLifecycleOwner) {_,_ ->load()}
        parentFragmentManager.setFragmentResultListener(HomeActivity.RESULTADO_CONEXION,viewLifecycleOwner) {_,_ ->load()}
        load()
    }
    private fun load() {
        job?.cancel();job=viewLifecycleOwner.lifecycleScope.launch {try {
            summary.text="Cargando cuentas…"
            val session=BusinessSession.current(requireContext()) ?: error("Selecciona un negocio")
            require(session.rol=="propietario") {"Solo el propietario puede consultar cuentas por pagar"}
            business=requireNotNull(session.negocio_id);owner=SyncManager.ownerFor(business)
            val ctx=requireContext().applicationContext
            val requestedBusiness=business
            val account=owner
            val db=DajhoDatabase.getInstance(ctx)
            cacheFirstLoad(
                local={db.retailCache(account,requestedBusiness,"payables")?.let {db.payables(account,requestedBusiness)}},
                online={ctx.hasInternetConnection()},
                remote={PayableRepository.load(ctx,requestedBusiness,account)}
            ).collect { state ->
                if(BusinessSession.selectedId!=requestedBusiness || BusinessSession.localUserId!=account) return@collect
                if(state.value!=null) {all=state.value;render()}
                else {
                    results.removeAllViews()
                    if(state.initialLoading) results.initialSkeleton(SkeletonLoadingView.Shape.DEBTS)
                }
                if(state.statusText().isNotBlank()) summary.text=state.statusText()
            }
        } catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;summary.text=e.userMessage("cargar las cuentas por pagar")}}
    }
    private fun render() {
        if(!::results.isInitialized) return
        val today=RetailDates.today();val rows=all.filter {row ->
            val due=row.vencimiento?.let {runCatching {LocalDate.parse(it)}.getOrNull()}
            "${row.proveedor_nombre} ${row.concepto}".contains(query,true) && when(filter) {
                0 ->row.saldo>0;1 ->row.saldo>0 && due!=null && due<today;2 ->row.saldo>0 && due!=null && due>=today && due<=today.plusDays(7)
                3 ->row.saldo>0 && due==null;4 ->row.saldo==0.0;else ->true
            }
        }.sortedWith(compareBy<PayableDto> {it.vencimiento ?: "9999"}.thenBy {it.proveedor_nombre})
        summary.text="Saldo: $${Money.decimal(rows.sumOf {it.saldo})} · ${rows.size} cuentas"
        results.removeAllViews()
        if(rows.isEmpty()) results.addView(retailText(if(all.isEmpty()) "Todavía no tienes cuentas por pagar. Registra un gasto y elige Por pagar." else "No hay cuentas para este filtro."))
        rows.forEach {row ->
            val body=LinearLayout(requireContext()).apply {orientation=LinearLayout.VERTICAL;setPadding(16.retailDp,12.retailDp,16.retailDp,12.retailDp)}
            body.addView(retailText(row.proveedor_nombre,18f));body.addView(retailText("${row.concepto ?: row.categoria}\nOriginal: $${Money.decimal(row.monto_original)}\nSaldo pendiente: $${Money.decimal(row.saldo)}\n${row.vencimiento?.let {"Vence: $it"} ?: "Sin vencimiento"}${if(row.id<0) "\nPendiente de sincronizar" else ""}"))
            body.addView(retailButton("Ver cuenta y abonos") {PayablePaymentSheet.create(business,row.id).show(childFragmentManager,"payable_detail")})
            results.addView(MaterialCardView(requireContext()).apply {radius=16.retailDp.toFloat();setCardBackgroundColor(androidx.core.content.ContextCompat.getColor(context,R.color.card_bg));layoutParams=LinearLayout.LayoutParams(-1,-2).apply {topMargin=12.retailDp};addView(body)})
        }
    }
}

class PayablePaymentSheet:BottomSheetDialogFragment() {
    companion object {fun create(business:Long,account:Long)=PayablePaymentSheet().apply {arguments=Bundle().apply {putLong("business",business);putLong("account",account)}}}
    private lateinit var frame:RetailSheetFrame
    private var request=java.util.UUID.randomUUID().toString();private var date=RetailDates.today().toString();private var method="efectivo";private var amount="";private var reference="";private var owner:String?=null
    override fun onCreate(state:Bundle?) {super.onCreate(state);if(state!=null) {request=state.getString("supplier_request") ?: request;date=state.getString("supplier_date") ?: date;method=state.getString("supplier_method") ?: method;amount=state.getString("supplier_amount").orEmpty();reference=state.getString("supplier_reference").orEmpty();owner=state.getString("supplier_owner")}}
    override fun onSaveInstanceState(out:Bundle) {super.onSaveInstanceState(out);out.putString("supplier_request",request);out.putString("supplier_date",date);out.putString("supplier_method",method);out.putString("supplier_amount",amount);out.putString("supplier_reference",reference);out.putString("supplier_owner",owner)}
    override fun onCreateView(inflater:LayoutInflater,container:ViewGroup?,state:Bundle?):View {frame=RetailSheetFrame(this,"Cuenta del proveedor","Guardar abono");frame.save.isEnabled=false;return frame.root}
    override fun onViewCreated(view:View,state:Bundle?) {
        val business=requireArguments().getLong("business");val account=requireArguments().getLong("account")
        viewLifecycleOwner.lifecycleScope.launch {try {
            val session=BusinessSession.current(requireContext()) ?: error("Selecciona un negocio");require(session.negocio_id==business && session.rol=="propietario") {"El negocio o tus permisos cambiaron"}
            val user=SyncManager.ownerFor(business);require(owner==null || owner==user) {"La sesión cambió"};owner=user
            val row=PayableRepository.load(requireContext(),business,user).firstOrNull {it.id==account} ?: error("La cuenta ya no está disponible")
            frame.fields.addView(retailText(row.proveedor_nombre,20f));frame.fields.addView(retailText("${row.concepto ?: row.categoria}\nOriginal: $${Money.decimal(row.monto_original)}\nAbonado: $${Money.decimal(row.monto_original-row.saldo)}\nSaldo: $${Money.decimal(row.saldo)}\nFecha: ${row.fecha}\nVencimiento: ${row.vencimiento ?: "Sin fecha"}"))
            if(row.pagos.isNotEmpty()) {frame.fields.addView(retailText("Historial de abonos",18f));row.pagos.forEach {payment ->frame.fields.addView(retailText("${payment.fecha} · ${payment.metodo} · $${Money.decimal(payment.monto)}${if((payment.id ?: 0)<0) " · Pendiente" else ""}\n${payment.referencia.orEmpty()}",14f))}}
            if(account<0 || row.saldo<=0) {frame.message(if(account<0) "Sincroniza la cuenta para registrar abonos." else "Esta cuenta está pagada.");return@launch}
            frame.fields.addView(retailText("Registra el pago que ya realizaste.",14f))
            if(amount.isBlank()) amount=Money.decimal(row.saldo).toPlainString()
            frame.input("Monto del abono ($)",R.id.retailSupplierAmount,amount,true).doAfterTextChanged {amount=it.toString()}
            frame.fields.addView(retailButton("Método: $method") {}.apply {setOnClickListener {MaterialAlertDialogBuilder(requireContext()).setTitle("Método").setItems(arrayOf("Efectivo","Transferencia","QR")) {_,i ->method=listOf("efectivo","transferencia","qr")[i];text="Método: $method"}.show()}})
            frame.input("Referencia (transferencia o QR)",R.id.retailSupplierReference,reference).apply {filters=arrayOf(android.text.InputFilter.LengthFilter(120));doAfterTextChanged {reference=it.toString()}}
            frame.fields.addView(retailButton("Fecha: $date") {RetailDateDialog.show(this@PayablePaymentSheet,"supplier_payment_date",date)}.apply {childFragmentManager.setFragmentResultListener("supplier_payment_date",viewLifecycleOwner) {_,data ->date=data.getString("date")!!;text="Fecha: $date"}})
            frame.save.isEnabled=true;frame.save.setOnClickListener {save(business,account)}
        } catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;frame.message(e.userMessage(),true)}}
    }
    private fun save(business:Long,account:Long) {
        frame.save.isEnabled=false;viewLifecycleOwner.lifecycleScope.launch {try {
            val session=BusinessSession.current(requireContext()) ?: error("Inicia sesión");require(session.negocio_id==business && session.rol=="propietario" && SyncManager.ownerFor(business)==owner) {"El negocio o la sesión cambiaron"}
            val db=DajhoDatabase.getInstance(requireContext());if(method=="efectivo" && !db.hasSharedPending(business,PendingResource.CASH)) CashRegisterRepository.refresh(requireContext(),business,requireNotNull(owner))
            val payload=buildJsonObject {put("p_negocio",business);put("p_cuenta",account);put("p_solicitud",request);put("p_monto",Money.json(Money.amount(amount)));put("p_metodo",method);put("p_referencia",reference.trim().ifBlank {null});put("p_fecha",date)}
            db.saveSupplierPayment(business,requireNotNull(owner),payload,request);SyncManager.notifyChanged();SyncManager.triggerSync(requireContext())
            parentFragmentManager.setFragmentResult("payables_updated",Bundle.EMPTY);AppFeedback.makeText(requireContext(),"Abono guardado. Pendiente de sincronizar.",AppFeedback.LENGTH_LONG,AppFeedback.Kind.PENDING).show();dismiss()
        } catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;frame.save.isEnabled=true;frame.message(e.userMessage("guardar el abono"),true)}}
    }
    override fun onCreateDialog(state:Bundle?):Dialog=(super.onCreateDialog(state) as BottomSheetDialog).also {expandRetailDialog(it)}
}
