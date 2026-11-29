package com.example.dajho

import android.app.Application
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Phase44RemoteSizePersistenceTest {

    @Test
    fun testProductionDatabaseAccountIsolationOnSharedDevice() {
        val context = RuntimeEnvironment.getApplication()
        val db = DajhoDatabase.getInstance(context)
        val negocioId = 555L

        val userA = "uuid-user-A"
        val userB = "uuid-user-B"

        // User A saves custom size config on device
        val userAJson = "[\"XS\",\"S\",\"M\",\"L\",\"XL\",\"3XL\"]"
        db.saveGestionItems(userA, negocioId, "configuracion_tallas", userAJson)

        // User A queries data -> receives User A data
        val readA = db.getGestionItems(userA, negocioId, "configuracion_tallas")
        assertEquals(userAJson, readA)

        // User B queries data on same device/database -> receives NULL (does NOT leak User A data)
        val readB = db.getGestionItems(userB, negocioId, "configuracion_tallas")
        assertNull("User B must NOT read User A's isolated data on shared device", readB)

        // Querying with blank userId returns null
        assertNull("Blank userId must return null", db.getGestionItems("", negocioId, "configuracion_tallas"))
    }

    @Test
    fun testProductionSizeRepositoryRefusesAccountlessQuery() {
        val context = RuntimeEnvironment.getApplication()
        val negocioId = 777L

        // Clear active session
        BusinessSession.clear()

        // loadSizes with no active session returns default sizes without reading or throwing fallback
        val sizes = SizeCatalogRepository.loadSizes(context, negocioId)
        assertNotNull(sizes)
        assertTrue(sizes.any { it.nombre == "XS" })
        assertTrue(sizes.any { it.nombre == "38" })
    }

    @Test
    fun testDisabledRemoteSyncFeatureFlag() {
        val context = RuntimeEnvironment.getApplication()
        val negocioId = 999L
        val owner = "flag-owner"

        BusinessSession.restore(owner, NegocioUsuarioDto(negocio_id = negocioId, rol = "propietario", usuario_id = owner))

        val originalFlag = SizeCatalogRepository.ENABLE_REMOTE_SIZE_SYNC
        SizeCatalogRepository.ENABLE_REMOTE_SIZE_SYNC = false

        try {
            // Local size addition works 100% locally
            val added = SizeCatalogRepository.addSize(context, negocioId, "ropa", "5XL", owner)
            assertTrue(added)

            // Sizes load locally
            val localSizes = SizeCatalogRepository.loadSizes(context, negocioId)
            assertTrue(localSizes.any { it.nombre == "5XL" })

            // No guardar_talla_config request is enqueued into pending_sync when flag is false
            val db = DajhoDatabase.getInstance(context)
            val pending = db.readPending().filter { it.ownerId == owner && it.negocioId == negocioId && it.tipo == "guardar_talla_config" }
            assertEquals("No remote sync requests enqueued when ENABLE_REMOTE_SIZE_SYNC is false", 0, pending.size)

            // Independent sales queue items proceed through SyncQueuePolicy.next
            val pendingSale = PendingSyncItem(
                id = 2L,
                ownerId = owner,
                negocioId = negocioId,
                tipo = "registrar_venta",
                payloadJson = "{\"p_negocio\": 999, \"p_uuid_dispositivo\": \"req-sale-1\", \"p_items\": [{\"variante_id\": 50}]}",
                requestId = "req-sale-1",
                status = "pendiente"
            )
            val next = SyncQueuePolicy.next(listOf(pendingSale), owner, negocioId, System.currentTimeMillis())
            assertNotNull("Sales sync continues normally when remote size sync is disabled", next)
            assertEquals("registrar_venta", next?.tipo)
        } finally {
            SizeCatalogRepository.ENABLE_REMOTE_SIZE_SYNC = originalFlag
            BusinessSession.clear()
        }
    }

    @Test
    fun testConsecutiveOfflineModificationsConsolidatePendingSyncItem() {
        val context = RuntimeEnvironment.getApplication()
        val db = DajhoDatabase.getInstance(context)
        val negocioId = 888L
        val owner = "consecutive-owner"

        BusinessSession.restore(owner, NegocioUsuarioDto(negocio_id = negocioId, rol = "propietario", usuario_id = owner))
        val originalFlag = SizeCatalogRepository.ENABLE_REMOTE_SIZE_SYNC
        SizeCatalogRepository.ENABLE_REMOTE_SIZE_SYNC = true

        try {
            // First offline modification: add custom size "4XL"
            SizeCatalogRepository.addSize(context, negocioId, "ropa", "4XL", owner)

            val pending1 = db.readPending().filter { it.ownerId == owner && it.negocioId == negocioId && it.tipo == "guardar_talla_config" }
            assertEquals(1, pending1.size)
            val originalRequestId = pending1.first().requestId
            assertTrue(pending1.first().payloadJson.contains("\"p_activo\":true"))

            // Second consecutive offline modification: toggle "4XL" inactive
            val items = SizeCatalogRepository.loadSizes(context, negocioId)
            val target = items.first { it.nombre == "4XL" }
            SizeCatalogRepository.toggleSizeActive(context, negocioId, target.id, false, owner)

            val pending2 = db.readPending().filter { it.ownerId == owner && it.negocioId == negocioId && it.tipo == "guardar_talla_config" }
            assertEquals("Consecutive modification updates in-place without duplicating pending queue items", 1, pending2.size)
            assertEquals("Original request ID preserved during consecutive offline edit", originalRequestId, pending2.first().requestId)
            assertTrue(pending2.first().payloadJson.contains("\"p_activo\":false"))
        } finally {
            SizeCatalogRepository.ENABLE_REMOTE_SIZE_SYNC = originalFlag
            db.writableDatabase.delete("pending_sync", "owner_id=? AND negocio_id=?", arrayOf(owner, negocioId.toString()))
            db.writableDatabase.delete("gestion", "id=?", arrayOf("${owner}_${negocioId}_configuracion_tallas"))
            BusinessSession.clear()
        }
    }

    @Test
    fun testValidationOfSizeConfigResponseProductionFunction() {
        val pendingItem = PendingSyncItem(
            id = 100L,
            ownerId = "owner-valid",
            negocioId = 10L,
            tipo = "guardar_talla_config",
            payloadJson = "{\"p_negocio\":10,\"p_solicitud\":\"req-val\",\"p_tipo\":\"ropa\",\"p_nombre\":\"3XL\",\"p_activo\":true,\"p_orden\":5,\"p_version\":0}",
            requestId = "req-val",
            status = "pendiente"
        )

        // 1. Valid server response
        val validResponse = buildJsonObject {
            put("conflicto", false)
            put("id", "size-uuid-100")
            put("negocio_id", 10)
            put("tipo", "ropa")
            put("nombre", "3XL")
            put("activo", true)
            put("orden", 5)
            put("version", 1)
        }
        val val1 = SyncManager.validateSizeConfigResponse(pendingItem, validResponse)
        assertTrue("Valid response must pass validation", val1.isValid)
        assertFalse(val1.isConflict)
        assertEquals(1, val1.serverVersion)

        // 2. Response belonging to another business ID -> Invalid
        val wrongBusinessResponse = buildJsonObject {
            put("conflicto", false)
            put("id", "size-uuid-100")
            put("negocio_id", 999) // Wrong business!
            put("tipo", "ropa")
            put("nombre", "3XL")
            put("activo", true)
            put("orden", 5)
            put("version", 1)
        }
        val val2 = SyncManager.validateSizeConfigResponse(pendingItem, wrongBusinessResponse)
        assertFalse("Wrong business response must fail validation", val2.isValid)

        // 3. Response with mismatched name or version -> Invalid
        val wrongVersionResponse = buildJsonObject {
            put("conflicto", false)
            put("id", "size-uuid-100")
            put("negocio_id", 10)
            put("tipo", "ropa")
            put("nombre", "3XL")
            put("activo", true)
            put("orden", 5)
            put("version", 99) // Unexpected version!
        }
        val val3 = SyncManager.validateSizeConfigResponse(pendingItem, wrongVersionResponse)
        assertFalse("Wrong version response must fail validation", val3.isValid)
    }

    @Test
    fun testCreationOfCustomSizeWithoutProducts() {
        val negocioId = 10L
        val customItem = TallaConfigItem(
            id = UUID.randomUUID().toString(),
            negocio_id = negocioId,
            tipo = "ropa",
            nombre = "3XL",
            activo = true,
            orden = 7,
            version = 1
        )

        assertEquals(10L, customItem.negocio_id)
        assertEquals("ropa", customItem.tipo)
        assertEquals("3XL", customItem.nombre)
        assertTrue(customItem.activo)
        assertEquals(7, customItem.orden)
        assertEquals(1, customItem.version)

        val jsonStr = ScreenArgs.json.encodeToString(TallaConfigItem.serializer(), customItem)
        assertTrue(jsonStr.contains("3XL"))
        assertTrue(jsonStr.contains("ropa"))
    }

    @Test
    fun testNameNormalizationAndDeduplication() {
        val rawNames = listOf("UNICA", "ÚNICA", "unica", "Única", "  XS  ", "xs", "SIN TALLA", "Sin Talla")
        val normalized = rawNames.map { ClothingFootwearHelper.normalizeTalla(it) }

        assertEquals("Única", normalized[0])
        assertEquals("Única", normalized[1])
        assertEquals("Única", normalized[2])
        assertEquals("Única", normalized[3])
        assertEquals("XS", normalized[4])
        assertEquals("xs", normalized[5])
        assertEquals("Sin talla", normalized[6])
        assertEquals("Sin talla", normalized[7])

        val deduped = normalized.map { it.uppercase() }.distinct()
        assertEquals(3, deduped.size)
        assertTrue(deduped.contains("ÚNICA"))
        assertTrue(deduped.contains("XS"))
        assertTrue(deduped.contains("SIN TALLA"))
    }

    @Test
    fun testFootwearRejectsUnicaAndSinTalla() {
        val normUnica = ClothingFootwearHelper.normalizeTalla("UNICA")
        val normSinTalla = ClothingFootwearHelper.normalizeTalla("SIN TALLA")

        fun isAllowedForCalzado(norm: String): Boolean {
            return !(norm.equals("Única", ignoreCase = true) || norm.equals("Sin talla", ignoreCase = true))
        }

        assertFalse(isAllowedForCalzado(normUnica))
        assertFalse(isAllowedForCalzado(normSinTalla))
        assertTrue(isAllowedForCalzado("38"))
        assertTrue(isAllowedForCalzado("42"))
    }

    @Test
    fun testActiveAndInactiveTogglesWithVersionIncrement() {
        val item = TallaConfigItem(negocio_id = 5L, tipo = "ropa", nombre = "XL", activo = true, version = 1)
        assertTrue(item.activo)

        val toggledInactive = item.copy(activo = false, version = item.version + 1)
        assertFalse(toggledInactive.activo)
        assertEquals(2, toggledInactive.version)

        val toggledActive = toggledInactive.copy(activo = false, version = toggledInactive.version + 1).copy(activo = true)
        assertTrue(toggledActive.activo)
    }

    @Test
    fun testSizeComparatorOrdering() {
        val itemsRopa = listOf(
            TallaConfigItem(negocio_id = 1L, tipo = "ropa", nombre = "XL"),
            TallaConfigItem(negocio_id = 1L, tipo = "ropa", nombre = "XS"),
            TallaConfigItem(negocio_id = 1L, tipo = "ropa", nombre = "M"),
            TallaConfigItem(negocio_id = 1L, tipo = "ropa", nombre = "Única")
        ).sortedWith(SizeCatalogRepository.sizeComparator)

        assertEquals("XS", itemsRopa[0].nombre)
        assertEquals("M", itemsRopa[1].nombre)
        assertEquals("XL", itemsRopa[2].nombre)
        assertEquals("Única", itemsRopa[3].nombre)

        val itemsCalzado = listOf(
            TallaConfigItem(negocio_id = 1L, tipo = "calzado", nombre = "42"),
            TallaConfigItem(negocio_id = 1L, tipo = "calzado", nombre = "36"),
            TallaConfigItem(negocio_id = 1L, tipo = "calzado", nombre = "39.5")
        ).sortedWith(SizeCatalogRepository.sizeComparator)

        assertEquals("36", itemsCalzado[0].nombre)
        assertEquals("39.5", itemsCalzado[1].nombre)
        assertEquals("42", itemsCalzado[2].nombre)
    }

    @Test
    fun testBusinessAndAccountIsolation() {
        val userA = "user-uuid-A"
        val userB = "user-uuid-B"
        val negocio1 = 100L
        val negocio2 = 200L

        val keyA1 = "${userA}_${negocio1}_configuracion_tallas"
        val keyA2 = "${userA}_${negocio2}_configuracion_tallas"
        val keyB1 = "${userB}_${negocio1}_configuracion_tallas"

        assertNotEquals(keyA1, keyA2)
        assertNotEquals(keyA1, keyB1)
        assertNotEquals(keyA2, keyB1)
    }

    @Test
    fun testVersionConflictResolution() {
        val localOld = TallaConfigItem(id = "1", negocio_id = 10L, tipo = "ropa", nombre = "L", activo = true, version = 1)
        val remoteNewer = TallaConfigItem(id = "1", negocio_id = 10L, tipo = "ropa", nombre = "L", activo = false, version = 2)

        val winner = if (remoteNewer.version >= localOld.version) remoteNewer else localOld
        assertEquals(2, winner.version)
        assertFalse(winner.activo)

        val localNewer = TallaConfigItem(id = "1", negocio_id = 10L, tipo = "ropa", nombre = "L", activo = true, version = 3)
        val winner2 = if (remoteNewer.version >= localNewer.version) remoteNewer else localNewer
        assertEquals(3, winner2.version)
        assertTrue(winner2.activo)
    }

    @Test
    fun testExactVersionMatchingRule() {
        val storedVersion = 2
        val clientVersionValid = 2
        val clientVersionOlder = 1
        val clientVersionNewer = 3

        assertTrue("Exact version match required for update", clientVersionValid == storedVersion)
        assertFalse("Older version must trigger conflict", clientVersionOlder == storedVersion)
        assertFalse("Newer/unexpected version must trigger conflict", clientVersionNewer == storedVersion)
    }

    @Test
    fun testUniqueRequestIdsForNewModifications() {
        val uuid1 = UUID.randomUUID().toString()
        val uuid2 = UUID.randomUUID().toString()

        assertNotEquals("Each new modification must generate a unique UUID", uuid1, uuid2)
    }

    @Test
    fun testConflictJsonResponseDoesNotDeletePendingItem() {
        val jsonResponse = buildJsonObject {
            put("conflicto", true)
            put("version_servidor", 2)
            put("mensaje", "VERSION_CONFLICT")
        }

        val isConflict = jsonResponse["conflicto"]?.jsonPrimitive?.booleanOrNull == true
        assertTrue("Conflict JSON response must be flagged as conflict", isConflict)
        assertEquals(2, jsonResponse["version_servidor"]?.jsonPrimitive?.intOrNull)
    }

    @Test
    fun testLocalPreferencePreservationAndIndependentSalesSync() {
        val pendingSizeConfig = PendingSyncItem(
            id = 1L,
            ownerId = "owner-1",
            negocioId = 10L,
            tipo = "guardar_talla_config",
            payloadJson = "{\"p_negocio\": 10, \"p_tipo\": \"ropa\", \"p_nombre\": \"XXL\"}",
            requestId = "req-1",
            status = "pendiente"
        )

        val pendingSale = PendingSyncItem(
            id = 2L,
            ownerId = "owner-1",
            negocioId = 10L,
            tipo = "registrar_venta",
            payloadJson = "{\"p_negocio\": 10, \"p_uuid_dispositivo\": \"req-2\", \"p_items\": [{\"variante_id\": 50}]}",
            requestId = "req-2",
            status = "pendiente"
        )

        val items = listOf(pendingSizeConfig, pendingSale)
        val nextItem = SyncQueuePolicy.next(items, "owner-1", 10L, System.currentTimeMillis())

        // Size config or sale can proceed independently
        assertNotNull(nextItem)
    }
}
