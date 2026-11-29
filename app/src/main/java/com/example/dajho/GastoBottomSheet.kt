package com.example.dajho

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ArrayAdapter
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*

class GastoBottomSheet():BottomSheetDialogFragment() {
    constructor(negocioId:Long):this() {arguments=Bundle().apply {putString("negocioId",ScreenArgs.json.encodeToString(negocioId))}}
    private val business get()=ScreenArgs.json.decodeFromString<Long>(requireArguments().getString("negocioId")!!)
    private var request=java.util.UUID.randomUUID().toString()
    private var date=RetailDates.today().toString();private var due:String?=null;private var method="efectivo";private var paid=true
    private var provider:Long?=null;private var providerName="Sin proveedor";private var category="Mercadería";private var amount="";private var description="";private var reference=""
    private var owner:String?=null;private var suppliers=emptyList<RetailSupplier>()
    private lateinit var frame:RetailSheetFrame;private lateinit var paymentBox:LinearLayout
    private lateinit var paidButton:MaterialButton;private lateinit var debtButton:MaterialButton;private lateinit var dueButton:MaterialButton;private lateinit var providerButton:MaterialButton
    override fun onCreate(state:Bundle?) {
        super.onCreate(state);if(state==null) paid=arguments?.getBoolean("unpaid")!=true;if(state==null) return
        request=state.getString("expense_request") ?: request;date=state.getString("expense_date") ?: date;due=state.getString("expense_due");method=state.getString("expense_method") ?: method;paid=state.getBoolean("expense_paid",true)
        provider=state.getLong("expense_provider").takeIf {it>0};providerName=state.getString("expense_provider_name") ?: providerName
        category=state.getString("expense_category") ?: category;amount=state.getString("expense_amount").orEmpty();description=state.getString("expense_description").orEmpty();reference=state.getString("expense_reference").orEmpty();owner=state.getString("expense_owner")
    }
    override fun onSaveInstanceState(out:Bundle) {
        super.onSaveInstanceState(out);out.putString("expense_request",request);out.putString("expense_date",date);out.putString("expense_due",due);out.putString("expense_method",method);out.putBoolean("expense_paid",paid)
        out.putLong("expense_provider",provider ?: 0);out.putString("expense_provider_name",providerName);out.putString("expense_category",category);out.putString("expense_amount",amount);out.putString("expense_description",description);out.putString("expense_reference",reference);out.putString("expense_owner",owner)
    }
    override fun onCreateView(inflater:LayoutInflater,container:ViewGroup?,state:Bundle?):View {
        frame=RetailSheetFrame(this,"Registrar gasto","Guardar gasto");frame.save.id=R.id.btnGuardarGasto
        return frame.root
    }
    override fun onViewCreated(view:View,state:Bundle?) {
        val row=LinearLayout(requireContext()).apply {orientation=LinearLayout.HORIZONTAL}
        paidButton=retailButton("Pagado") {paid=true;renderPayment()};debtButton=retailButton("Por pagar") {paid=false;renderPayment()}
        row.addView(paidButton,LinearLayout.LayoutParams(0,-2,1f));row.addView(debtButton,LinearLayout.LayoutParams(0,-2,1f));frame.fields.addView(row)
        frame.fields.addView(retailButton("Fecha: $date") {RetailDateDialog.show(this,"expense_date",date)}.apply {
            childFragmentManager.setFragmentResultListener("expense_date",viewLifecycleOwner) {_,data ->date=data.getString("date")!!;text="Fecha: $date"}
        })
        val categoryBox=TextInputLayout(requireContext(),null,com.google.android.material.R.attr.textInputStyle).apply {hint="Categoría";endIconMode=TextInputLayout.END_ICON_DROPDOWN_MENU}
        val categories=arrayOf("Mercadería","Arriendo","Servicios","Personal","Empaque","Transporte","Logística","Publicidad","Mantenimiento","Otros")
        val categoryInput=MaterialAutoCompleteTextView(categoryBox.context).apply {id=R.id.etCategoria;setText(category,false);setAdapter(ArrayAdapter(requireContext(),android.R.layout.simple_list_item_1,categories));inputType=android.text.InputType.TYPE_NULL;keyListener=null;setOnClickListener {showDropDown()};doAfterTextChanged {category=it.toString()}}
        categoryBox.addView(categoryInput);frame.fields.addView(categoryBox)
        frame.input("Monto ($)",R.id.etMonto,amount,numeric=true).doAfterTextChanged {amount=it.toString()}
        providerButton=retailButton("Proveedor: $providerName") {chooseProvider()};frame.fields.addView(providerButton)
        dueButton=retailButton(due?.let {"Vence: $it"} ?: "Vencimiento (opcional)") {
            MaterialAlertDialogBuilder(requireContext()).setTitle("Vencimiento").setItems(arrayOf("Elegir fecha","Sin vencimiento")) {_,i ->if(i==0) RetailDateDialog.show(this,"expense_due",due ?: date,true) else {due=null;renderPayment()}}.show()
        };frame.fields.addView(dueButton)
        childFragmentManager.setFragmentResultListener("expense_due",viewLifecycleOwner) {_,data ->due=data.getString("date");renderPayment()}
        frame.input("Concepto o detalle (opcional)",R.id.etDescripcion,description,multiline=true).apply {filters=arrayOf(android.text.InputFilter.LengthFilter(2000));doAfterTextChanged {description=it.toString()}}
        paymentBox=LinearLayout(requireContext()).apply {orientation=LinearLayout.VERTICAL};frame.fields.addView(paymentBox)
        val methodButton=retailButton("Método: $method") {}
        methodButton.setOnClickListener {MaterialAlertDialogBuilder(requireContext()).setTitle("Método de pago").setItems(arrayOf("Efectivo","Transferencia","QR")) {_,i ->method=listOf("efectivo","transferencia","qr")[i];methodButton.text="Método: $method"}.show()};paymentBox.addView(methodButton)
        val referenceBox=TextInputLayout(requireContext()).apply {hint="Referencia (obligatoria en transferencia y QR)"}
        referenceBox.addView(TextInputEditText(referenceBox.context).apply {id=R.id.etExpenseReference;setText(reference);maxLines=1;filters=arrayOf(android.text.InputFilter.LengthFilter(120));doAfterTextChanged {reference=it.toString()}});paymentBox.addView(referenceBox)
        renderPayment();frame.save.setOnClickListener {saveExpense()}
        viewLifecycleOwner.lifecycleScope.launch {try {
            val session=BusinessSession.current(requireContext()) ?: return@launch
            require(session.negocio_id==business && session.rol=="propietario") {"Solo el propietario puede registrar gastos"}
            owner=owner ?: SyncManager.ownerFor(business);suppliers=SupplierRepository.load(requireContext(),business,requireNotNull(owner))
        } catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;frame.message(e.userMessage(),true)}}
    }
    private fun renderPayment() {
        if(!::paymentBox.isInitialized) return
        paymentBox.visibility=if(paid) View.VISIBLE else View.GONE;dueButton.visibility=if(paid) View.GONE else View.VISIBLE
        dueButton.text=due?.let {"Vence: $it"} ?: "Vencimiento (opcional)"
        frame.save.text=if(paid) "Guardar gasto pagado" else "Guardar cuenta por pagar"
        listOf(paidButton to paid,debtButton to !paid).forEach {(button,selected) ->
            val selectedColor = if (button === paidButton) R.color.treinta_green else R.color.feedback_error_fg
            button.backgroundTintList=android.content.res.ColorStateList.valueOf(if(selected) androidx.core.content.ContextCompat.getColor(requireContext(),selectedColor) else android.graphics.Color.TRANSPARENT)
            button.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(),if(selected) R.color.white else R.color.text_primary))
        }
        frame.message(if(paid) "El pago se reflejará en el balance al sincronizarse." else "La deuda no mueve el balance ni la caja hasta registrar un abono.")
    }
    private fun chooseProvider() {
        if(suppliers.isEmpty()) {frame.message("Registra el proveedor en Negocio → Proveedores para asociar una cuenta por pagar.",true);return}
        showForm("Buscar proveedor",listOf(FormField("Nombre o teléfono"))) {values ->
            val rows=suppliers.filter {"${it.nombre} ${it.telefono}".contains(values[0],true)}
            require(rows.isNotEmpty()) {"No hay coincidencias"}
            MaterialAlertDialogBuilder(requireContext()).setTitle("Proveedor").setItems((listOf("Sin proveedor")+rows.map {it.nombre}).toTypedArray()) {_,i ->provider=rows.getOrNull(i-1)?.id;providerName=rows.getOrNull(i-1)?.nombre ?: "Sin proveedor";providerButton.text="Proveedor: $providerName"}.show()
        }
    }
    private fun saveExpense() {
        frame.save.isEnabled=false
        viewLifecycleOwner.lifecycleScope.launch {try {
            val session=BusinessSession.current(requireContext()) ?: error("Inicia sesión para continuar")
            require(session.negocio_id==business && session.rol=="propietario") {"El negocio o tus permisos cambiaron"}
            val account=SyncManager.ownerFor(business);require(owner==null || owner==account) {"La sesión cambió; vuelve a abrir el formulario"};owner=account
            if(paid && method=="efectivo" && !DajhoDatabase.getInstance(requireContext()).hasSharedPending(business,PendingResource.CASH)) CashRegisterRepository.refresh(requireContext(),business,account)
            val data=buildJsonObject {put("categoria",category);put("monto",Money.json(Money.amount(amount)));put("fecha",date);put("descripcion",description.trim().ifBlank {null});put("pagado",paid);put("proveedor_id",provider);put("vencimiento",due);if(paid) {put("metodo",method);put("referencia",reference.trim().ifBlank {null})}}
            BusinessOperations.saveExpense(requireContext(),business,data,request)
            parentFragmentManager.setFragmentResult("request_balance_actualizado",Bundle.EMPTY);parentFragmentManager.setFragmentResult("payables_updated",Bundle.EMPTY)
            AppFeedback.makeText(requireContext(),if(paid) "Gasto guardado. Pendiente de sincronizar." else "Cuenta por pagar guardada. Pendiente de sincronizar.",AppFeedback.LENGTH_LONG,AppFeedback.Kind.PENDING).show();dismiss()
        } catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;frame.save.isEnabled=true;frame.message(e.userMessage("guardar el gasto"),true)}}
    }
    override fun onCreateDialog(state:Bundle?):Dialog=(super.onCreateDialog(state) as BottomSheetDialog).also {expandRetailDialog(it)}
}
