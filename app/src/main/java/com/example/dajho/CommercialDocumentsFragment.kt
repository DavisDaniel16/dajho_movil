package com.example.dajho

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import java.time.LocalDate
import java.util.UUID

class CommercialDocumentsFragment:Fragment() {
    companion object {fun create(type:String)=CommercialDocumentsFragment().apply {arguments=Bundle().apply {putString("type",type)}}}
    private val type get()=requireArguments().getString("type") ?: "pedido"
    private lateinit var content:LinearLayout
    private var business=0L
    private var owner=""
    private var draft:CommercialDocument?=null
    private var request=UUID.randomUUID().toString()
    private var loading=false
    private var filter=""
    private var stateFilter:String?=null
    private val Int.dp get()=(this*resources.displayMetrics.density).toInt()
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        draft=state?.getString("document_draft")?.let {ScreenArgs.json.decodeFromString(it)}
        request=state?.getString("document_request") ?: request
        filter=state?.getString("document_filter").orEmpty();stateFilter=state?.getString("document_state_filter")
    }
    override fun onSaveInstanceState(out:Bundle) {
        super.onSaveInstanceState(out);out.putString("document_draft",draft?.let {ScreenArgs.json.encodeToString(it)});out.putString("document_request",request)
        out.putString("document_filter",filter);out.putString("document_state_filter",stateFilter)
    }
    override fun onCreateView(inflater:LayoutInflater,container:ViewGroup?,state:Bundle?):View {
        content=LinearLayout(requireContext()).apply {orientation=LinearLayout.VERTICAL;setPadding(16.dp,16.dp,16.dp,24.dp)}
        return ScrollView(requireContext()).apply {setBackgroundResource(R.color.bg_app);addView(content)}
    }
    override fun onViewCreated(view:View,state:Bundle?) {
        parentFragmentManager.setFragmentResultListener("request_venta_exitosa",viewLifecycleOwner) {_,_ ->draft=null;load()}
        viewLifecycleOwner.lifecycleScope.launch {viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {SyncManager.changes.collect {if(draft==null) load()}}}
        load()
    }
    private fun label(text:String,size:Float=16f)=TextView(requireContext()).apply {this.text=text;textSize=size;setTextColor(androidx.core.content.ContextCompat.getColor(context,R.color.text_primary));setPadding(8.dp,8.dp,8.dp,8.dp)}
    private fun button(text:String,primary:Boolean=false,action:()->Unit)=MaterialButton(requireContext(),null,if(primary) com.google.android.material.R.attr.materialButtonStyle else com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
        this.text=text;isAllCaps=false;minimumHeight=48.dp;setOnClickListener {action()}
    }
    private fun title()=if(type=="cotizacion") "Cotizaciones" else "Pedidos"
    private fun error(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;AppFeedback.makeText(content,e.userMessage(),AppFeedback.LENGTH_LONG,AppFeedback.Kind.ERROR).show()}
    private fun load() {
        if(loading) return
        loading=true
        viewLifecycleOwner.lifecycleScope.launch {
            try {business=BusinessSession.requireId();owner=SyncManager.ownerFor(business)
                if(draft!=null) {renderEditor();return@launch}
                val db=DajhoDatabase.getInstance(requireContext())
                val ctx=requireContext().applicationContext
                val requestedBusiness=business
                val account=owner
                cacheFirstLoad(
                    local={
                        val cached=db.localDocuments(requestedBusiness,account)
                        if(cached.isNotEmpty() || db.retailCache(account,requestedBusiness,"documents_loaded")!=null) cached else null
                    },
                    online={ctx.hasInternetConnection()},
                    remote={CommercialDocuments.load(ctx,requestedBusiness,account)}
                ).collect { state ->
                    if(draft!=null || BusinessSession.selectedId!=requestedBusiness || BusinessSession.localUserId!=account) return@collect
                    renderDocuments(state.value.orEmpty(),state.value!=null)
                    content.loadingStatus(state.statusText())
                    if(state.initialLoading) content.initialSkeleton(SkeletonLoadingView.Shape.DOCUMENTS)
                    if(state.value==null && !state.refreshing) content.addView(button("Reintentar") {load()})
                }
            } catch(e:Exception) {error(e)} finally {loading=false}
        }
    }
    private fun renderDocuments(rows: List<CommercialDocument>, loaded: Boolean) {
        val db=DajhoDatabase.getInstance(requireContext())
        content.removeAllViews();content.addView(label(title(),24f))
        content.addView(label("No reservan stock ni registran ingresos. Al cobrar se verifican el inventario y los precios vigentes.",14f))
        content.addView(button("Crear ${if(type=="cotizacion") "cotización" else "pedido"}",true) {
            request=UUID.randomUUID().toString();draft=CommercialDocument(UUID.randomUUID().toString(),business,owner,type,"borrador",DocumentData(emptyList()));renderEditor()
        })
        content.addView(button("Buscar y filtrar") {
            showForm("Buscar ${title().lowercase()}",listOf(FormField("Cliente, número o nota",filter))) {values ->filter=values[0];load()}
        })
        content.addView(button("Estado: ${stateFilter ?: "todos"}") {
            val states=listOf(null,"borrador","confirmado","cancelado","convertido")
            MaterialAlertDialogBuilder(requireContext()).setTitle("Estado").setItems(arrayOf("Todos","Borrador","Confirmado","Cancelado","Convertido en venta")) {_,i ->stateFilter=states[i];load()}.show()
        })
        val filtered=rows.filter {it.tipo==type && (stateFilter==null || it.estado==stateFilter) && "${it.id} ${it.datos.cliente_nombre} ${it.datos.nota}".contains(filter,true)}
        if(loaded && filtered.isEmpty()) content.addView(label("No hay documentos para este filtro."))
        filtered.forEach {doc ->
            val pending=db.documentPending(doc.id,business,owner)
            val box=LinearLayout(requireContext()).apply {orientation=LinearLayout.VERTICAL;setPadding(12.dp,12.dp,12.dp,12.dp)}
            val card=MaterialCardView(requireContext()).apply {radius=16.dp.toFloat();setCardBackgroundColor(androidx.core.content.ContextCompat.getColor(context,R.color.card_bg));layoutParams=LinearLayout.LayoutParams(-1,-2).apply {topMargin=12.dp};addView(box)}
            box.addView(label("${doc.id.take(8)} · ${doc.estado}${if(pending) " · Pendiente de sincronizar" else ""}",18f))
            box.addView(label("${doc.datos.cliente_nombre ?: "Sin cliente"}\n$${doc.datos.total()} · ${doc.datos.items.sumOf {it.cantidad}} unidades\n${doc.datos.vencimiento?.let {"Vence: $it"} ?: "Sin vencimiento"}"))
            box.addView(button("Ver detalle") {draft=doc;renderEditor()});content.addView(card)
        }
    }
    private fun renderEditor() {
        val doc=draft ?: return
        val locked=doc.estado in setOf("cancelado","convertido") || DajhoDatabase.getInstance(requireContext()).documentPending(doc.id,business,owner)
        content.removeAllViews();content.addView(label("${title()} · ${doc.id.take(8)}",22f))
        content.addView(label("Estado: ${doc.estado}\nCliente: ${doc.datos.cliente_nombre ?: "Sin cliente"}\nVence: ${doc.datos.vencimiento ?: "Sin fecha"}\n${doc.datos.nota}"))
        doc.datos.items.forEachIndexed {index,line ->
            content.addView(button("${line.nombre} · ${line.sku}\n${line.cantidad} × $${line.precio} = $${line.total()}") {
                if(locked) return@button
                showForm("Cantidad y precio",listOf(FormField("Cantidad",line.cantidad.toString(),true),FormField("Precio unitario",line.precio,true))) {values ->
                    val quantity=values[0].toIntOrNull() ?: error("Cantidad entera requerida");require(quantity in 1..100000) {"Cantidad inválida"}
                    val price=Money.amount(values[1]);require(price.signum()>0) {"Precio inválido"}
                    draft=doc.copy(datos=doc.datos.copy(items=doc.datos.items.toMutableList().apply {set(index,line.copy(cantidad=quantity,precio=price.toPlainString()))}));renderEditor()
                }
            })
            if(!locked) content.addView(button("Quitar ${line.sku}") {draft=doc.copy(datos=doc.datos.copy(items=doc.datos.items.filterIndexed {i,_ ->i!=index}));renderEditor()})
        }
        content.addView(label("Total: $${doc.datos.total()}",22f))
        if(!locked) {
            content.addView(button("Agregar producto") {chooseProduct()})
            content.addView(button("Seleccionar cliente") {chooseCustomer()})
            content.addView(button("Fecha de vencimiento y nota") {
                showForm("Datos del documento",listOf(FormField("Vencimiento (AAAA-MM-DD)",doc.datos.vencimiento.orEmpty()),FormField("Nota",doc.datos.nota))) {v ->
                    val due=v[0].takeIf {it.isNotBlank()}?.let {LocalDate.parse(it).toString()}
                    require(due==null || due>=LocalDate.now().toString()) {"La fecha ya venció"}
                    draft=doc.copy(datos=doc.datos.copy(vencimiento=due,nota=v[1]));renderEditor()
                }
            })
            content.addView(button("Guardar borrador",true) {saveDocument("borrador")})
            content.addView(button("Confirmar documento") {saveDocument("confirmado")})
            if(doc.version>0) content.addView(button("Cancelar documento") {MaterialAlertDialogBuilder(requireContext()).setTitle("¿Cancelar este documento?").setNegativeButton("Volver",null).setPositiveButton("Cancelar documento") {_,_ ->saveDocument("cancelado")}.show()})
        }
        if(doc.version>0 && !locked) content.addView(button("Convertir en venta y cobrar",true) {convert(doc)})
        content.addView(button("Compartir documento") {
            val text="${if(type=="cotizacion") "Cotización" else "Pedido"} ${doc.id.take(8)}\nCliente: ${doc.datos.cliente_nombre ?: "Sin cliente"}\n"+doc.datos.items.joinToString("\n") {"${it.cantidad} × ${it.nombre} (${it.sku}) · $${it.total()}"}+"\nTotal: $${doc.datos.total()}\n${doc.datos.vencimiento?.let {"Vence: $it"}.orEmpty()}\n${doc.datos.nota}\nDocumento comercial. No es un comprobante de venta."
            startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).apply {this.type="text/plain";putExtra(android.content.Intent.EXTRA_TEXT,text)},"Compartir documento"))
        })
        content.addView(button("Volver a la lista") {MaterialAlertDialogBuilder(requireContext()).setTitle("Volver a la lista").setMessage("Los cambios sin guardar se descartarán.").setNegativeButton("Seguir editando",null).setPositiveButton("Volver") {_,_ ->draft=null;load()}.show()})
    }
    private fun chooseProduct() {
        viewLifecycleOwner.lifecycleScope.launch {try {
            val variants=CatalogRepository.load(business,context=requireContext())
            showForm("Buscar producto",listOf(FormField("Nombre o SKU"))) {values ->
                val rows=variants.filter {"${it.sku} ${it.producto?.nombre}".contains(values[0],true)}.take(100)
                require(rows.isNotEmpty()) {"No se encontraron productos"}
                MaterialAlertDialogBuilder(requireContext()).setTitle("Seleccionar producto").setItems(rows.map {"${it.producto?.nombre} · ${it.sku} · $${it.precio_venta}"}.toTypedArray()) {_,i ->
                    val v=rows[i];val doc=draft ?: return@setItems
                    val id=v.id ?: return@setItems
                    if(doc.datos.items.any {it.variante_id==id}) {AppFeedback.makeText(content,"El producto ya está agregado; cambia su cantidad.",AppFeedback.LENGTH_SHORT,AppFeedback.Kind.INFO).show();return@setItems}
                    draft=doc.copy(datos=doc.datos.copy(items=doc.datos.items+DocumentLine(id,v.producto?.nombre ?: "Producto",v.sku.orEmpty(),1,Money.decimal(v.precio_venta ?: 0.0).toPlainString())));renderEditor()
                }.show()
            }
        } catch(e:Exception) {error(e)}}
    }
    private fun chooseCustomer() {
        viewLifecycleOwner.lifecycleScope.launch {try {
            val clients=CustomerRepository.clients(business,requireContext())
            MaterialAlertDialogBuilder(requireContext()).setTitle("Cliente").setItems((listOf("Sin cliente")+clients.map {it.nombre.orEmpty()}).toTypedArray()) {_,i ->
                val client=clients.getOrNull(i-1);val doc=draft ?: return@setItems
                draft=doc.copy(datos=doc.datos.copy(cliente_id=client?.id,cliente_nombre=client?.nombre));renderEditor()
            }.show()
        } catch(e:Exception) {error(e)}}
    }
    private fun saveDocument(state:String) {
        val doc=draft ?: return
        try {CommercialDocuments.save(requireContext(),doc.copy(estado=state),owner,request);draft=null;request=UUID.randomUUID().toString();load()}
        catch(e:Exception) {error(e)}
    }
    private fun convert(doc:CommercialDocument) {
        if(doc.datos.vencimiento?.let {it<LocalDate.now().toString()}==true) {AppFeedback.makeText(content,"El documento venció. Actualiza su fecha antes de cobrar.",AppFeedback.LENGTH_LONG,AppFeedback.Kind.ERROR).show();return}
        viewLifecycleOwner.lifecycleScope.launch {try {
            val variants=CatalogRepository.load(business,context=requireContext()).associateBy {it.id}
            val cart=doc.datos.items.map {line ->
                val variant=variants[line.variante_id] ?: error("${line.sku} ya no está disponible")
                require((variant.stock_actual ?: 0)>=line.cantidad) {"Stock insuficiente para ${line.sku}"}
                ItemCarritoDto(variant,line.cantidad)
            }
            MaterialAlertDialogBuilder(requireContext()).setTitle("Revisar antes de cobrar")
                .setMessage("Total del documento: $${doc.datos.total()}\nTotal con precios actuales: $${Money.total(cart)}\nSe usarán los precios vigentes. El stock se descontará al guardar la venta.")
                .setNegativeButton("Volver",null).setPositiveButton("Cobrar") {_,_ ->
                    CobroBottomSheet(Money.total(cart).toDouble(),cart).apply {
                        requireArguments().putString("document_id",doc.id)
                        requireArguments().putLong("document_client",doc.datos.cliente_id ?: 0L)
                        requireArguments().putString("document_client_name",doc.datos.cliente_nombre)
                    }.show(parentFragmentManager,"CobroDocumento")
                }.show()
        } catch(e:Exception) {error(e)}}
    }
}
