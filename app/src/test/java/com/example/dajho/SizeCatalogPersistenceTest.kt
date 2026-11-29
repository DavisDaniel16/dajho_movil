package com.example.dajho

import android.app.Application
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class SizeCatalogPersistenceTest {
    @Test fun savingSizePreferencesDoesNotQueueAnUnsupportedServerModule() {
        val context=RuntimeEnvironment.getApplication()
        val business=987654321L
        val owner="size-catalog-test"
        val db=DajhoDatabase.getInstance(context)
        BusinessSession.restore(owner,NegocioUsuarioDto(negocio_id=business,rol="propietario",usuario_id=owner))
        try {
            val items=listOf(TallaConfigItem(id="size-38",negocio_id=business,tipo="calzado",nombre="38"))
            val result=runCatching {SizeCatalogRepository.saveSizes(context,business,items,owner)}
            assertTrue(db.readPending().none {it.ownerId==owner && it.negocioId==business})
            assertTrue("Saving local size preferences failed: ${result.exceptionOrNull()}", result.isSuccess)
            assertEquals(items,SizeCatalogRepository.loadSizes(context,business))
        } finally {
            db.writableDatabase.delete("pending_sync","owner_id=? AND negocio_id=?",arrayOf(owner,business.toString()))
            db.writableDatabase.delete("gestion","negocio_id=?",arrayOf(business.toString()))
            BusinessSession.clear()
        }
    }
}
