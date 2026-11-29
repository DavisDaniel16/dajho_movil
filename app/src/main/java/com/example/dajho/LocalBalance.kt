package com.example.dajho

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*
import java.math.BigDecimal
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId

@Serializable
internal data class BalanceSnapshot(
    val base: BalanceNegocioDto,
    val confirmedRequests: Set<String> = emptySet()
)

@Serializable
private data class RetainedBalanceOperation(
    val id: Long, val request: String, val type: String, val payload: String, val createdAt: Long
) {
    fun pending(owner: String, business: Long) = PendingSyncItem(
        id, business, type, payload, request, createdAt, owner, status="sincronizada"
    )
}

private const val BALANCE_RETAINED = "balance_acknowledged_v1"

/** Keep effects acknowledged after the last server snapshot until a fresh snapshot replaces them. */
internal fun DajhoDatabase.retainSyncedBalanceOperation(item: PendingSyncItem) {
    val owner = item.ownerId ?: return
    if (!LocalBalance.isMonetary(item)) return
    val rows = retainedBalanceOperations(owner, item.negocioId).filterNot { it.requestId == item.requestId } + item
    saveRetailCache(owner, item.negocioId, BALANCE_RETAINED, ScreenArgs.json.encodeToString(rows.map {
        RetainedBalanceOperation(it.id, it.requestId, it.tipo, it.payloadJson, it.createdAt)
    }))
}

internal fun DajhoDatabase.retainedBalanceOperations(owner: String, business: Long): List<PendingSyncItem> =
    retailCache(owner, business, BALANCE_RETAINED)?.let {
        ScreenArgs.json.decodeFromString<List<RetainedBalanceOperation>>(it).map { row -> row.pending(owner, business) }
    }.orEmpty()

internal fun DajhoDatabase.clearRetainedBalanceOperations(owner: String, business: Long) {
    writableDatabase.delete("retail_cache", "owner_id=? AND negocio_id=? AND kind=?", arrayOf(owner, business.toString(), BALANCE_RETAINED))
}

internal object LocalBalance {
    fun isMonetary(item: PendingSyncItem): Boolean = item.tipo in setOf(
        "registrar_venta", "registrar_venta_libre", "gasto", "registrar_gasto_comercio",
        "abonar_cliente", "abonar_proveedor", "abono"
    ) || (item.tipo == "operacion_idempotente" && runCatching {
        ScreenArgs.json.parseToJsonElement(item.payloadJson).jsonObject["p_tipo"]?.jsonPrimitive?.content in setOf("gasto", "abono")
    }.getOrDefault(false))

    fun compose(snapshot: BalanceSnapshot, pending: List<PendingSyncItem>, retained: List<PendingSyncItem>, business: Long, owner: String): BalanceNegocioDto {
        val local = (pending + retained).filter {
            it.negocioId == business && it.ownerId == owner && it.requestId !in snapshot.confirmedRequests && isMonetary(it)
        }.distinctBy { it.requestId }.flatMap(::movements)
        val rows = (snapshot.base.movimientos + local).sortedByDescending { it.fecha }
        fun total(kind: String) = rows.filter { it.tipo == kind }.fold(BigDecimal.ZERO) { sum, row -> sum + Money.decimal(row.monto) }.toDouble()
        return BalanceNegocioDto(total("ingreso"), total("egreso"), rows)
    }

    private fun movements(item: PendingSyncItem): List<MovimientoDto> = runCatching {
        val payload = ScreenArgs.json.parseToJsonElement(item.payloadJson).jsonObject
        fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.contentOrNull
        fun JsonObject.number(key: String) = this[key]?.jsonPrimitive?.longOrNull
        fun amount(data: JsonObject, key: String) = Money.amount(data.text(key) ?: "0").also { require(it.signum() > 0) }.toDouble()
        val fallbackDate = Instant.ofEpochMilli(item.createdAt).atZone(ZoneId.of("America/Guayaquil")).toLocalDate().toString()
        val state = when(item.status) {
            "requiere_revision" -> "en revisión"
            "sincronizada" -> "confirmada, pendiente de actualizar"
            else -> "pendiente de confirmar"
        }
        val reference = item.requestId.take(8)
        fun row(title: String, kind: String, value: Double, date: String, method: String?, client: Long? = null, supplier: Long? = null) =
            MovimientoDto(titulo="$title · $state ($reference)", tipo=kind, monto=value, fecha=date, metodo=method,
                usuario_id=item.ownerId, cliente_id=client, proveedor_id=supplier)
        when (item.tipo) {
            "registrar_venta", "registrar_venta_libre" -> {
                val date = payload.text("p_fecha_dispositivo")?.let {
                    OffsetDateTime.parse(it).atZoneSameInstant(ZoneId.of("America/Guayaquil")).toLocalDate().toString()
                } ?: fallbackDate
                payload.getValue("p_pagos").jsonArray.mapNotNull { payment ->
                    val data = payment.jsonObject
                    val method = data.text("metodo")
                    if (method == "fiado") null else row("Venta local", "ingreso", amount(data, "monto"), date, method, payload.number("p_cliente"))
                }
            }
            "abonar_cliente" -> listOf(row("Abono de cliente", "ingreso", amount(payload, "p_monto"), fallbackDate, payload.text("p_metodo"), payload.number("p_cliente")))
            "abonar_proveedor" -> listOf(row("Abono a proveedor", "egreso", amount(payload, "p_monto"), payload.text("p_fecha") ?: fallbackDate, payload.text("p_metodo")))
            else -> {
                val data = payload["p_datos"]?.jsonObject ?: payload
                val type = if (item.tipo == "operacion_idempotente") payload.text("p_tipo") else item.tipo
                if (type == "registrar_gasto_comercio" && data["pagado"]?.jsonPrimitive?.booleanOrNull == false) emptyList()
                else listOf(row(if (type == "abono") "Abono de cliente" else data.text("categoria") ?: "Gasto local",
                    if (type == "abono") "ingreso" else "egreso", amount(data, "monto"), data.text("fecha") ?: fallbackDate,
                    data.text("metodo"), supplier=data.number("proveedor_id")))
            }
        }
    }.getOrElse { emptyList() }
}
