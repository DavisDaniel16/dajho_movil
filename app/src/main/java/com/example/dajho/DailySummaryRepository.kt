package com.example.dajho

import android.content.Context
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.*
import java.time.LocalDate

internal data class DailySummaryDisplay(val summary:ResumenDiaDto,val confirmed:Boolean)

/** A receipt can prove inclusion. Its absence cannot prove that an earlier timed-out RPC did not commit. */
internal object DailySummaryRepository {
    private fun relevant(items:List<PendingSyncItem>,owner:String,business:Long,date:LocalDate) =
        items.filter { item ->
            PendingResourcePolicy.blocks(listOf(item),PendingScope(owner,business,PendingResource.SUMMARY,date=date)) ||
                (item.tipo in setOf("registrar_venta","registrar_venta_libre") &&
                    PendingResourcePolicy.blocks(listOf(item),PendingScope(owner,business,PendingResource.SUMMARY,date=date.minusDays(1))))
        }

    fun cached(db:DajhoDatabase,owner:String,business:Long,date:LocalDate):DailySummaryDisplay? = db.atomic {
        val value=db.getResumenDia(owner,business,date.toString()) ?: return@atomic null
        val pending=relevant(db.readPending(),owner,business,date)
        val previousPending=pending.any {
            it.tipo in setOf("registrar_venta","registrar_venta_libre") &&
                PendingResourcePolicy.blocks(listOf(it),PendingScope(owner,business,PendingResource.SUMMARY,date=date.minusDays(1)))
        }
        val previous=if(previousPending) db.getResumenDia(owner,business,date.minusDays(1).toString()) else null
        DailySummaryDisplay(if(previous!=null) value.copy(ayer=previous.ventas) else value,
            pending.isEmpty() && db.retailCache(owner,business,"daily_summary_confirmed_v1:$date")=="true")
    }

    suspend fun load(context:Context,owner:String,business:Long,date:LocalDate,isCurrent:()->Boolean):DailySummaryDisplay =
        SyncManager.withSyncPaused {
            refresh(DajhoDatabase.getInstance(context),owner,business,date,isCurrent,
                { items -> BalanceRepository.confirmedRequests(business,owner,items) },
                {
                    SupabaseModule.client.postgrest.rpc("resumen_dia",buildJsonObject {
                        put("p_negocio",business);put("p_fecha",date.toString())
                    }).decodeAs<ResumenDiaDto>()
                })
        }

    /** Production orchestration with injectable network boundaries, also exercised by JVM tests. */
    suspend fun refresh(
        db:DajhoDatabase,owner:String,business:Long,date:LocalDate,
        isCurrent:()->Boolean,confirmedRequests:suspend (List<PendingSyncItem>)->Set<String>,
        remote:suspend ()->ResumenDiaDto
    ):DailySummaryDisplay {
        suspend fun checkScope() {
            currentCoroutineContext().ensureActive()
            if(!isCurrent()) throw CancellationException("La cuenta, el negocio o la fecha cambió")
        }
        checkScope()
        val before=db.atomic { db.readPending() to db.getResumenDia(owner,business,date.toString()) }
        val relevantBefore=relevant(before.first,owner,business,date)
        val confirmed=confirmedRequests(relevantBefore.filter {it.ownerId==owner})
        checkScope()
        val base=remote()
        checkScope()
        require(listOf(base.ventas,base.ayer,base.gastos).all {it.isFinite() && it>=0}) { "Respuesta financiera inválida" }
        return db.atomic {
            // No suspension between the last identity check and the guarded write.
            if(!isCurrent()) throw CancellationException("La cuenta, el negocio o la fecha cambió")
            val now=db.readPending()
            val relevantNow=relevant(now,owner,business,date)
            val hasUnconfirmed=relevantNow.any {it.ownerId!=owner || it.requestId !in confirmed}
            val changed=db.getResumenDia(owner,business,date.toString())!=before.second ||
                relevantNow!=relevantBefore
            if(hasUnconfirmed || changed) {
                // Never add an uncertain local amount to a server total: keep its already-applied effects.
                cached(db,owner,business,date)?.copy(confirmed=false)
                    ?: throw LocalDataPendingException()
            } else {
                db.saveResumenDia(owner,business,date.toString(),base.ventas,base.ayer,base.gastos,confirmed=true)
                DailySummaryDisplay(base,true)
            }
        }
    }
}
