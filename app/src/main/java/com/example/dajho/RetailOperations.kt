package com.example.dajho

import android.content.ContentValues
import android.content.Context
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*
import java.time.LocalDate
import java.time.ZoneId

object RetailDates {fun today():LocalDate=LocalDate.now(ZoneId.of("America/Guayaquil"))}
@Serializable data class RetailSupplier(val id:Long,val nombre:String,val telefono:String?=null)
object SupplierRepository {
    suspend fun load(context:Context,business:Long,owner:String):List<RetailSupplier> {
        val db=DajhoDatabase.getInstance(context)
        if(context.hasInternetConnection()) {
            try {
                val all=mutableListOf<RetailSupplier>()
                do {
                    val page=SupabaseModule.client.postgrest.rpc("listar_gestion",buildJsonObject {put("p_negocio",business);put("p_modulo","proveedor");put("p_offset",all.size)}).decodeList<RetailSupplier>();all.addAll(page)
                } while(page.size==200)
                db.saveRetailCache(owner,business,"providers",ScreenArgs.json.encodeToString(all));return all
            } catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;if(db.retailCache(owner,business,"providers")==null) throw e}
        }
        return db.retailCache(owner,business,"providers")?.let {ScreenArgs.json.decodeFromString(it)} ?: emptyList()
    }
}
object PayableRepository {
    suspend fun load(context:Context,business:Long,owner:String):List<PayableDto> {
        val db=DajhoDatabase.getInstance(context)
        if(context.hasInternetConnection() && !db.payablePending(owner,business)) {
            try {
                val rows=mutableListOf<PayableDto>()
                do {val page=SupabaseModule.client.postgrest.rpc("listar_cuentas_pagar",buildJsonObject {put("p_negocio",business);put("p_offset",rows.size)}).decodeList<PayableDto>();rows.addAll(page)} while(page.size==200)
                return db.atomic {if(db.payablePending(owner,business)) db.payables(owner,business) else rows.also {db.savePayables(owner,business,it)}}
            } catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;if(db.retailCache(owner,business,"payables")==null) throw e}
        }
        return db.payables(owner,business)
    }
}
fun DajhoDatabase.payablePending(owner:String,business:Long):Boolean=readPending().any {it.ownerId==owner && it.negocioId==business && it.tipo in setOf("registrar_gasto_comercio","abonar_proveedor")}
private fun DajhoDatabase.retailEffects(owner:String,business:Long,date:String,restorePayables:Boolean):JsonObject=buildJsonObject {
    put("retail_effects",true);put("date",date);put("restore_payables",restorePayables)
    if(restorePayables) put("payables",retailCache(owner,business,"payables"))
    put("summary",getResumenDia(business,date)?.let {buildJsonObject {put("ventas",it.ventas);put("ayer",it.ayer);put("gastos",it.gastos)}} ?: JsonNull)
}
fun DajhoDatabase.saveRetailExpense(business:Long,owner:String,data:JsonObject,request:String):Long=atomic {
    val payload=buildJsonObject {put("p_negocio",business);put("p_solicitud",request);put("p_datos",data)}
    readPending().firstOrNull {it.ownerId==owner && it.negocioId==business && it.requestId==request}?.let {require(ScreenArgs.json.parseToJsonElement(it.payloadJson)==payload) {"El gasto ya tiene otros datos"};return@atomic it.id}
    val amount=Money.amount(data.getValue("monto").jsonPrimitive.content);require(amount.signum()>0) {"El monto debe ser positivo"}
    val date=LocalDate.parse(data.getValue("fecha").jsonPrimitive.content);require(date<=RetailDates.today()) {"La fecha no puede ser futura"}
    val paid=data["pagado"]?.jsonPrimitive?.booleanOrNull ?: true
    val provider=data["proveedor_id"]?.jsonPrimitive?.longOrNull
    val category=data.getValue("categoria").jsonPrimitive.content.trim();require(category.length in 1..80) {"Selecciona la categoría"}
    val due=data["vencimiento"]?.jsonPrimitive?.contentOrNull?.takeIf {it.isNotBlank()};due?.let {require(LocalDate.parse(it)>=date) {"Revisa el vencimiento"}}
    if(paid) validateExpensePayment(data["metodo"]?.jsonPrimitive?.content.orEmpty(),data["referencia"]?.jsonPrimitive?.contentOrNull.orEmpty(),business)
    else require(provider!=null && provider>0) {"Selecciona el proveedor de esta cuenta por pagar"}
    val id=insertOwnedPending(business,"registrar_gasto_comercio",payload.toString(),request,owner,retailEffects(owner,business,date.toString(),!paid).toString())
    if(paid) addGastoLocalAResumen(business,date.toString(),amount.toDouble())
    else {
        val suppliers=retailCache(owner,business,"providers")?.let {ScreenArgs.json.decodeFromString<List<RetailSupplier>>(it)}.orEmpty()
        val supplier=suppliers.firstOrNull {it.id==provider}
        val debt=PayableDto(-id,business,requireNotNull(provider),supplier?.nombre ?: "Proveedor #$provider",supplier?.telefono,category,data["descripcion"]?.jsonPrimitive?.contentOrNull,amount.toDouble(),amount.toDouble(),date.toString(),due)
        savePayables(owner,business,listOf(debt)+payables(owner,business))
    }
    id
}
private fun DajhoDatabase.validateExpensePayment(method:String,reference:String,business:Long) {
    require(method in listOf("efectivo","transferencia","qr")) {"Método de pago inválido"}
    if(method!="efectivo") require(reference.isNotBlank() && reference.length<=120) {"La transferencia y QR requieren referencia"}
    else require(isCajaAbierta(business)) {"Confirma que la caja esté abierta para pagar en efectivo"}
}
fun DajhoDatabase.saveSupplierPayment(business:Long,owner:String,payload:JsonObject,request:String):Long=atomic {
    readPending().firstOrNull {it.ownerId==owner && it.negocioId==business && it.requestId==request}?.let {require(ScreenArgs.json.parseToJsonElement(it.payloadJson)==payload) {"El abono ya tiene otros datos"};return@atomic it.id}
    val account=payload.getValue("p_cuenta").jsonPrimitive.long;require(account>0) {"Sincroniza primero la cuenta por pagar"}
    val rows=payables(owner,business);val debt=rows.firstOrNull {it.id==account} ?: error("Actualiza las cuentas por pagar")
    val amount=Money.amount(payload.getValue("p_monto").jsonPrimitive.content);require(amount.signum()>0 && amount<=Money.decimal(debt.saldo)) {"El abono no puede superar el saldo disponible"}
    val method=payload.getValue("p_metodo").jsonPrimitive.content;val ref=payload["p_referencia"]?.jsonPrimitive?.contentOrNull.orEmpty()
    validateExpensePayment(method,ref,business)
    val date=payload["p_fecha"]?.jsonPrimitive?.contentOrNull ?: RetailDates.today().toString()
    require(LocalDate.parse(date)<=RetailDates.today() && date>=debt.fecha) {"Revisa la fecha del abono"}
    val id=insertOwnedPending(business,"abonar_proveedor",payload.toString(),request,owner,retailEffects(owner,business,date,true).toString())
    val balance=Money.decimal(debt.saldo)-amount
    savePayables(owner,business,rows.map {if(it.id!=account) it else it.copy(saldo=balance.toDouble(),estado=if(balance.signum()==0) "pagado" else "pendiente",pagos=listOf(SupplierPayment(-id,amount.toDouble(),method,ref,date))+it.pagos)})
    addGastoLocalAResumen(business,date,amount.toDouble());id
}
internal fun DajhoDatabase.restoreRetailEffects(owner:String,business:Long,effects:JsonObject) {
    if(effects["restore_payables"]?.jsonPrimitive?.booleanOrNull==true) {
        val old=effects["payables"]?.jsonPrimitive?.contentOrNull
        if(old==null) writableDatabase.delete("retail_cache","owner_id=? AND negocio_id=? AND kind='payables'",arrayOf(owner,business.toString())) else saveRetailCache(owner,business,"payables",old)
    }
    val date=effects.getValue("date").jsonPrimitive.content;val summary=effects["summary"] as? JsonObject
    if(summary==null) writableDatabase.delete("resumen_dia","negocio_id=? AND fecha=?",arrayOf(business.toString(),date))
    else saveResumenDia(business,date,summary.getValue("ventas").jsonPrimitive.double,summary.getValue("ayer").jsonPrimitive.double,summary.getValue("gastos").jsonPrimitive.double)
}
