package com.example.dajho

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.*

internal enum class CashFailure { INVALID_AMOUNT, ALREADY_OPEN, NOT_OPEN, PENDING, UNCONFIRMED }
internal class CashOperationException(val failure:CashFailure,cause:Throwable?=null):Exception(null,cause) {
    val displayMessage:String get()=when(failure) {
        CashFailure.INVALID_AMOUNT -> "Escribe un importe válido, mayor o igual a cero y con máximo dos decimales."
        CashFailure.ALREADY_OPEN -> "Ya existe una caja abierta en este negocio. Actualiza Caja para revisarla; no se abrió otra."
        CashFailure.NOT_OPEN -> "No hay una caja abierta para cerrar. Actualiza Caja."
        CashFailure.PENDING -> "Hay movimientos locales de caja pendientes. Sincronízalos o revísalos antes de abrir o cerrar."
        CashFailure.UNCONFIRMED -> "La respuesta de caja no permite confirmar el resultado. Actualiza Caja antes de volver a intentarlo."
    }
}

/** Contracts inspected in the deployed backend: abrir returns bigint; cerrar returns numeric. */
internal object CashOperationContract {
    fun parameters(business:Long,close:Boolean,text:String):JsonObject {
        require(business>0)
        val amount=try {Money.amount(text).also {require(it.signum()>=0)}} catch(e:IllegalArgumentException) {
            throw CashOperationException(CashFailure.INVALID_AMOUNT,e)
        }
        return buildJsonObject {put("p_negocio",business);put(if(close) "p_monto_declarado" else "p_monto_inicial",Money.json(amount))}
    }
    fun response(close:Boolean,raw:String):String {
        try {
            val value=ScreenArgs.json.parseToJsonElement(raw) as? JsonPrimitive ?: throw SerializationException("scalar required")
            if(value.isString || value==JsonNull) throw SerializationException("numeric required")
            if(close) return Money.amount(value.content).toPlainString()
            return (value.longOrNull?.takeIf {it>0} ?: throw SerializationException("positive id required")).toString()
        } catch(e:Exception) {
            e.rethrowCancellation()
            throw CashOperationException(CashFailure.UNCONFIRMED,e)
        }
    }
    fun validateRows(rows:JsonArray):JsonArray {
        if(rows.any {row ->
            val obj=row as? JsonObject
            obj==null || (obj["id"] as? JsonPrimitive)?.longOrNull?.let {it>0}!=true ||
                (obj["estado"] as? JsonPrimitive)?.contentOrNull !in setOf("abierta","cerrada")
        }) throw CashOperationException(CashFailure.UNCONFIRMED)
        return rows
    }
    suspend fun execute(business:Long,close:Boolean,text:String,read:suspend ()->JsonArray,send:suspend (JsonObject)->String):String {
        val params=parameters(business,close,text)
        val rows=validateRows(read())
        val open=rows.any { row -> row.jsonObject.getValue("estado").jsonPrimitive.content=="abierta" }
        if(!close && open) throw CashOperationException(CashFailure.ALREADY_OPEN)
        if(close && !open) throw CashOperationException(CashFailure.NOT_OPEN)
        return response(close,send(params))
    }
}
