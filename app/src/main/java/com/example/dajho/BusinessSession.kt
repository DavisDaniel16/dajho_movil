package com.example.dajho

import android.content.Context
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.exceptions.RestException
import kotlinx.coroutines.CancellationException

internal data class MembershipPublication(
    val userId: String,
    val selectedBusinessId: Long?,
    val memberships: List<NegocioUsuarioDto>
) {
    fun save(database: DajhoDatabase) {
        database.saveSession(userId, selectedBusinessId, memberships)
    }
}

/** Resolves active memberships and supports offline caching. */
object BusinessSession {
    @Volatile internal var scopeVersion: Long = 0
        private set
    @Volatile private var authorizationDenied = false
    @Volatile var selectedId: Long? = null
        private set
    var activeSucursalId: Long? = null
        private set
    var activeSucursalNombre: String? = null
        private set
    @Volatile private var ownerId: String? = null
    internal val localUserId: String? get() = ownerId
    @Volatile private var cachedMemberships: List<NegocioUsuarioDto>? = null

    @Synchronized fun select(id: Long) {
        if(selectedId!=id) {scopeVersion++;activeSucursalId=null;activeSucursalNombre=null}
        selectedId = id
    }

    @Synchronized fun selectSucursal(id: Long?, nombre: String?) {
        activeSucursalId = id
        activeSucursalNombre = nombre
    }

    fun branchFor(business:Long):Long?=activeSucursalId.takeIf {selectedId==business}

    @Synchronized fun restore(userId: String, membership: NegocioUsuarioDto) {
        if(ownerId==userId && authorizationDenied) return
        if(ownerId!=userId || selectedId!=membership.negocio_id) {
            scopeVersion++;activeSucursalId=null;activeSucursalNombre=null
        }
        ownerId = userId
        authorizationDenied = false
        cachedMemberships = listOf(membership)
        selectedId = membership.negocio_id
    }

    @Synchronized fun clear() {
        if(ownerId!=null || selectedId!=null) scopeVersion++
        authorizationDenied = false
        selectedId = null
        activeSucursalId=null;activeSucursalNombre=null
        ownerId = null
        cachedMemberships = null
    }

    @Synchronized internal fun cachedFor(userId: String?): List<NegocioUsuarioDto>? =
        cachedMemberships?.takeIf { userId != null && ownerId == userId }

    @Synchronized private fun activateAccount(userId: String) {
        if(ownerId==userId) return
        scopeVersion++
        selectedId=null;activeSucursalId=null;activeSucursalNombre=null
        cachedMemberships=null;authorizationDenied=false;ownerId=userId
    }

    /** Reject a late response and return the exact immutable values to persist under the captured user. */
    @Synchronized internal fun publishMemberships(
        userId: String, rows: List<NegocioUsuarioDto>, preferred: Long?,
        confirmedRemote: Boolean = false, expectedVersion: Long? = null
    ): MembershipPublication? {
        if (ownerId != userId || expectedVersion != null && scopeVersion != expectedVersion) return null
        if(authorizationDenied && !confirmedRemote) return null
        require(rows.all { it.usuario_id == null || it.usuario_id == userId }) { "La membresía pertenece a otra cuenta" }
        val publishedRows=rows.toList()
        cachedMemberships = publishedRows
        if(confirmedRemote) authorizationDenied=false
        val selected = selectedId?.takeIf { id -> publishedRows.any { it.negocio_id == id } }
            ?: preferred?.takeIf { id -> publishedRows.any { it.negocio_id == id } }
            ?: publishedRows.firstOrNull()?.negocio_id
        if (selectedId != selected) { scopeVersion++;activeSucursalId=null;activeSucursalNombre=null }
        selectedId = selected
        return MembershipPublication(userId,selected,publishedRows)
    }

    /** Preserve SQLite history and the SDK session, while preventing rejected grants from authorizing work. */
    @Synchronized internal fun rejectMembershipAuthorization(userId: String, status: Int, expectedVersion: Long? = null): Boolean {
        if(ownerId!=userId || status !in setOf(401,403) || expectedVersion!=null && scopeVersion!=expectedVersion) return false
        authorizationDenied=true
        cachedMemberships=emptyList()
        if(selectedId!=null) scopeVersion++
        selectedId=null;activeSucursalId=null;activeSucursalNombre=null
        return true
    }

    private suspend fun ensureAccount(userId: String, expectedVersion: Long? = null) {
        if (SessionAccess.localUser()?.id != userId || ownerId != userId ||
            expectedVersion != null && scopeVersion != expectedVersion) {
            throw CancellationException("La cuenta o negocio de la consulta cambió")
        }
    }

    suspend fun memberships(context: Context? = null, forceRefresh: Boolean = false): List<NegocioUsuarioDto> {
        val uid = SessionAccess.localUser()?.id
        if (uid == null) {
            clear()
            return emptyList()
        }
        activateAccount(uid)
        if (!forceRefresh && !authorizationDenied) cachedFor(uid)?.let { return it }
        val requestVersion=scopeVersion
        val db = context?.let { DajhoDatabase.getInstance(it) }

        if (context == null || context.hasInternetConnection()) {
            try {
                val result = SupabaseModule.client.from("negocio_usuario").select {
                    filter { eq("usuario_id", uid); eq("activo", true) }
                }.decodeList<NegocioUsuarioDto>().sortedBy { it.negocio_id }

                ensureAccount(uid,requestVersion)
                val publication=publishMemberships(uid,result,db?.getSessionSelectedNegocioId(uid),
                    confirmedRemote=true,expectedVersion=requestVersion)
                    ?: throw CancellationException("La cuenta o negocio de la consulta cambió")
                db?.let(publication::save)
                return publication.memberships
            } catch (e: Exception) {
                e.rethrowCancellation()
                logTechnicalFailure("BusinessSession", "load_memberships", e)
                val rejection=e.causeChain().filterIsInstance<RestException>().firstOrNull {it.statusCode in setOf(401,403)}
                if(rejection!=null) {
                    rejectMembershipAuthorization(uid,rejection.statusCode,requestVersion)
                    throw e
                }
                ensureAccount(uid,requestVersion)
                if(authorizationDenied) throw e
                val local = db?.getSessionMemberships(uid)
                if (!local.isNullOrEmpty()) {
                    if (publishMemberships(uid,local,db.getSessionSelectedNegocioId(uid),expectedVersion=requestVersion)==null) {
                        throw CancellationException("La cuenta de la consulta cambió")
                    }
                    return local
                }
                throw e
            }
        } else if (db != null && !authorizationDenied) {
            val local = db.getSessionMemberships(uid)
            if (!local.isNullOrEmpty()) {
                ensureAccount(uid,requestVersion)
                if (publishMemberships(uid,local,db.getSessionSelectedNegocioId(uid),expectedVersion=requestVersion)==null) {
                    throw CancellationException("La cuenta de la consulta cambió")
                }
                return local
            }
        }

        return emptyList()
    }

    suspend fun current(context: Context? = null, forceRefresh: Boolean = false): NegocioUsuarioDto? {
        val uid = SessionAccess.localUser()?.id ?: run { clear(); return null }
        val rows = memberships(context, forceRefresh)
        val membershipVersion=scopeVersion
        ensureAccount(uid,membershipVersion)
        return synchronized(this) {
            if(ownerId!=uid || scopeVersion!=membershipVersion) throw CancellationException("La cuenta o negocio de la consulta cambió")
            if(authorizationDenied) return@synchronized null
            val membership = rows.firstOrNull { it.negocio_id == selectedId } ?: rows.firstOrNull()
            if(selectedId!=membership?.negocio_id) {scopeVersion++;activeSucursalId=null;activeSucursalNombre=null}
            selectedId = membership?.negocio_id
            membership
        }
    }

    suspend fun requireId(context: Context? = null): Long = current(context)?.negocio_id
        ?: error("No tienes una membresía activa. Contacta al propietario.")
}
