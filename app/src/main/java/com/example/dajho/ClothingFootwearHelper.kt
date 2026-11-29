package com.example.dajho

/**
 * Utilidad especializada para la gestión ágil y accesible de prendas de vestir y calzado.
 * Permite generar matrices rápidas de variantes por Talla y Color, así como sugerencias de SKU.
 */
object ClothingFootwearHelper {

    // Presets de tallas estándar para ropa (Única única etiqueta normalizada)
    val TALLAS_ROPA = listOf("XS", "S", "M", "L", "XL", "XXL", "3XL", "4XL", "Única", "Sin talla")

    // Presets de tallas numéricas para calzado (34 a 45) - Sin Única ni Sin talla
    val TALLAS_CALZADO = (34..45).map { it.toString() }

    // Sin colores predefinidos obligatorios por regla de negocio
    val COLORES_POPULARES = emptyList<String>()

    /**
     * Clasifica formalmente si un producto/categoría pertenece a Calzado.
     * Evalúa el nombre de categoría, nombre del producto y valores numéricos de talla.
     */
    fun isFootwear(
        categoriaNombre: String?,
        productoNombre: String?,
        variantes: List<VarianteDto> = emptyList()
    ): Boolean {
        val cat = categoriaNombre?.trim()?.lowercase().orEmpty()
        val prod = productoNombre?.trim()?.lowercase().orEmpty()

        val footwearKeywords = listOf(
            "calzado", "zapato", "bota", "sandalia", "mocas", "tac", "zapatilla",
            "pantufla", "tenis", "chancleta", "crocs", "footwear", "shoe", "boot",
            "sandal", "cleat", "alpargata", "zueco"
        )

        if (footwearKeywords.any { cat.contains(it) || prod.contains(it) }) {
            return true
        }

        // Si alguna variante tiene talla numérica en rango de calzado (15.0 a 50.0)
        return variantes.any { v ->
            val t = v.talla.orEmpty().trim().replace(',', '.')
            val num = t.toDoubleOrNull()
            num != null && num in 15.0..50.0
        }
    }

    /**
     * Clasifica si un producto/categoría pertenece a Ropa/Prendas de vestir.
     */
    fun isApparel(
        categoriaNombre: String?,
        productoNombre: String?,
        variantes: List<VarianteDto> = emptyList()
    ): Boolean {
        return !isFootwear(categoriaNombre, productoNombre, variantes)
    }

    /**
     * Normaliza nombres de tallas para evitar duplicados como "ÚNICA" y "Única".
     */
    fun normalizeTalla(talla: String): String {
        val trimmed = talla.trim()
        if (trimmed.equals("ÚNICA", ignoreCase = true) || trimmed.equals("UNICA", ignoreCase = true)) {
            return "Única"
        }
        if (trimmed.equals("SIN TALLA", ignoreCase = true)) {
            return "Sin talla"
        }
        return trimmed
    }

    /**
     * Normaliza nombres de color respetando combinaciones con barra o guión.
     */
    fun normalizeColor(color: String): String {
        return color.trim().replace(Regex("\\s+"), " ")
    }

    /**
     * Genera automáticamente una matriz de variantes combinando tallas y colores seleccionados.
     */
    fun generarMatrizVariantes(
        nombreProducto: String,
        tallas: List<String>,
        colores: List<String>,
        precioCosto: Double,
        precioVenta: Double,
        stockInicial: Int = 1
    ): List<VarianteInputDto> {
        val listaResultante = mutableListOf<VarianteInputDto>()
        val baseNombre = nombreProducto.trim().take(4).uppercase().ifEmpty { "ITEM" }

        val listaTallas = tallas.map { normalizeTalla(it) }.distinct().ifEmpty { listOf("") }
        val listaColores = colores.map { normalizeColor(it) }.distinct().ifEmpty { listOf("") }

        for (talla in listaTallas) {
            for (color in listaColores) {
                val skuGenerado = SkuGenerator.generate(baseNombre, talla, color)
                listaResultante.add(
                    VarianteInputDto(
                        sku = skuGenerado,
                        talla = talla.trim(),
                        color = color.trim(),
                        precioCosto = if (precioCosto > 0) precioCosto.toString() else "",
                        precioVenta = if (precioVenta > 0) precioVenta.toString() else "",
                        stock = stockInicial.toString()
                    )
                )
            }
        }
        return listaResultante
    }

    /**
     * Formatea un resumen accesible del stock por talla y color para compartir por WhatsApp u otros medios.
     */
    fun formatearCatalogoPrenda(
        nombreProducto: String,
        marca: String?,
        variantes: List<VarianteDto>
    ): String {
        val sb = StringBuilder()
        sb.append("*").append(nombreProducto).append("*\n")
        if (!marca.isNullOrBlank()) {
            sb.append("Marca: ").append(marca).append("\n")
        }

        sb.append("\nTallas y Colores disponibles:\n")
        val disponibles = variantes.filter { (it.stock_actual ?: 0) > 0 }
        if (disponibles.isEmpty()) {
            sb.append("Agotado por el momento.\n")
        } else {
            val agrupadosPorTalla = disponibles.groupBy { normalizeTalla(it.talla ?: "Única") }
            for ((talla, items) in agrupadosPorTalla) {
                val detalleColores = items.joinToString(", ") { v ->
                    val col = v.color.orEmpty().ifBlank { "Estándar" }
                    "$col ($${Money.decimal(v.precio_venta ?: 0.0)})"
                }
                sb.append("• Talla ").append(talla).append(": ").append(detalleColores).append("\n")
            }
        }
        sb.append("\n¡Consúltanos o reserva la tuya!")
        return sb.toString()
    }
}
