package com.example.dajho

/**
 * Utilidad especializada para la gestión ágil y accesible de prendas de vestir y calzado.
 * Permite generar matrices rápidas de variantes por Talla y Color, así como sugerencias de SKU.
 */
object ClothingFootwearHelper {

    // Presets de tallas estándar para ropa
    val TALLAS_ROPA = listOf("XS", "S", "M", "L", "XL", "XXL", "ÚNICA")

    // Presets de tallas numéricas para calzado (34 a 44)
    val TALLAS_CALZADO = (34..44).map { it.toString() }

    // Colores más comunes en tienda de ropa y calzado
    val COLORES_POPULARES = listOf(
        "Negro", "Blanco", "Azul", "Rojo", "Gris",
        "Beige", "Café", "Verde", "Rosado", "Amarillo", "Azul Marino"
    )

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

        val listaTallas = tallas.ifEmpty { listOf("") }
        val listaColores = colores.ifEmpty { listOf("") }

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
            val agrupadosPorTalla = disponibles.groupBy { it.talla ?: "Única" }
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
