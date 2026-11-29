package com.example.dajho

import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class BusinessScopePublicationTest {
    @After fun clear() { BusinessSession.clear() }

    @Test fun aLateMembershipResponseCannotReplaceTheNewAccountsContext() {
        val first=NegocioUsuarioDto(negocio_id=6,rol="propietario",usuario_id="first")
        val second=NegocioUsuarioDto(negocio_id=6,rol="vendedor",usuario_id="second")
        BusinessSession.restore("first",first)
        BusinessSession.restore("second",second)
        assertNull(BusinessSession.publishMemberships("first",listOf(first),6))
        assertEquals("second",BusinessSession.localUserId)
        assertEquals(listOf(second),BusinessSession.cachedFor("second"))
        assertNull(BusinessSession.cachedFor("first"))
    }

    @Test fun aSavedSelectionCannotSelectABusinessOutsideTheRefreshedMemberships() {
        BusinessSession.restore("owner",NegocioUsuarioDto(negocio_id=6,usuario_id="owner"))
        BusinessSession.selectSucursal(132,"Matriz")
        val next=NegocioUsuarioDto(negocio_id=7,usuario_id="owner")
        assertNotNull(BusinessSession.publishMemberships("owner",listOf(next),999))
        assertEquals(7L,BusinessSession.selectedId)
        assertNull(BusinessSession.activeSucursalId)
    }

    @Test fun aRejectedAuthorizationCannotReturnThroughMemoryOrOfflinePublication() {
        val own=NegocioUsuarioDto(negocio_id=6,usuario_id="owner")
        BusinessSession.restore("owner",own)
        assertTrue(BusinessSession.rejectMembershipAuthorization("owner",403))
        assertEquals("owner",BusinessSession.localUserId)
        assertEquals(emptyList<NegocioUsuarioDto>(),BusinessSession.cachedFor("owner"))
        assertNull(BusinessSession.publishMemberships("owner",listOf(own),6))
        assertNotNull(BusinessSession.publishMemberships("owner",listOf(own),6,confirmedRemote=true))
        assertEquals(listOf(own),BusinessSession.cachedFor("owner"))
    }

    @Test fun anOldAccountsRejectionCannotInvalidateTheNewAccountsMemberships() {
        val own=NegocioUsuarioDto(negocio_id=6,usuario_id="owner")
        val other=own.copy(usuario_id="other")
        BusinessSession.restore("owner",own)
        BusinessSession.restore("other",other)
        assertFalse(BusinessSession.rejectMembershipAuthorization("owner",401))
        assertEquals(listOf(other),BusinessSession.cachedFor("other"))
    }

    @Test fun aTransportFailureDoesNotRevokeOfflineMemberships() {
        val own=NegocioUsuarioDto(negocio_id=6,usuario_id="owner")
        BusinessSession.restore("owner",own)
        assertFalse(BusinessSession.rejectMembershipAuthorization("owner",503))
        assertEquals(listOf(own),BusinessSession.cachedFor("owner"))
    }

    @Test fun scopeVersionRejectsAccountAndBusinessRoundTripsButNotAnUnchangedRefresh() {
        val own=NegocioUsuarioDto(negocio_id=6,usuario_id="owner")
        BusinessSession.restore("owner",own)
        val initial=BusinessSession.scopeVersion
        assertNotNull(BusinessSession.publishMemberships("owner",listOf(own),6,confirmedRemote=true,expectedVersion=initial))
        assertEquals(initial,BusinessSession.scopeVersion)
        BusinessSession.select(7)
        BusinessSession.select(6)
        assertTrue(BusinessSession.scopeVersion>initial)
        assertNull(BusinessSession.publishMemberships("owner",listOf(own),6,confirmedRemote=true,expectedVersion=initial))
        val beforeAccountChange=BusinessSession.scopeVersion
        BusinessSession.restore("other",own.copy(usuario_id="other"))
        BusinessSession.restore("owner",own)
        assertTrue(BusinessSession.scopeVersion>beforeAccountChange)
        assertNull(BusinessSession.publishMemberships("owner",listOf(own),6,confirmedRemote=true,expectedVersion=beforeAccountChange))
    }

    @Test fun publishingForeignMembershipsFailsWithoutChangingTheExistingCache() {
        val own=NegocioUsuarioDto(negocio_id=6,usuario_id="owner")
        BusinessSession.restore("owner",own)
        assertTrue(runCatching {
            BusinessSession.publishMemberships("owner",listOf(own.copy(usuario_id="other")),6)
        }.isFailure)
        assertEquals(listOf(own),BusinessSession.cachedFor("owner"))
    }
}
