package com.example.dajho

import android.app.Application
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class MembershipSnapshotStorageTest {
    @Test fun persistenceUsesThePublishedSelectionEvenAfterAnotherAccountBecomesActive() {
        val context=RuntimeEnvironment.getApplication()
        val name="s.db"
        val db=DajhoDatabase.forTesting(context,name)
        try {
            val own=NegocioUsuarioDto(negocio_id=6,usuario_id="owner")
            val other=NegocioUsuarioDto(negocio_id=9,usuario_id="other")
            BusinessSession.restore("owner",own)
            val publication=requireNotNull(BusinessSession.publishMemberships("owner",listOf(own),6,confirmedRemote=true))
            BusinessSession.restore("other",other)
            publication.save(db)
            assertEquals(6L,db.getSessionSelectedNegocioId("owner"))
            assertEquals(listOf(own),db.getSessionMemberships("owner"))
            assertNull(db.getSessionMemberships("other"))
            assertEquals(9L,BusinessSession.selectedId)
        } finally {
            db.close();context.deleteDatabase(name);BusinessSession.clear()
        }
    }

    @Test fun rejectingAuthorizationRetainsTheHistoricalSqliteSessionWithoutAuthorizingFromIt() {
        val context=RuntimeEnvironment.getApplication()
        val name="m.db"
        val db=DajhoDatabase.forTesting(context,name)
        try {
            val own=NegocioUsuarioDto(negocio_id=6,usuario_id="owner")
            BusinessSession.restore("owner",own)
            requireNotNull(BusinessSession.publishMemberships("owner",listOf(own),6,confirmedRemote=true)).save(db)
            assertTrue(BusinessSession.rejectMembershipAuthorization("owner",401))
            assertEquals(listOf(own),db.getSessionMemberships("owner"))
            assertNull(BusinessSession.publishMemberships("owner",requireNotNull(db.getSessionMemberships("owner")),6))
            assertEquals("owner",BusinessSession.localUserId)
            assertEquals(emptyList<NegocioUsuarioDto>(),BusinessSession.cachedFor("owner"))
        } finally {
            db.close();context.deleteDatabase(name);BusinessSession.clear()
        }
    }
}
