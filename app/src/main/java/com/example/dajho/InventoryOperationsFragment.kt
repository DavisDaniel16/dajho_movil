package com.example.dajho

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*
import java.util.UUID

class InventoryOperationsFragment:Fragment() {
    private lateinit var content:LinearLayout
    private var variants=emptyList<VarianteDto>()
    private val counts=linkedMapOf<Long,Int>()
    private var imported=emptyList<InventoryImportRow>()
    private var request=UUID.randomUUID().toString()
    private var branch:Long?=null
    private var business=0L
    private var owner:String?=null
    private var busy=false
    private val Int.dp get()=(this*resources.displayMetrics.density).toInt()
    private val openCsv=registerForActivityResult(ActivityResultContracts.OpenDocument()) {uri ->
        if(uri!=null) viewLifecycleOwner.lifecycleScope.launch {
            try {
                val source=withContext(Dispatchers.IO) {requireContext().contentResolver.openInputStream(uri)?.use {stream ->
                    val output=java.io.ByteArrayOutputStream();val buffer=ByteArray(4096)
                    while(true) {val read=stream.read(buffer);if(read<0) break;require(output.size()+read<=200000) {"El archivo supera 200 KB"};output.write(buffer,0,read)}
                    output.toByteArray().toString(Charsets.UTF_8)
                } ?: error("No se pudo abrir el archivo")}
                imported=InventoryCsv.parse(source,variants.mapNotNull {it.sku}.toSet());request=UUID.randomUUID().toString();render()
            } catch(e:Exception) {failure(e)}
        }
    }
    private val saveTemplate=registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {uri ->
        if(uri!=null) try {requireContext().contentResolver.openOutputStream(uri)?.use {it.write((InventoryCsv.HEADER+"\nCamiseta,CAM-001,DAJHO,5.00,10.00,7.00,20,3\n").toByteArray(Charsets.UTF_8))};AppFeedback.makeText(content,"Plantilla guardada",AppFeedback.LENGTH_SHORT,AppFeedback.Kind.SUCCESS).show()} catch(e:Exception) {failure(e)}
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state);owner=state?.getString("inventory_owner");request=state?.getString("inventory_request") ?: request;branch=state?.getLong("inventory_branch")?.takeIf {it>0}
        state?.getString("inventory_counts")?.let {counts.putAll(ScreenArgs.json.decodeFromString<Map<Long,Int>>(it))}
        state?.getString("inventory_import")?.let {imported=ScreenArgs.json.decodeFromString(it)}
        state?.getString("inventory_variants")?.let {variants=ScreenArgs.json.decodeFromString(it)}
    }
    override fun onSaveInstanceState(out:Bundle) {
        super.onSaveInstanceState(out);out.putString("inventory_owner",owner);out.putLong("inventory_branch",branch ?: 0);out.putString("inventory_request",request);out.putString("inventory_counts",ScreenArgs.json.encodeToString(counts.toMap()))
        out.putString("inventory_import",ScreenArgs.json.encodeToString(imported));out.putString("inventory_variants",ScreenArgs.json.encodeToString(variants))
    }
    override fun onCreateView(inflater:LayoutInflater,container:ViewGroup?,state:Bundle?):View {
        content=LinearLayout(requireContext()).apply {orientation=LinearLayout.VERTICAL;setPadding(16.dp,16.dp,16.dp,24.dp)}
        return retailBranchRoot(ScrollView(requireContext()).apply {setBackgroundResource(R.color.bg_app);addView(content)})
    }
    override fun onViewCreated(view:View,state:Bundle?) {bindRetailBranch(view,{counts.isNotEmpty() || imported.isNotEmpty()}) {counts.clear();imported=emptyList();branch=null;request=UUID.randomUUID().toString();load()};load()}
    private fun label(text:String,size:Float=16f)=TextView(requireContext()).apply {this.text=text;textSize=size;setTextColor(androidx.core.content.ContextCompat.getColor(context,R.color.text_primary));setPadding(8.dp,8.dp,8.dp,8.dp)}
    private fun button(text:String,action:()->Unit)=MaterialButton(requireContext(),null,com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {this.text=text;isAllCaps=false;minimumHeight=48.dp;isEnabled=!busy;setOnClickListener {action()}}
    private fun failure(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;AppFeedback.makeText(content,e.userMessage(),AppFeedback.LENGTH_LONG,AppFeedback.Kind.ERROR).show()}
    private fun load() {
        viewLifecycleOwner.lifecycleScope.launch {try {
            val session=BusinessSession.current() ?: error("Selecciona un negocio");require(session.rol=="propietario") {"Solo el propietario puede modificar inventario"};business=requireNotNull(session.negocio_id)
            val account=SyncManager.ownerFor(business)
            require(owner==null || owner==account) {"El conteo pertenece a otra cuenta; vuelve a abrir inventario"};owner=account
            val selected=StockBranchRepository.ensureSelected(requireContext(),business)
            require(branch==null || branch==selected.id) {"El conteo pertenece a otra sucursal"};branch=selected.id
            if(counts.isEmpty()) variants=CatalogRepository.load(business,context=requireContext(),forceRefresh=true)
            render()
        } catch(e:Exception) {failure(e)}}
    }
    private fun render() {
        content.removeAllViews();content.addView(label("Conteo e importación",24f))
        content.addView(label("Los cambios se confirman juntos en el servidor. Si alguien modifica el stock durante el conteo, actualiza antes de reintentarlo.",14f))
        content.addView(button("Buscar producto para contar") {
            showForm("Conteo físico",listOf(FormField("Buscar nombre o SKU"))) {values ->
                val rows=variants.filter {"${it.sku} ${it.producto?.nombre}".contains(values[0],true)}.take(100)
                require(rows.isNotEmpty()) {"No hay coincidencias"}
                MaterialAlertDialogBuilder(requireContext()).setTitle("Producto").setItems(rows.map {"${it.producto?.nombre} · ${it.sku} · Stock ${it.stock_actual}"}.toTypedArray()) {_,index ->
                    val v=rows[index]
                    showForm("Existencias de ${v.sku}",listOf(FormField("Stock contado",(counts[v.id] ?: v.stock_actual ?: 0).toString(),true))) {fields ->
                        val quantity=fields[0].toIntOrNull();require(quantity!=null && quantity in 0..1000000) {"Usa una cantidad entera válida"}
                        counts[requireNotNull(v.id)]=quantity;request=UUID.randomUUID().toString();render()
                    }
                }.show()
            }
        })
        counts.forEach {(id,quantity) ->val v=variants.firstOrNull {it.id==id};content.addView(button("${v?.sku} · Sistema: ${v?.stock_actual} → Contado: $quantity · Quitar") {counts.remove(id);request=UUID.randomUUID().toString();render()})}
        if(counts.isNotEmpty()) content.addView(button("Revisar y confirmar conteo (${counts.size})") {
            showForm("Confirmar conteo",listOf(FormField("Motivo del ajuste"))) {values ->
                require(values[0].isNotBlank()) {"Escribe el motivo"}
                val data=buildJsonArray {counts.forEach {(id,quantity) ->add(buildJsonObject {put("variante_id",id);put("esperado",variants.first {it.id==id}.stock_actual);put("stock",quantity);put("motivo",values[0])})}}
                submit("conteo",data)
            }
        })
        content.addView(label("Importar productos nuevos",20f))
        content.addView(label("Archivo CSV UTF-8, hasta 100 filas. Las columnas son nombre, SKU, marca, costo, precio, precio mínimo, stock y stock mínimo. Los SKU existentes o repetidos se rechazan.",14f))
        content.addView(button("Guardar plantilla CSV") {saveTemplate.launch("plantilla_inventario_DAJHO.csv")})
        content.addView(button("Seleccionar archivo CSV") {openCsv.launch(arrayOf("text/*","application/vnd.ms-excel","application/csv","application/octet-stream"))})
        if(imported.isNotEmpty()) {
            content.addView(label("Vista previa: ${imported.size} productos",20f))
            imported.forEach {row ->content.addView(label("${row.nombre} · ${row.sku}\nCosto $${row.costo} · Venta $${row.precio} · Mínimo $${row.minimo}\nStock ${row.stock} · Alerta ${row.stock_minimo}"))}
            content.addView(button("Confirmar importación") {
                MaterialAlertDialogBuilder(requireContext()).setTitle("Importar ${imported.size} productos").setMessage("Se creará el lote completo. Si una fila falla, no se guardará ninguna.")
                    .setNegativeButton("Revisar",null).setPositiveButton("Importar") {_,_ ->viewLifecycleOwner.lifecycleScope.launch {try {submit("importar",ScreenArgs.json.encodeToJsonElement(imported).jsonArray)} catch(e:Exception) {failure(e)}}}.show()
            })
            content.addView(button("Descartar archivo") {imported=emptyList();request=UUID.randomUUID().toString();render()})
        }
        content.addView(button("Actualizar y reiniciar conteo") {MaterialAlertDialogBuilder(requireContext()).setTitle("Reiniciar conteo").setMessage("Se descartarán las cantidades anotadas.").setNegativeButton("Volver",null).setPositiveButton("Actualizar") {_,_ ->counts.clear();request=UUID.randomUUID().toString();load()}.show()})
    }
    private suspend fun submit(mode:String,data:JsonArray) {
        require(!busy) {"Ya hay una operación en curso"}
        require(requireContext().hasInternetConnection()) {"Conéctate para confirmar el inventario"}
        val account=requireNotNull(owner) {"Vuelve a cargar el inventario"}
        require(SyncManager.ownerFor(business)==account && BusinessSession.selectedId==business && BusinessSession.branchFor(business)==branch) {"La cuenta, el negocio o la sucursal cambiaron"}
        val db=DajhoDatabase.getInstance(requireContext())
        val entities=data.mapNotNull {(it as? JsonObject)?.get("variante_id")?.jsonPrimitive?.longOrNull}.distinct()
        require(if(entities.size==data.size && entities.isNotEmpty()) entities.none {db.hasPending(PendingScope(account,business,PendingResource.STOCK,branch,it))}
            else !db.hasPending(PendingScope(account,business,PendingResource.STOCK,branch))) {"Sincroniza las operaciones de inventario relacionadas antes de continuar"}
        busy=true;render()
        try {
            SupabaseModule.client.postgrest.rpc("operacion_sucursal",buildJsonObject {put("p_negocio",business);put("p_sucursal",requireNotNull(branch));put("p_solicitud",request);put("p_tipo","inventario");put("p_datos",buildJsonObject {put("modo",mode);put("datos",data)})})
            counts.clear();imported=emptyList();request=UUID.randomUUID().toString()
            variants=CatalogRepository.load(business,context=requireContext(),forceRefresh=true)
            AppFeedback.makeText(content,"Inventario confirmado",AppFeedback.LENGTH_LONG,AppFeedback.Kind.SUCCESS).show()
        } finally {busy=false;render()}
    }
}
