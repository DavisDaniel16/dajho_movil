package com.example.dajho

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import java.util.UUID

@Serializable
data class Shelf(val id: String, val name: String, val variantIds: List<Long>) {
    init {
        UUID.fromString(id)
        require(name.isNotBlank() && name.length <= 60) { "Nombre requerido (máximo 60 caracteres)" }
        require(variantIds.isNotEmpty() && variantIds.all { it > 0 } && variantIds.distinct().size == variantIds.size) {
            "Selecciona variantes válidas sin repetir"
        }
    }
}

/** Local shelf assignments are independent from stock. They never change inventory quantities. */
class ShelfStore(context: Context, business: Long) {
    init { require(business > 0) }
    private val prefs = context.applicationContext.getSharedPreferences("shelves_$business", Context.MODE_PRIVATE)
    fun all(): List<Shelf> = prefs.all.values.mapNotNull { raw ->
        (raw as? String)?.let { runCatching { ScreenArgs.json.decodeFromString<Shelf>(it) }.getOrNull() }
    }.sortedBy { it.name }
    fun save(shelf: Shelf) {
        check(prefs.edit().putString(shelf.id, ScreenArgs.json.encodeToString(shelf)).commit()) { "No se pudo guardar la estantería" }
    }
    fun remove(id: String) {
        check(prefs.edit().remove(id).commit()) { "No se pudo eliminar la estantería" }
    }
}
