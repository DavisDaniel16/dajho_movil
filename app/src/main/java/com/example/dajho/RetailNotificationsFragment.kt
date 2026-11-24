package com.example.dajho

import android.Manifest
import android.os.Bundle
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.fragment.app.Fragment
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.google.android.material.switchmaterial.SwitchMaterial
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString

class RetailNotificationsFragment:Fragment() {
    private lateinit var content:LinearLayout;private var activityRows=emptyList<RetailActivity>();private var more=false;private var loading=false
    private val permission=registerForActivityResult(ActivityResultContracts.RequestPermission()) {load()}
    override fun onCreateView(inflater:LayoutInflater,container:ViewGroup?,state:Bundle?):View {content=LinearLayout(requireContext()).apply {orientation=LinearLayout.VERTICAL;setPadding(20.retailDp,12.retailDp,20.retailDp,24.retailDp)};return ScrollView(requireContext()).apply {addView(content)}}
    override fun onViewCreated(view:View,state:Bundle?) {parentFragmentManager.setFragmentResultListener(HomeActivity.RESULTADO_CONEXION,viewLifecycleOwner) {_,_ ->load()};load()}
    private fun load(next:Boolean=false) {if(loading) return;loading=true;viewLifecycleOwner.lifecycleScope.launch {try {
        val session=BusinessSession.current(requireContext()) ?: error("Selecciona un negocio");val business=requireNotNull(session.negocio_id);val owner=SyncManager.ownerFor(business);val db=DajhoDatabase.getInstance(requireContext())
        if(!next) {runCatching {RetailNotifications.refresh(requireContext(),owner,business,session.rol=="propietario")}.onFailure {if(it is kotlinx.coroutines.CancellationException) throw it}}
        val page=RetailNotifications.activities(requireContext(),owner,business,if(next) activityRows.size else 0);activityRows=if(next) activityRows+page else page;more=page.size==200
        content.removeAllViews();content.addView(retailText("Avisos y actividad",24f));content.addView(retailText("Recordatorios del negocio en este dispositivo. Los avisos se comprueban periódicamente; Android decide cuándo ejecutarlos.",14f))
        content.addView(retailButton(if(RetailNotifications.allowed(requireContext())) "Notificaciones habilitadas · Ajustes" else "Activar notificaciones") {
            if(Build.VERSION.SDK_INT>=33 && androidx.core.content.ContextCompat.checkSelfPermission(requireContext(),Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,requireContext().packageName))
        })
        listOf("vencimientos" to "Vencimientos de cobros y pagos","stock" to "Agotados y stock mínimo","equipo" to "Actividad de otros usuarios").forEach {(key,label) ->content.addView(SwitchMaterial(requireContext()).apply {text=label;minHeight=48.retailDp;isChecked=RetailNotifications.enabled(requireContext(),owner,business,key);setOnCheckedChangeListener {_,enabled ->RetailNotifications.setEnabled(requireContext(),owner,business,key,enabled)}})}
        val receipts=db.retailCache(owner,business,"receivables")?.let {ScreenArgs.json.decodeFromString<List<DeudaDto>>(it)}.orEmpty()
        val allowedBranches=StockBranchRepository.context(requireContext(),business,owner,false).sucursales.map {it.id}.toSet()
        val stocks=db.cachedBranches(owner,business).filter {it in allowedBranches}.flatMap {db.branchVariants(owner,business,it)}
        val notices=RetailAlertRules.notices(RetailDates.today(),receipts,if(session.rol=="propietario") db.payables(owner,business) else emptyList(),stocks)
        content.addView(retailText("Para revisar",20f))
        if(notices.isEmpty()) content.addView(retailText("Sin alertas en los datos descargados. Abre Inventario en cada sucursal para incluir sus existencias.",14f))
        notices.forEach {notice ->content.addView(retailButton("${notice.title}\n${notice.detail}") {(activity as? HomeActivity)?.replaceFragment(if(notice.kind=="stock") InventarioFragment() else DeudasOverviewFragment().apply {arguments=Bundle().apply {putBoolean("payables",notice.key.startsWith("pagar:"))}})})}
        content.addView(retailText("Actividad del negocio",20f));if(activityRows.isEmpty()) content.addView(retailText("No hay actividad descargada."))
        activityRows.forEach {row ->content.addView(retailText("${row.titulo}\n${row.detalle}\n${row.fecha.take(19).replace('T',' ')} · ${if(row.usuario_id==owner) "Mi usuario" else "Equipo"}",14f))}
        content.addView(retailButton("Actualizar") {load()});if(more) content.addView(retailButton("Cargar más actividad") {load(true)})
    } catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;content.removeAllViews();content.addView(retailText(e.userMessage("cargar los avisos")));content.addView(retailButton("Reintentar") {load()})} finally {loading=false}}}
    override fun onResume() {super.onResume();if(::content.isInitialized) load()}
}
