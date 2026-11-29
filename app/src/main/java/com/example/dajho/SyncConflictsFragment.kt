package com.example.dajho

import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*

class SyncConflictsFragment:Fragment() {
    private lateinit var content:LinearLayout
    override fun onCreateView(inflater:LayoutInflater,container:ViewGroup?,state:Bundle?):View {
        content=LinearLayout(requireContext()).apply {orientation=LinearLayout.VERTICAL;setPadding(20.dp,20.dp,20.dp,32.dp)}
        return ScrollView(requireContext()).apply {setBackgroundResource(R.color.bg_app);addView(content)}
    }
    private val Int.dp get()=(this*resources.displayMetrics.density).toInt()
    override fun onViewCreated(view:View,state:Bundle?) {
        render()
        viewLifecycleOwner.lifecycleScope.launch {SyncManager.changes.collect {render()}}
    }
    private fun label(text:String,size:Float=16f)=TextView(requireContext()).apply {this.text=text;textSize=size;setTextColor(androidx.core.content.ContextCompat.getColor(context,R.color.text_primary));setPadding(0,8.dp,0,8.dp)}
    private fun action(text:String,block:()->Unit)=MaterialButton(requireContext()).apply {this.text=text;isAllCaps=false;setOnClickListener {block()}}
    private fun reviewHistoricalProduct(item: PendingSyncItem, owner: String, business: Long) {
        val ctx = context ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val review = HistoricalProductResolutionService.inspect(ctx, item, owner, business)
                if (BusinessSession.localUserId != owner || BusinessSession.selectedId != business ||
                    BusinessSession.scopeVersion != review.scopeVersion) return@launch
                val details = buildString {
                    review.remote?.let { remote ->
                        fun field(key: String) = remote[key]?.jsonPrimitive?.contentOrNull ?: "Sin asignar"
                        append("Producto #${field("id")}\nNombre: ${field("nombre")}\nMarca: ${field("marca")}\nCategoría: ${field("categoria_id")}\nTemporada: ${field("temporada_id")}\n\n")
                    }
                    if (review.differences.isNotEmpty()) append("Difieren: ${review.differences.joinToString()}. No se reenviará ni resolverá la operación.\n\n")
                    if (review.blockers.isNotEmpty()) append(review.blockers.joinToString("\n") + "\n\n")
                    append(review.explanation)
                }
                val dialog = MaterialAlertDialogBuilder(ctx).setTitle("Revisar edición histórica")
                    .setMessage(details).setNegativeButton("Conservar pendiente", null)
                if (review.canResolve) dialog.setPositiveButton("Registrar estado satisfecho") { _, _ ->
                    viewLifecycleOwner.lifecycleScope.launch {
                        try {
                            HistoricalProductResolutionService.resolve(ctx, review, owner, business)
                            if (BusinessSession.localUserId == owner && BusinessSession.selectedId == business &&
                                BusinessSession.scopeVersion == review.scopeVersion) render()
                        } catch (error: Exception) {
                            if (error is kotlinx.coroutines.CancellationException) throw error
                            logTechnicalFailure("SyncConflicts", "resolveHistoricalProduct", error)
                            AppFeedback.makeText(context, error.userMessage(), AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
                        }
                    }
                }
                dialog.show()
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                logTechnicalFailure("SyncConflicts", "inspectHistoricalProduct", error)
                AppFeedback.makeText(context, error.userMessage(), AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
            }
        }
    }

    private fun render() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val business=BusinessSession.requireId(requireContext());val owner=SyncManager.ownerFor(business)
                val db=DajhoDatabase.getInstance(requireContext())
                val items=db.getPendingSyncItems().filter {it.negocioId==business && it.ownerId==owner}
                val legacy=db.getPendingSyncItems().count {it.negocioId==business && it.ownerId==null}
                content.removeAllViews();content.addView(label("Sincronización",24f))
                content.addView(label("${items.count { PendingResourcePolicy.isActive(it) }} operaciones pendientes. Un rechazo conserva sus datos hasta que se revise."))
                val resolved = items.count { it.status == HistoricalProductResolution.RESOLVED_STATE }
                if (resolved > 0) content.addView(label("$resolved resoluciones explícitas conservadas en esta cuenta."))
                if(legacy>0) content.addView(label("$legacy operaciones antiguas no tienen identidad verificable. No se enviarán automáticamente ni se eliminarán."))
                content.addView(action("Sincronizar ahora") {items.filter {it.status=="reintento"}.forEach {db.retryPending(it.id,owner,business)};SyncManager.triggerSync(requireContext())})
                if(items.isEmpty()) content.addView(label("No hay operaciones de esta cuenta pendientes en este negocio."))
                items.forEach {item ->
                    val card=com.google.android.material.card.MaterialCardView(requireContext()).apply {setCardBackgroundColor(androidx.core.content.ContextCompat.getColor(context,R.color.card_bg));radius=16.dp.toFloat();layoutParams=LinearLayout.LayoutParams(-1,-2).apply {topMargin=12.dp}}
                    val body=LinearLayout(requireContext()).apply {orientation=LinearLayout.VERTICAL;setPadding(16.dp,12.dp,16.dp,12.dp)}
                    body.addView(label("${item.tipo.replace('_',' ')} · ${item.status.replace('_',' ')}",18f))
                    val historicalProduct = item.tipo == "editar_producto" && item.status == "requiere_revision"
                    if (item.status == HistoricalProductResolution.RESOLVED_STATE) {
                        body.addView(label("Solicitud: ${item.requestId}\nEstado solicitado satisfecho tras revisión explícita. Se conservan la operación original y su registro de resolución; no se acredita la ejecución histórica."))
                    } else {
                        body.addView(label("Solicitud: ${item.requestId}\nIntentos: ${item.attempts}\n${item.lastError.orEmpty()}"))
                        if (historicalProduct) body.addView(action("Comprobar estado remoto") { reviewHistoricalProduct(item, owner, business) })
                        else body.addView(action("Reintentar esta operación") {db.retryPending(item.id,owner,business);SyncManager.triggerSync(requireContext());render()})
                    }
                    if(!historicalProduct && ((item.status=="requiere_revision" && item.attempts==1 && (item.lastError?.startsWith("HTTP 4")==true || item.lastError?.startsWith("LOCAL: ")==true)) || (item.status=="pendiente" && item.attempts==0))) {
                        body.addView(action("Cancelar operación local") {
                            MaterialAlertDialogBuilder(requireContext()).setTitle("Cancelar operación local")
                                .setMessage("Se restaurarán sus efectos locales. Solo se permite si aún no se envió o si el servidor rechazó el primer intento. Cancela primero las operaciones posteriores que dependan de ella.")
                                .setNegativeButton("Conservar",null).setPositiveButton("Cancelar operación") {_,_ ->
                                    runCatching {db.cancelLocalPending(item.id,owner,business);SyncManager.notifyChanged();render()}.onFailure {AppFeedback.makeText(context,it.message ?: "Revisa esta operación",AppFeedback.LENGTH_LONG,AppFeedback.Kind.ERROR).show()}
                                }.show()
                        })
                    }
                    card.addView(body);content.addView(card)
                }
            } catch(error:Exception) {
                if(error is kotlinx.coroutines.CancellationException) throw error
                AppFeedback.makeText(context,error.userMessage(),AppFeedback.LENGTH_LONG,AppFeedback.Kind.ERROR).show()
            }
        }
    }
}
