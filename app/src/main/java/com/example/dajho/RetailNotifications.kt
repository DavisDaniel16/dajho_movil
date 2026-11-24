package com.example.dajho

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*
import java.time.LocalDate

@Serializable data class RetailActivity(val id:Long,val usuario_id:String,val tipo:String,val titulo:String,val detalle:String,val fecha:String)
data class RetailNotice(val key:String,val title:String,val detail:String,val kind:String)
enum class RetailStockStatus {
    OUT,
    LOW,
    AVAILABLE
}
object RetailStockStatusRules {
    private const val DEFAULT_LOW_STOCK_LIMIT = 2

    fun classify(stock: Int, minimum: Int): RetailStockStatus {
        if (stock <= 0) return RetailStockStatus.OUT
        val lowStockLimit = if (minimum > 0) minimum else DEFAULT_LOW_STOCK_LIMIT
        return if (stock <= lowStockLimit) RetailStockStatus.LOW else RetailStockStatus.AVAILABLE
    }
}
object RetailAlertRules {
    fun notices(today:LocalDate,receivables:List<DeudaDto>,payables:List<PayableDto>,stock:List<VarianteDto>):List<RetailNotice> {
        val result=mutableListOf<RetailNotice>()
        receivables.filter {(it.id ?: 0)>0 && (it.saldo ?: 0.0)>0}.forEach {row ->
            val due=row.fecha_vencimiento?.let {runCatching {LocalDate.parse(it)}.getOrNull()}
            if(due!=null && due<=today.plusDays(1)) result.add(RetailNotice("cobrar:${row.id}:$today",if(due<today) "Deuda vencida" else "Cobro próximo", "${row.cliente?.nombre ?: "Cliente"} · Saldo $${Money.decimal(row.saldo ?: 0.0)} · Vence $due","vencimientos"))
        }
        payables.filter {it.id>0 && it.saldo>0}.forEach {row ->
            val due=row.vencimiento?.let {runCatching {LocalDate.parse(it)}.getOrNull()}
            if(due!=null && due<=today.plusDays(1)) result.add(RetailNotice("pagar:${row.id}:$today",if(due<today) "Pago a proveedor vencido" else "Pago a proveedor próximo","${row.proveedor_nombre} · Saldo $${Money.decimal(row.saldo)} · Vence $due","vencimientos"))
        }
        stock.forEach {row ->
            val quantity=row.stock_actual ?: return@forEach;val minimum=row.stock_minimo ?: 0
            val status = RetailStockStatusRules.classify(quantity, minimum)
            if(status != RetailStockStatus.AVAILABLE) result.add(RetailNotice("stock:${row.sucursal_id}:${row.id}:$today",if(status==RetailStockStatus.OUT) "Producto agotado" else "Stock bajo","${row.producto?.nombre ?: "Producto"} · ${row.sku} · ${listOfNotNull(row.talla,row.color).joinToString(" / ")} · $quantity unidades","stock"))
        }
        return result.distinctBy {it.key}
    }
}
object RetailNotifications {
    private fun visibleIdentity():String?=when(val status=SupabaseModule.client.auth.sessionStatus.value) {
        is io.github.jan.supabase.gotrue.SessionStatus.Authenticated ->status.session.user?.id
        is io.github.jan.supabase.gotrue.SessionStatus.NetworkError ->BusinessSession.localUserId
        else ->null
    }
    private const val CHANNEL="dajho_operacion"
    fun allowed(context:Context)=NotificationManagerCompat.from(context).areNotificationsEnabled() && (Build.VERSION.SDK_INT<33 || ContextCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
    fun enabled(context:Context,owner:String,business:Long,kind:String)=context.getSharedPreferences("retail_notices",Context.MODE_PRIVATE).getBoolean("$owner:$business:$kind",true)
    fun setEnabled(context:Context,owner:String,business:Long,kind:String,value:Boolean) {context.getSharedPreferences("retail_notices",Context.MODE_PRIVATE).edit().putBoolean("$owner:$business:$kind",value).apply()}
    @Synchronized fun clearVisible(context:Context) {NotificationManagerCompat.from(context).cancelAll()}
    suspend fun activities(context:Context,owner:String,business:Long,offset:Int=0):List<RetailActivity> {
        val db=DajhoDatabase.getInstance(context)
        if(context.hasInternetConnection()) {
            try {
                val rows=SupabaseModule.client.postgrest.rpc("actividad_negocio",buildJsonObject {put("p_negocio",business);put("p_offset",offset)}).decodeList<RetailActivity>()
                if(offset==0) db.saveRetailCache(owner,business,"activity",ScreenArgs.json.encodeToString(rows))
                return rows
            } catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;if(offset>0 || db.retailCache(owner,business,"activity")==null) throw e}
        }
        return if(offset>0) emptyList() else db.retailCache(owner,business,"activity")?.let {ScreenArgs.json.decodeFromString(it)} ?: emptyList()
    }
    suspend fun refresh(context:Context,owner:String,business:Long,isOwner:Boolean) {
        val db=DajhoDatabase.getInstance(context)
        val events=activities(context,owner,business)
        if(context.hasInternetConnection()) {
            runCatching {
                val all=mutableListOf<DeudaDto>()
                do {val page=SupabaseModule.client.postgrest.rpc("deudas_negocio",buildJsonObject {put("p_negocio",business);put("p_offset",all.size)}).decodeList<DeudaDto>();all.addAll(page)} while(page.size==200)
                db.saveRetailCache(owner,business,"receivables",ScreenArgs.json.encodeToString(all))
            }.onFailure {if(it is kotlinx.coroutines.CancellationException) throw it}
            if(isOwner) runCatching {PayableRepository.load(context,business,owner)}.onFailure {if(it is kotlinx.coroutines.CancellationException) throw it}
            db.cachedBranches(owner,business).forEach {branch ->runCatching {CatalogRepository.refreshBranch(context,business,branch,owner)}.onFailure {if(it is kotlinx.coroutines.CancellationException) throw it}}
        }
        val receipts=db.retailCache(owner,business,"receivables")?.let {ScreenArgs.json.decodeFromString<List<DeudaDto>>(it)}.orEmpty()
        val allowedBranches=try {StockBranchRepository.context(context,business,owner,context.hasInternetConnection()).sucursales.map {it.id}.toSet()} catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException || e is io.github.jan.supabase.exceptions.RestException) throw e;emptySet<Long>()}
        val stocks=db.cachedBranches(owner,business).filter {it in allowedBranches}.flatMap {db.branchVariants(owner,business,it)}
        val pendingReceipts=db.readPending().any {it.ownerId==owner && it.negocioId==business && it.tipo in setOf("registrar_venta","registrar_venta_libre","abonar_cliente")}
        val alerts=RetailAlertRules.notices(RetailDates.today(),if(pendingReceipts) emptyList() else receipts,if(isOwner) db.payables(owner,business) else emptyList(),stocks)
        val team=events.filter {it.usuario_id!=owner}.take(1).map {RetailNotice("activity:${it.id}",it.titulo,it.detalle,"equipo")}
        if(!allowed(context) || SessionAccess.localUser()?.id!=owner) return
        val manager=context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL,"Actividad y recordatorios",NotificationManager.IMPORTANCE_DEFAULT).apply {description="Vencimientos, inventario y movimientos del negocio";lockscreenVisibility=android.app.Notification.VISIBILITY_PRIVATE})
        for(notice in (alerts+team).filter {notice ->enabled(context,owner,business,notice.kind) && !db.readableDatabase.rawQuery("SELECT 1 FROM delivered_notice WHERE owner_id=? AND negocio_id=? AND notice_key=?",arrayOf(owner,business.toString(),notice.key)).use {it.moveToFirst()}}.take(8)) {
            if(visibleIdentity()!=owner) return
            val values=ContentValues().apply {put("owner_id",owner);put("negocio_id",business);put("notice_key",notice.key);put("created_at",System.currentTimeMillis())}
            val inserted=db.writableDatabase.insertWithOnConflict("delivered_notice",null,values,android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE)
            if(inserted==-1L) continue
            try {
                val intent=Intent(context,HomeActivity::class.java).apply {flags=Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP;putExtra("abrir_avisos",true);putExtra("notice_business",business)}
                val pending=PendingIntent.getActivity(context,(owner+business+notice.key).hashCode(),intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val public=NotificationCompat.Builder(context,CHANNEL).setSmallIcon(R.drawable.ic_inventory).setContentTitle("DAJHO").setContentText("Tienes novedades del negocio").build()
                val notification=NotificationCompat.Builder(context,CHANNEL).setSmallIcon(R.drawable.ic_inventory).setContentTitle(notice.title).setContentText(notice.detail).setStyle(NotificationCompat.BigTextStyle().bigText(notice.detail)).setContentIntent(pending).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public).build()
                synchronized(this) {if(visibleIdentity()!=owner) return;manager.notify((owner+business+notice.key).hashCode(),notification)}
            } catch(e:SecurityException) {db.writableDatabase.delete("delivered_notice","owner_id=? AND negocio_id=? AND notice_key=?",arrayOf(owner,business.toString(),notice.key));return}
        }
        db.writableDatabase.delete("delivered_notice","created_at<?",arrayOf((System.currentTimeMillis()-45L*86400000).toString()))
    }
}
