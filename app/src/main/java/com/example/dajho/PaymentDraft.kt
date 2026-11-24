package com.example.dajho

import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

@Serializable data class PaymentPart(val method:String,val amount:String,val reference:String="",val dueDate:String?=null)

object PaymentDraft {
    val methods=listOf("efectivo","transferencia","qr","fiado")
    fun validate(total:BigDecimal,parts:List<PaymentPart>,client:Long?,today:LocalDate=LocalDate.now(java.time.ZoneId.of("America/Guayaquil"))):JsonArray {
        require(total.signum()>0 && parts.size in 1..8) {"Agrega entre uno y ocho pagos"}
        require(parts.count {it.method=="fiado"}<=1) {"Solo puede haber un saldo a fiado"}
        val amounts=parts.map {part ->
            require(part.method in methods) {"Método de pago inválido"}
            val amount=Money.amount(part.amount);require(amount.signum()>0) {"Cada pago debe ser mayor que cero"}
            if(part.method in setOf("transferencia","qr")) require(part.reference.isNotBlank() && part.reference.length<=120) {"Transferencia y QR requieren referencia (máximo 120 caracteres)"}
            if(part.method=="fiado") {
                require(client!=null && client>0) {"Selecciona un cliente para el fiado"}
                part.dueDate?.let {require(!LocalDate.parse(it).isBefore(today)) {"El vencimiento no puede ser anterior a hoy"}}
            }
            amount
        }
        require(amounts.fold(BigDecimal.ZERO,BigDecimal::add).compareTo(total)==0) {"Los pagos deben sumar exactamente $${total.toPlainString()}"}
        return buildJsonArray {parts.forEachIndexed {index,part -> add(buildJsonObject {
            put("metodo",part.method);put("monto",Money.json(amounts[index]))
            if(part.method in setOf("transferencia","qr")) put("referencia",part.reference.trim())
            if(part.method=="fiado") {put("modalidad",if(part.dueDate==null) "sin_fecha" else "fecha_fija");put("fecha_vencimiento",part.dueDate)}
        })}}
    }
}
