package com.example.dajho

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString

class StockTransfersFragment:Fragment() {
    private lateinit var content:LinearLayout
    private var business=0L;private var owner="";private var branches=emptyList<StockBranch>();private var origin:Long?=null;private var destination:Long?=null
    private var variants=emptyList<VarianteDto>();private val quantities=linkedMapOf<Long,Int>();private var reason="";private var request=java.util.UUID.randomUUID().toString()
    private var history=emptyList<JsonObject>();private var more=true;private var busy=false
    override fun onCreate(state:Bundle?) {super.onCreate(state);origin=state?.getLong("origin")?.takeIf {it>0};destination=state?.getLong("destination")?.takeIf {it>0};reason=state?.getString("reason").orEmpty();request=state?.getString("request") ?: request;state?.getString("quantities")?.let {quantities.putAll(ScreenArgs.json.decodeFromString<Map<Long,Int>>(it))}}
    override fun onSaveInstanceState(out:Bundle) {super.onSaveInstanceState(out);out.putLong("origin",origin ?: 0);out.putLong("destination",destination ?: 0);out.putString("reason",reason);out.putString("request",request);out.putString("quantities",ScreenArgs.json.encodeToString(quantities.toMap()))}
    override fun onCreateView(inflater:LayoutInflater,container:ViewGroup?,state:Bundle?):View {content=LinearLayout(requireContext()).apply {orientation=LinearLayout.VERTICAL;setPadding(20.retailDp,12.retailDp,20.retailDp,24.retailDp)};return ScrollView(requireContext()).apply {addView(content)}}
    override fun onViewCreated(view:View,state:Bundle?) {parentFragmentManager.setFragmentResultListener(HomeActivity.RESULTADO_CONEXION,viewLifecycleOwner) {_,_ ->if(!busy) load()};load()}
    private fun failure(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;AppFeedback.makeText(content,e.userMessage(),AppFeedback.LENGTH_LONG,AppFeedback.Kind.ERROR).show()}
    private fun load() {viewLifecycleOwner.lifecycleScope.launch {try {
        val session=BusinessSession.current(requireContext()) ?: error("Selecciona un negocio");require(session.rol=="propietario") {"Solo el propietario puede trasladar existencias"}
        business=requireNotNull(session.negocio_id);owner=SyncManager.ownerFor(business);branches=StockBranchRepository.context(requireContext(),business,owner).sucursales
        origin=origin ?: StockBranchRepository.ensureSelected(requireContext(),business).id
        require(branches.any {it.id==origin}) {"La sucursal de origen ya no está disponible"}
        CatalogRepository.refreshBranch(requireContext(),business,origin!!,owner);variants=DajhoDatabase.getInstance(requireContext()).branchVariants(owner,business,origin!!)
        render();loadHistory(false)
    } catch(e:Exception) {failure(e);content.removeAllViews();content.addView(retailText(e.userMessage()));content.addView(retailButton("Reintentar") {load()})}}}
    private fun changed() {request=java.util.UUID.randomUUID().toString()}
    private fun render() {
        content.removeAllViews();content.addView(retailText("Traslados entre sucursales",24f));content.addView(retailText("Mueve unidades de una talla y color. El total del negocio se conserva.",14f))
        content.addView(retailButton("Origen: ${branches.firstOrNull {it.id==origin}?.nombre}") {if(!busy) MaterialAlertDialogBuilder(requireContext()).setTitle("Origen").setItems(branches.map {it.nombre}.toTypedArray()) {_,i ->if(branches[i].id!=origin) MaterialAlertDialogBuilder(requireContext()).setTitle("Cambiar origen").setMessage("Se descartarán los productos seleccionados.").setNegativeButton("Conservar",null).setPositiveButton("Cambiar") {_,_ ->origin=branches[i].id;quantities.clear();changed();load()}.show()}.show()})
        content.addView(retailButton("Destino: ${branches.firstOrNull {it.id==destination}?.nombre ?: "Elegir sucursal"}") {if(!busy) {val options=branches.filter {it.id!=origin};MaterialAlertDialogBuilder(requireContext()).setTitle("Destino").setItems(options.map {it.nombre}.toTypedArray()) {_,i ->destination=options[i].id;changed();render()}.show()}})
        if(branches.size<2) content.addView(retailText("Crea otra sucursal desde Gestión para hacer un traslado."))
        content.addView(retailButton("Agregar talla / color") {if(!busy) showForm("Buscar producto",listOf(FormField("Nombre, SKU, talla o color"))) {input ->
            val matches=variants.filter {it.stock_actual!=null && it.stock_actual>0 && "${it.producto?.nombre} ${it.sku} ${it.talla} ${it.color}".contains(input[0],true)}.take(100)
            require(matches.isNotEmpty()) {"No hay existencias que coincidan en la sucursal de origen"}
            MaterialAlertDialogBuilder(requireContext()).setTitle("Producto en origen").setItems(matches.map {"${it.sku} · ${it.talla.orEmpty()} / ${it.color.orEmpty()} · ${it.stock_actual} uds."}.toTypedArray()) {_,index ->
                val row=matches[index];showForm("Trasladar ${row.sku}",listOf(FormField("Unidades",(quantities[row.id] ?: 1).toString(),true))) {values ->val amount=values[0].toIntOrNull();require(amount!=null && amount in 1..requireNotNull(row.stock_actual)) {"Cantidad entera mayor a cero y menor o igual al stock de origen"};require(quantities.size<100 || quantities.containsKey(row.id));quantities[requireNotNull(row.id)]=amount;changed();render()}
            }.show()
        }})
        quantities.forEach {(id,amount) ->content.addView(retailButton("${variants.firstOrNull {it.id==id}?.sku ?: id} · $amount unidades · Quitar") {if(!busy) {quantities.remove(id);changed();render()}})}
        content.addView(retailButton("Motivo: ${reason.ifBlank {"Escribir motivo"}}") {if(!busy) showForm("Motivo del traslado",listOf(FormField("Motivo",reason))) {values ->require(values[0].trim().length in 1..200);reason=values[0].trim();changed();render()}})
        content.addView(retailButton("Revisar traslado",true) {if(!busy) {
            if(destination==null || destination==origin || quantities.isEmpty() || reason.isBlank()) {failure(IllegalArgumentException("Elige destino, productos y motivo"));return@retailButton}
            MaterialAlertDialogBuilder(requireContext()).setTitle("Confirmar traslado").setMessage("${branches.first {it.id==origin}.nombre} → ${branches.first {it.id==destination}.nombre}\n${quantities.values.sum()} unidades de ${quantities.size} variantes\n$reason\nSe guardará con un identificador único y podrás revisar la sincronización.").setNegativeButton("Revisar",null).setPositiveButton("Confirmar") {_,_ ->save()}.show()
        }}.apply {isEnabled=!busy && branches.size>1})
        content.addView(retailText("Historial de traslados",20f))
        if(history.isEmpty()) content.addView(retailText("No hay traslados cargados. Actualiza con conexión para consultar el servidor.",14f))
        history.forEach {row ->content.addView(retailText("#${row.str("id")} · ${row.str("origen_nombre")} → ${row.str("destino_nombre")}\n${row.str("motivo")} · ${row.str("creado")}\n"+row["detalle"]?.jsonArray.orEmpty().joinToString(" · ") {"Variante ${it.jsonObject.str("variante_id")}: ${it.jsonObject.str("cantidad")} uds."},14f))}
        content.addView(retailButton("Actualizar historial") {loadHistory(false)})
        if(more && history.isNotEmpty()) content.addView(retailButton("Cargar más") {loadHistory(true)})
    }
    private fun loadHistory(next:Boolean) {viewLifecycleOwner.lifecycleScope.launch {try {
        val db=DajhoDatabase.getInstance(requireContext());if(!requireContext().hasInternetConnection()) {if(!next) history=db.retailCache(owner,business,"transfers")?.let {ScreenArgs.json.parseToJsonElement(it).jsonArray.map {v ->v.jsonObject}}.orEmpty();more=false;render();return@launch}
        val page=SupabaseModule.client.postgrest.rpc("listar_traslados",buildJsonObject {put("p_negocio",business);put("p_offset",if(next) history.size else 0)}).decodeAs<JsonArray>().map {it.jsonObject}
        history=if(next) history+page else page;more=page.size==200;if(!next) db.saveRetailCache(owner,business,"transfers",JsonArray(page).toString());render()
    } catch(e:Exception) {failure(e)}}}
    private fun save() {busy=true;render();viewLifecycleOwner.lifecycleScope.launch {try {
        require(BusinessSession.selectedId==business && SyncManager.ownerFor(business)==owner) {"El negocio o la sesión cambiaron"}
        val payload=buildJsonObject {put("p_negocio",business);put("p_origen",origin);put("p_destino",destination);put("p_solicitud",request);put("p_motivo",reason);put("p_items",buildJsonArray {quantities.forEach {(id,amount) ->add(buildJsonObject {put("variante_id",id);put("cantidad",amount)})}})}
        DajhoDatabase.getInstance(requireContext()).saveTransferLocal(business,owner,payload,request)
        quantities.clear();reason="";changed();SyncManager.notifyChanged();SyncManager.triggerSync(requireContext());AppFeedback.makeText(content,"Traslado guardado. Revisa su confirmación en Sincronización.",AppFeedback.LENGTH_LONG,AppFeedback.Kind.PENDING).show();load()
    } catch(e:Exception) {failure(e)} finally {busy=false;render()}}}
}

fun DajhoDatabase.saveTransferLocal(business:Long,owner:String,payload:JsonObject,request:String):Long=atomic {
    readPending().firstOrNull {it.ownerId==owner && it.negocioId==business && it.requestId==request}?.let {require(ScreenArgs.json.parseToJsonElement(it.payloadJson)==payload);return@atomic it.id}
    val origin=payload.getValue("p_origen").jsonPrimitive.long;val destination=payload.getValue("p_destino").jsonPrimitive.long;require(origin!=destination)
    val items=payload.getValue("p_items").jsonArray;require(items.size in 1..100);val old=mutableListOf<VarianteDto>();val updates=mutableListOf<VarianteDto>()
    require(items.map {it.jsonObject.getValue("variante_id").jsonPrimitive.long}.distinct().size==items.size)
    items.forEach {element ->val row=element.jsonObject;val id=row.getValue("variante_id").jsonPrimitive.long
        require(listOf(origin,destination).none {branch ->hasPending(PendingScope(owner,business,PendingResource.STOCK,branch,id))}) {"Sincroniza las operaciones de estas variantes antes de trasladar stock"}
        val quantity=row.getValue("cantidad").jsonPrimitive.int;val source=branchVariants(owner,business,origin).firstOrNull {it.id==id} ?: error("Producto sin copia local en origen");require(quantity>0 && quantity<=requireNotNull(source.stock_actual)) {"Stock insuficiente"};old.add(source);updates.add(source.copy(stock_actual=source.stock_actual-quantity))
        val target=branchVariants(owner,business,destination).firstOrNull {it.id==id}
        if(target!=null) {old.add(target);updates.add(target.copy(stock_actual=(target.stock_actual ?: 0)+quantity))}
    }
    val effects=buildJsonObject {put("transfer_effects",true);put("variants",ScreenArgs.json.encodeToJsonElement(old))}
    val id=insertOwnedPending(business,"trasladar_stock",payload.toString(),request,owner,effects.toString());updates.forEach {writeOperationVariant(owner,business,it)};id
}
