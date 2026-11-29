package com.example.dajho

import android.content.Context
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

object CustomerRepository {
    suspend fun clients(business: Long, context: Context? = null): List<ClienteDto> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val db = context?.let { DajhoDatabase.getInstance(it) }
        val owner = context?.let { SyncManager.ownerFor(business) }

        if (context != null && context.hasInternetConnection()) {
            try {
                val all = mutableListOf<ClienteDto>()
                do {
                    val page = SupabaseModule.client.postgrest.rpc("listar_gestion", buildJsonObject {
                        put("p_negocio", business)
                        put("p_modulo", "cliente")
                        put("p_offset", all.size)
                    }).decodeList<ClienteDto>()
                    all.addAll(page)
                } while (page.size == 200)

                require(owner==SyncManager.ownerFor(business)) { "La cuenta cambió" }
                db?.saveClientes(business, all)
                return@withContext all
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (db != null) {
                    return@withContext db.getClientes(business)
                }
                throw e
            }
        } else if (db != null) {
            return@withContext db.getClientes(business)
        }

        return@withContext emptyList()
    }

    suspend fun debts(business: Long, context: Context? = null): List<DeudaDto> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val db = context?.let { DajhoDatabase.getInstance(it) }
        val owner = context?.let { SyncManager.ownerFor(business) }
        if (db != null && db.hasLocalPending(business)) return@withContext db.getDeudas(business)

        if (context != null && context.hasInternetConnection()) {
            try {
                val all = mutableListOf<DeudaDto>()
                do {
                    val page = SupabaseModule.client.postgrest.rpc("deudas_negocio", buildJsonObject {
                        put("p_negocio", business)
                        put("p_offset", all.size)
                    }).decodeList<DeudaDto>()
                    all.addAll(page)
                } while (page.size == 200)

                require(owner==SyncManager.ownerFor(business)) { "La cuenta cambió" }
                return@withContext db?.atomic {
                    if(db.hasLocalPending(business)) db.getDeudas(business)
                    else all.also { db.saveDeudas(business,it) }
                } ?: all
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (db != null) {
                    return@withContext db.getDeudas(business)
                }
                throw e
            }
        } else if (db != null) {
            return@withContext db.getDeudas(business)
        }

        return@withContext emptyList()
    }
}
