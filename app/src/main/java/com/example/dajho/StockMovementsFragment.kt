package com.example.dajho

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc

class StockMovementsFragment:Fragment() {
    private lateinit var content:LinearLayout;private var rows=emptyList<JsonObject>();private var branch:Long?=null;private var more=false;private var busy=false
    override fun onCreateView(inflater:LayoutInflater,container:ViewGroup?,state:Bundle?):View {content=LinearLayout(requireContext()).apply {orientation=LinearLayout.VERTICAL;setPadding(20.retailDp,12.retailDp,20.retailDp,24.retailDp)};return retailBranchRoot(ScrollView(requireContext()).apply {addView(content)})}
    override fun onViewCreated(view:View,state:Bundle?) {bindRetailBranch(view) {rows=emptyList();load()};load()}
    private fun render() {
        content.removeAllViews();content.addView(retailText("Movimientos de inventario",24f));content.addView(retailText("Entradas, ventas, conteos, anulaciones y traslados de la sucursal seleccionada. El historial comienza con la activación del stock por sucursal.",14f))
        if(rows.isEmpty()) content.addView(retailText("No hay movimientos descargados para esta sucursal."))
        rows.forEach {row ->content.addView(retailText("${row.str("nombre")} · ${row.str("sku")}\n${row.str("talla")} / ${row.str("color")} · ${row.str("tipo").replace('_',' ')}\n${row.str("stock_anterior")} → ${row.str("stock_nuevo")} unidades · ${row.str("fecha").take(19).replace('T',' ')}",14f))}
        content.addView(retailButton("Actualizar") {load()});if(more) content.addView(retailButton("Cargar más") {load(true)})
    }
    private fun load(next:Boolean=false) {if(busy) return;busy=true;viewLifecycleOwner.lifecycleScope.launch {try {
        val business=BusinessSession.requireId(requireContext());val owner=SyncManager.ownerFor(business);val selected=StockBranchRepository.ensureSelected(requireContext(),business).id;val db=DajhoDatabase.getInstance(requireContext())
        if(branch!=selected) {rows=emptyList();branch=selected};val key="stock_movements:$selected"
        if(requireContext().hasInternetConnection()) {
            val page=SupabaseModule.client.postgrest.rpc("movimientos_sucursal",buildJsonObject {put("p_negocio",business);put("p_sucursal",selected);put("p_offset",if(next) rows.size else 0)}).decodeAs<JsonArray>().map {it.jsonObject}
            if(BusinessSession.branchFor(business)!=selected) return@launch
            rows=if(next) rows+page else page;more=page.size==200;if(!next) db.saveRetailCache(owner,business,key,JsonArray(page).toString())
        } else {rows=db.retailCache(owner,business,key)?.let {ScreenArgs.json.parseToJsonElement(it).jsonArray.map {row ->row.jsonObject}}.orEmpty();more=false}
        render()
    } catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;content.removeAllViews();content.addView(retailText(e.userMessage("cargar movimientos")));content.addView(retailButton("Reintentar") {load()})} finally {busy=false}}}
}
