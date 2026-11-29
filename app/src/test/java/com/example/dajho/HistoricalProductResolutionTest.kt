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
class HistoricalProductResolutionTest {
    private val owner = "historical-owner"
    private val business = 6L
    private val payload = """{"p_negocio":6,"p_producto":78,"p_nombre":" Hola ","p_marca":"","p_categoria":null,"p_temporada":null}"""
    private fun item() = PendingSyncItem(id=5, negocioId=business, tipo="editar_producto",
        payloadJson=payload, requestId="historical-request", createdAt=1000, ownerId=owner,
        status="requiere_revision", attempts=2, lastError="Respuesta inválida")
    private fun member() = buildJsonObject {
        put("usuario_id",owner); put("negocio_id",business); put("rol","propietario"); put("activo",true)
    }
    private fun product(name:String="Hola") = buildJsonObject {
        put("id",78); put("negocio_id",business); put("nombre",name)
        put("marca",JsonNull); put("categoria_id",JsonNull); put("temporada_id",JsonNull)
    }
    private fun inspect(row:PendingSyncItem=item(), remote:JsonObject=product(), member:JsonObject=member(),
                        pending:List<PendingSyncItem> = listOf(row), effects:String?=null) =
        HistoricalProductResolution.assess(row,owner,business,member,remote,pending,effects,2000)

    @Test fun matchingNormalizedStateAllowsExplicitResolutionButDoesNotClaimExecution() {
        val review=inspect()
        assertTrue(review.canResolve)
        assertTrue(review.differences.isEmpty())
        assertTrue(review.explanation.contains("no demuestra"))
    }

    @Test fun divergentRemoteFieldsBlockResolutionWithoutRetrying() {
        val review=inspect(remote=product("Modificado después"))
        assertFalse(review.canResolve)
        assertTrue(review.differences.contains("nombre"))
        assertEquals("requiere_revision",review.item.status)
    }

    @Test fun missingAndForeignMembershipsCannotResolveAnOperation() {
        val wrong=JsonObject(member()+("usuario_id" to JsonPrimitive("other")))
        assertFalse(inspect(member=wrong).canResolve)
        assertFalse(inspect(member=JsonObject(member()+("rol" to JsonPrimitive("vendedor")))).canResolve)
        assertFalse(inspect(member=JsonObject(member()+("activo" to JsonPrimitive(false)))).canResolve)
    }

    @Test fun productFromAnotherBusinessCannotSatisfyTheRequest() {
        assertFalse(inspect(remote=JsonObject(product()+("negocio_id" to JsonPrimitive(7)))).canResolve)
    }

    @Test fun unknownOrRealLocalEffectsCannotBeSilentlyDiscarded() {
        assertFalse(inspect(effects="""{"summary":{"ventas":45}}""").canResolve)
        assertFalse(inspect(effects="broken").canResolve)
        assertTrue(inspect(effects="""{"no_local_effects":true}""").canResolve)
    }

    @Test fun dependentProductChangeBlocksResolutionButAnIndependentProductDoesNot() {
        val first=item()
        val dependent=first.copy(id=6,requestId="next",payloadJson=payload.replace("Hola","Otro"))
        assertFalse(inspect(pending=listOf(first,dependent)).canResolve)
        val independent=dependent.copy(payloadJson=payload.replace("78","79"))
        assertTrue(inspect(pending=listOf(first,independent)).canResolve)
    }

    @Test fun malformedParametersCannotBecomeASatisfiedNullState() {
        assertFalse(inspect(row=item().copy(payloadJson=payload.replace("null","\"incorrecto\""))).canResolve)
    }

    @Test fun resolvingPreservesTheOriginalRowAndAnAccountScopedAuditRecord() {
        val context=RuntimeEnvironment.getApplication()
        val name="historical-${UUID.randomUUID()}.db"
        val db=DajhoDatabase.forTesting(context,name)
        try {
            val id=db.insertOwnedPending(business,"editar_producto",payload,"historical-request",owner)
            val row=db.readPending().single()
            db.markSyncFailure(row,"Respuesta inválida",true)
            val original=db.readPending().single()
            val review=inspect(row=original)
            HistoricalProductResolution.persist(db,review,owner,business)
            val resolved=db.readPending().single()
            assertEquals(id,resolved.id)
            assertEquals("resuelta_estado_satisfecho",resolved.status)
            assertEquals(payload,resolved.payloadJson)
            assertNotNull(db.retailCache(owner,business,"product_resolution:$id"))
            assertNull(db.retailCache("other",business,"product_resolution:$id"))
            assertNull(db.retailCache(owner,7,"product_resolution:$id"))
        } finally { db.close(); context.deleteDatabase(name) }
    }

    @Test fun changingTheQueueAfterInspectionRejectsAStaleResolution() {
        val context=RuntimeEnvironment.getApplication()
        val name="historical-stale-${UUID.randomUUID()}.db"
        val db=DajhoDatabase.forTesting(context,name)
        try {
            db.insertOwnedPending(business,"editar_producto",payload,"historical-request",owner)
            db.markSyncFailure(db.readPending().single(),"Respuesta inválida",true)
            val review=inspect(row=db.readPending().single())
            db.retryPending(review.item.id,owner,business)
            assertTrue(runCatching { HistoricalProductResolution.persist(db,review,owner,business) }.isFailure)
            assertNull(db.retailCache(owner,business,"product_resolution:${review.item.id}"))
        } finally { db.close(); context.deleteDatabase(name) }
    }
}
