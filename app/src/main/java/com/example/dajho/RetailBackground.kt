package com.example.dajho

import android.content.Context
import androidx.work.*
import java.util.concurrent.TimeUnit

object RetailBackground {
    fun install(context:Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("dajho-retail-maintenance",ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<RetailMaintenanceWorker>(15,TimeUnit.MINUTES).build())
        schedulePending(context)
    }
    fun schedulePending(context:Context) {
        val manager = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        val db=DajhoDatabase.getInstance(context)
        db.readPending().filter {it.ownerId!=null && it.status !in setOf("requiere_revision","identidad_pendiente")}.map {requireNotNull(it.ownerId) to it.negocioId}.distinct().forEach {(owner,business) ->
            val request=OneTimeWorkRequestBuilder<RetailSyncWorker>()
                .setInputData(workDataOf("owner" to owner,"business" to business))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,10,TimeUnit.SECONDS).build()
            manager.enqueueUniqueWork("dajho-sync-${owner.hashCode()}-$business",ExistingWorkPolicy.KEEP,request)
        }
    }
}
class RetailSyncWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params) {
    override suspend fun doWork():Result {
        val owner=inputData.getString("owner") ?: return Result.failure();val business=inputData.getLong("business",0)
        if(business<=0 || SessionAccess.localUser()?.id!=owner) return Result.success()
        return try {if(SyncManager.syncBusiness(applicationContext,owner,business)) Result.retry() else Result.success()}
        catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;Result.retry()}
    }
}
class RetailMaintenanceWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params) {
    override suspend fun doWork():Result {
        return try {
            val owner=SessionAccess.localUser()?.id ?: return Result.success()
            val memberships=BusinessSession.memberships(applicationContext,forceRefresh=true)
            for(membership in memberships) {
                val business=membership.negocio_id ?: continue
                if(applicationContext.hasInternetConnection()) SyncManager.syncBusiness(applicationContext,owner,business)
                RetailNotifications.refresh(applicationContext,owner,business,membership.rol=="propietario")
            }
            Result.success()
        } catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;Result.retry()}
    }
}
