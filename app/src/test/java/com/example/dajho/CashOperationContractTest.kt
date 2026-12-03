package com.example.dajho
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class CashOperationContractTest {
    @Test fun tenIsValidAndUsesDeployedParameterNames() {
        assertEquals(buildJsonObject {put("p_negocio",6);put("p_monto_inicial",Money.json(Money.amount("10")))},
            CashOperationContract.parameters(6,false,"10"))
    }
    @Test fun invalidAmountsNeverReachTheRequest() {
        listOf("","-1","NaN","Infinity","1.001").forEach {assertTrue(runCatching {CashOperationContract.parameters(6,false,it)}.isFailure)}
    }
    @Test fun deployedScalarResponsesAreValidated() {
        assertEquals("42",CashOperationContract.response(false,"42"))
        assertEquals("-2.50",CashOperationContract.response(true,"-2.50"))
        listOf("","null","{}","[]").forEach {assertTrue(runCatching {CashOperationContract.response(false,it)}.isFailure)}
    }
    @Test fun preexistingCashPreventsMutation()=runBlocking {
        var called=false
        val result=runCatching {CashOperationContract.execute(6,false,"10",
            {JsonArray(listOf(buildJsonObject {put("id",42);put("estado","abierta")}))},
            {called=true;"43"})}
        assertFalse(called)
        assertEquals(CashFailure.ALREADY_OPEN,(result.exceptionOrNull() as CashOperationException).failure)
    }
    @Test fun successfulOpeningUsesScalarWithoutInventingObjectDto()=runBlocking {
        var body:JsonObject?=null
        assertEquals("43",CashOperationContract.execute(6,false,"10",{JsonArray(emptyList())},{body=it;"43"}))
        assertEquals("10.00",body!!.getValue("p_monto_inicial").jsonPrimitive.content)
    }
    @Test fun malformedPreflightNeverSendsAMutation()=runBlocking {
        var called=false
        for(raw in listOf("""[{"id":42,"estado":null}]""","""[{"id":42,"estado":"desconocido"}]""","[{}]")) {
            assertTrue(runCatching {CashOperationContract.execute(6,false,"10",
                {ScreenArgs.json.parseToJsonElement(raw).jsonArray},{called=true;"43"})}.isFailure)
        }
        assertFalse(called)
    }
    @Test fun authorizationIsPreservedAsSpecificCause()=runBlocking {
        val failure=IllegalAccessException("test")
        val caught=runCatching {CashOperationContract.execute(6,false,"10",{throw failure},{"43"})}.exceptionOrNull()
        assertSame(failure,caught)
    }
}
