package com.example.dajho

import kotlinx.serialization.Serializable
import java.math.BigDecimal

@Serializable
data class InventoryImportRow(val nombre:String,val sku:String,val marca:String,val costo:String,val precio:String,val minimo:String,val stock:Int,val stock_minimo:Int)

object InventoryCsv {
    const val HEADER="nombre,sku,marca,costo,precio,minimo,stock,stock_minimo"
    fun parse(source:String,existing:Set<String>):List<InventoryImportRow> {
        require(source.length<=200000) {"El archivo supera el tamaño permitido"}
        val rows=split(source.removePrefix("\uFEFF"))
        require(rows.firstOrNull()?.map {it.trim().lowercase()}==HEADER.split(',')) {"Encabezado esperado: $HEADER"}
        require(rows.size in 2..101) {"Importa entre 1 y 100 productos por archivo"}
        val seen=existing.map {it.lowercase()}.toMutableSet()
        return rows.drop(1).mapIndexed {index,values ->
            val line=index+2
            require(values.size==8) {"Fila $line: se esperan 8 columnas"}
            val v=values.map {it.trim()}
            require(v[0].length in 1..100 && v[1].length in 1..60 && v[2].length<=100) {"Fila $line: nombre, SKU o marca inválidos"}
            require(seen.add(v[1].lowercase())) {"Fila $line: SKU repetido o existente (${v[1]})"}
            val cost=runCatching {Money.amount(v[3])}.getOrElse {error("Fila $line: costo inválido")}
            val price=runCatching {Money.amount(v[4])}.getOrElse {error("Fila $line: precio inválido")}
            val minimum=runCatching {Money.amount(v[5])}.getOrElse {error("Fila $line: mínimo inválido")}
            val stock=v[6].toIntOrNull();val stockMin=v[7].toIntOrNull()
            require(cost>BigDecimal.ZERO && price>=minimum && minimum>=cost && stock!=null && stock in 0..1000000 && stockMin!=null && stockMin in 0..1000000) {"Fila $line: revisa precios y existencias"}
            InventoryImportRow(v[0],v[1],v[2],cost.toPlainString(),price.toPlainString(),minimum.toPlainString(),stock,stockMin)
        }
    }
    private fun split(source:String):List<List<String>> {
        val rows=mutableListOf<List<String>>();val row=mutableListOf<String>();val cell=StringBuilder();var quoted=false;var closed=false;var index=0
        fun nextCell() {row.add(cell.toString());cell.setLength(0);closed=false}
        fun nextRow() {nextCell();if(row.any {it.isNotBlank()}) rows.add(row.toList());row.clear()}
        while(index<source.length) {
            val char=source[index]
            if(quoted) {
                if(char=='"') {if(index+1<source.length && source[index+1]=='"') {cell.append('"');index++} else {quoted=false;closed=true}}
                else cell.append(char)
            } else when(char) {
                '"' -> {require(cell.isEmpty() && !closed) {"Comillas CSV inválidas"};quoted=true}
                ',' ->nextCell()
                '\n' ->nextRow()
                '\r' -> {nextRow();if(index+1<source.length && source[index+1]=='\n') index++}
                else -> {require(!closed || char.isWhitespace()) {"Texto después de una comilla CSV"};if(!closed) cell.append(char)}
            }
            index++
        }
        require(!quoted) {"Hay comillas CSV sin cerrar"}
        if(cell.isNotEmpty() || row.isNotEmpty()) nextRow()
        return rows
    }
}
