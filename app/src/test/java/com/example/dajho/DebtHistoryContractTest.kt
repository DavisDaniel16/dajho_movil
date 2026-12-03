package com.example.dajho

import android.app.Application
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class DebtHistoryContractTest {
    @Test fun historyReadUsesBusinessPredicateAndExplicitCompositeRelationships()=runBlocking {
        val client=createSupabaseClient("https://test.example","test-key") {
            install(Postgrest)
            httpEngine=MockEngine {request ->
                assertEquals(HttpMethod.Get,request.method)
                assertEquals("/rest/v1/fiado",request.url.encodedPath)
                assertEquals("eq.6",request.url.parameters["negocio_id"])
                assertFalse(request.url.parameters.contains("estado"))
                assertTrue(request.url.parameters["select"]!!.contains("!fiado_cliente_id_negocio_id_fkey"))
                assertTrue(request.url.parameters["select"]!!.contains("!fiado_venta_id_negocio_id_fkey"))
                respond("[{\"id\":9,\"cliente_id\":5,\"saldo\":0,\"estado\":\"pagado\",\"cliente\":{\"id\":5,\"nombre\":\"Cliente\"}}]",HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
            }
        }
        try {
            val rows=DebtHistoryRepository.fetch(client,6)
            assertEquals("pagado",rows.single().estado)
            assertEquals("Cliente",rows.single().cliente!!.nombre)
        } finally {client.close()}
    }
    @Test fun historyFetchReadsEveryPage()=runBlocking {
        var calls=0
        val client=createSupabaseClient("https://test.example","test-key") {
            install(Postgrest)
            httpEngine=MockEngine {request ->
                val offset=calls*200
                assertEquals(offset.toString(),request.url.parameters["offset"])
                assertEquals("200",request.url.parameters["limit"])
                calls++
                val ids=if(offset==0) 1..200 else 201..201
                respond(ids.joinToString(prefix="[",postfix="]") {"""{"id":$it,"saldo":0,"estado":"pagado"}"""},
                    HttpStatusCode.OK,headersOf(HttpHeaders.ContentType,"application/json"))
            }
        }
        try {
            assertEquals(201,DebtHistoryRepository.fetch(client,6).size)
            assertEquals(2,calls)
        } finally {client.close()}
    }
    @Test fun sqliteHistoryIsScopedAndRetainsLocallyAffectedRows() {
        val context=org.robolectric.RuntimeEnvironment.getApplication()
        val db=DajhoDatabase.forTesting(context,"history-"+java.util.UUID.randomUUID()+".db")
        try {
            val local=DeudaDto(id=-1,cliente_id=5,saldo=12.0,estado="pendiente")
            db.saveDeudas("owner-a",6,listOf(local))
            db.saveRetailCache("owner-a",6,"receivables_history_v1",
                """[{"id":3,"saldo":0,"estado":"pagado"}]""")
            assertTrue(DebtHistoryRepository.completeCache(db,"owner-a",6))
            assertFalse(DebtHistoryRepository.completeCache(db,"owner-b",6))
            assertFalse(DebtHistoryRepository.completeCache(db,"owner-a",7))
            assertEquals(setOf(-1L,3L),DebtHistoryRepository.cached(db,"owner-a",6).map {it.id}.toSet())
            assertEquals(listOf(local),DebtHistoryRepository.cached(db,"owner-b",6))
            assertTrue(DebtHistoryRepository.cached(db,"owner-a",7).isEmpty())
            // A later pending-only refresh must not erase the separately cached paid history.
            db.saveDeudas("owner-a",6,emptyList())
            assertEquals(3L,DebtHistoryRepository.cached(db,"owner-a",6).single().id)
        } finally {db.close()}
    }
    @Test fun mergingHistoricalRowsNeverOverwritesOfflineBalances() {
        val pending=DeudaDto(id=-1,cliente_id=5,saldo=20.0,estado="pendiente")
        val local=DeudaDto(id=2,cliente_id=5,saldo=8.0,estado="abierto")
        val stale=local.copy(saldo=0.0,estado="pagado")
        val paid=DeudaDto(id=3,cliente_id=5,saldo=0.0,estado="pagado")
        assertEquals(listOf(pending,local,paid),DebtHistoryRepository.merge(listOf(pending,local),listOf(stale,paid)))
    }
}
