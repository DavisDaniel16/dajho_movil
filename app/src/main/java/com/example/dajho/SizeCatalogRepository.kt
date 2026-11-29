package com.example.dajho

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import java.util.UUID

@Serializable
data class TallaConfigItem(
    val id: String = UUID.randomUUID().toString(),
    val negocio_id: Long,
    val tipo: String, // "ropa" or "calzado"
    val nombre: String,
    val activo: Boolean = true,
    val orden: Int = 0
)

object SizeCatalogRepository {

    val DEFAULT_ROPA = listOf("XS", "S", "M", "L", "XL", "XXL", "Única")
    val DEFAULT_CALZADO = (34..45).map { it.toString() }

    private val standardApparelOrder = mapOf(
        "XS" to 1, "S" to 2, "M" to 3, "L" to 4, "XL" to 5,
        "XXL" to 6, "2XL" to 6, "3XL" to 7, "4XL" to 8, "5XL" to 9,
        "ÚNICA" to 100, "UNICA" to 100, "SIN TALLA" to 101
    )

    val sizeComparator = Comparator<TallaConfigItem> { t1, t2 ->
        val n1 = ClothingFootwearHelper.normalizeTalla(t1.nombre)
        val n2 = ClothingFootwearHelper.normalizeTalla(t2.nombre)

        val num1 = n1.replace(',', '.').toDoubleOrNull()
        val num2 = n2.replace(',', '.').toDoubleOrNull()

        if (num1 != null && num2 != null) {
            num1.compareTo(num2)
        } else {
            val ord1 = standardApparelOrder[n1.uppercase()] ?: 50
            val ord2 = standardApparelOrder[n2.uppercase()] ?: 50
            if (ord1 != ord2) {
                ord1.compareTo(ord2)
            } else {
                n1.compareTo(n2, ignoreCase = true)
            }
        }
    }

    fun getActiveSizes(context: Context, negocioId: Long, isCalzado: Boolean): List<String> {
        val tipoFiltro = if (isCalzado) "calzado" else "ropa"
        val all = loadSizes(context, negocioId)
        val activeItems = all.filter { it.tipo.equals(tipoFiltro, ignoreCase = true) && it.activo }
        return activeItems.sortedWith(sizeComparator)
            .map { ClothingFootwearHelper.normalizeTalla(it.nombre) }
            .distinct()
    }

    fun loadSizes(context: Context, negocioId: Long): List<TallaConfigItem> {
        val db = DajhoDatabase.getInstance(context)
        val cachedJson = db.getGestionItems(negocioId, "configuracion_tallas")
        var list: List<TallaConfigItem> = if (cachedJson != null) {
            try {
                val array = ScreenArgs.json.parseToJsonElement(cachedJson).jsonArray
                array.map { ScreenArgs.json.decodeFromJsonElement(TallaConfigItem.serializer(), it) }
            } catch (_: Exception) {
                buildDefaultSizes(negocioId)
            }
        } else {
            buildDefaultSizes(negocioId)
        }

        // Discover custom sizes present in local catalog variants for this negocio
        val catalogJson = db.getGestionItems(negocioId, "catalogo")
        if (catalogJson != null) {
            runCatching {
                val element = ScreenArgs.json.parseToJsonElement(catalogJson)
                val variants = if (element is JsonArray) {
                    element.mapNotNull { runCatching { ScreenArgs.json.decodeFromJsonElement(VarianteDto.serializer(), it) }.getOrNull() }
                } else emptyList()

                val existingNames = list.map { ClothingFootwearHelper.normalizeTalla(it.nombre).lowercase() }.toSet()
                val extraItems = mutableListOf<TallaConfigItem>()

                variants.forEach { v ->
                    val rawTalla = v.talla.orEmpty().trim()
                    if (rawTalla.isNotBlank()) {
                        val norm = ClothingFootwearHelper.normalizeTalla(rawTalla)
                        if (norm.lowercase() !in existingNames && extraItems.none { it.nombre.equals(norm, ignoreCase = true) }) {
                            val isNum = norm.replace(',', '.').toDoubleOrNull() != null
                            val tipo = if (isNum) "calzado" else "ropa"
                            extraItems.add(TallaConfigItem(negocio_id = negocioId, tipo = tipo, nombre = norm, activo = true, orden = 999))
                        }
                    }
                }
                if (extraItems.isNotEmpty()) {
                    list = list + extraItems
                }
            }
        }

        // Deduplicate by normalized (tipo + nombre)
        val deduped = mutableListOf<TallaConfigItem>()
        list.forEach { item ->
            val norm = ClothingFootwearHelper.normalizeTalla(item.nombre)
            val normalizedItem = item.copy(nombre = norm)
            val idx = deduped.indexOfFirst { it.tipo.lowercase() == normalizedItem.tipo.lowercase() && it.nombre.equals(norm, ignoreCase = true) }
            if (idx < 0) {
                deduped.add(normalizedItem)
            } else {
                if (normalizedItem.activo && !deduped[idx].activo) {
                    deduped[idx] = deduped[idx].copy(activo = true)
                }
            }
        }

        if (cachedJson == null) {
            db.saveGestionItems(negocioId, "configuracion_tallas", ScreenArgs.json.encodeToString(deduped))
        }

        return deduped
    }

    fun saveSizes(context: Context, negocioId: Long, items: List<TallaConfigItem>, ownerId: String) {
        require(BusinessSession.localUserId == ownerId) {"La cuenta cambió; vuelve a abrir la configuración"}
        require(BusinessSession.cachedFor(ownerId)?.any {it.negocio_id == negocioId && it.rol == "propietario"} == true) {"Solo el propietario puede configurar tallas"}
        require(items.all {it.negocio_id == negocioId && it.tipo in setOf("ropa", "calzado") && it.nombre.isNotBlank()}) {"Revisa el negocio y el tipo de las tallas"}
        val db = DajhoDatabase.getInstance(context)
        val jsonStr = ScreenArgs.json.encodeToString(items)
        db.saveGestionItems(negocioId, "configuracion_tallas", jsonStr)
    }

    fun addSize(context: Context, negocioId: Long, tipo: String, nombreInput: String, ownerId: String): Boolean {
        val norm = ClothingFootwearHelper.normalizeTalla(nombreInput)
        val valRes = ProductValidator.validateTalla(norm)
        if (valRes is ProductValidator.ValidationResult.Error) return false

        val current = loadSizes(context, negocioId).toMutableList()
        val tipoNorm = tipo.lowercase()

        if (current.any { it.tipo.lowercase() == tipoNorm && it.nombre.equals(norm, ignoreCase = true) }) {
            val index = current.indexOfFirst { it.tipo.lowercase() == tipoNorm && it.nombre.equals(norm, ignoreCase = true) }
            if (index >= 0) {
                current[index] = current[index].copy(activo = true)
            }
        } else {
            current.add(
                TallaConfigItem(
                    negocio_id = negocioId,
                    tipo = tipoNorm,
                    nombre = norm,
                    activo = true,
                    orden = current.size + 1
                )
            )
        }

        saveSizes(context, negocioId, current, ownerId)
        return true
    }

    fun toggleSizeActive(context: Context, negocioId: Long, itemId: String, active: Boolean, ownerId: String) {
        val current = loadSizes(context, negocioId).toMutableList()
        val index = current.indexOfFirst { it.id == itemId }
        if (index >= 0) {
            current[index] = current[index].copy(activo = active)
            saveSizes(context, negocioId, current, ownerId)
        }
    }

    fun setAllActive(context: Context, negocioId: Long, tipo: String, active: Boolean, ownerId: String) {
        val current = loadSizes(context, negocioId).toMutableList()
        val tipoNorm = tipo.lowercase()
        val updated = current.map { item ->
            if (item.tipo.lowercase() == tipoNorm) {
                item.copy(activo = active)
            } else {
                item
            }
        }
        saveSizes(context, negocioId, updated, ownerId)
    }

    private fun buildDefaultSizes(negocioId: Long): List<TallaConfigItem> {
        val list = mutableListOf<TallaConfigItem>()
        var order = 1
        DEFAULT_ROPA.forEach {
            list.add(TallaConfigItem(negocio_id = negocioId, tipo = "ropa", nombre = ClothingFootwearHelper.normalizeTalla(it), activo = true, orden = order++))
        }
        DEFAULT_CALZADO.forEach {
            list.add(TallaConfigItem(negocio_id = negocioId, tipo = "calzado", nombre = ClothingFootwearHelper.normalizeTalla(it), activo = true, orden = order++))
        }
        return list
    }
}
