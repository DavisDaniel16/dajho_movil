package com.example.dajho

import java.util.Locale

data class ProductoGrupoItem(
    val productoId: Long,
    val nombre: String,
    val marca: String?,
    val categoriaNombre: String?,
    val temporadaNombre: String?,
    val fotoUrl: String?,
    val descripcion: String?,
    val variantes: List<VarianteDto>
) {
    val totalStock: Int
        get() = variantes.sumOf { it.stock_actual ?: 0 }

    val tallas: List<String>
        get() = variantes.mapNotNull { it.talla?.takeIf { t -> t.isNotBlank() } }.distinct()

    val colores: List<String>
        get() = variantes.mapNotNull { it.color?.takeIf { c -> c.isNotBlank() } }.distinct()

    val tallasCount: Int
        get() = tallas.size

    val coloresCount: Int
        get() = colores.size

    val variantesCount: Int
        get() = variantes.size

    val precioMinimoVenta: Double
        get() = variantes.mapNotNull { it.precio_venta }.minOrNull() ?: 0.0

    val precioMaximoVenta: Double
        get() = variantes.mapNotNull { it.precio_venta }.maxOrNull() ?: 0.0

    val precioDisplay: String
        get() {
            val min = precioMinimoVenta
            val max = precioMaximoVenta
            return if (min == max || max <= 0.0) {
                "$${String.format(Locale.US, "%.2f", min)}"
            } else {
                "$${String.format(Locale.US, "%.2f", min)} - $${String.format(Locale.US, "%.2f", max)}"
            }
        }

    val stockStatus: RetailStockStatus
        get() {
            val total = totalStock
            if (total <= 0) return RetailStockStatus.OUT

            val hasLowVariant = variantes.any { v ->
                val s = v.stock_actual ?: 0
                val m = v.stock_minimo ?: 0
                s > 0 && m > 0 && s <= m
            }
            if (hasLowVariant) return RetailStockStatus.LOW

            val totalMin = variantes.sumOf { it.stock_minimo ?: 0 }
            if (totalMin > 0 && total <= totalMin) return RetailStockStatus.LOW

            return RetailStockStatus.AVAILABLE
        }

    companion object {
        fun agrupar(variantes: List<VarianteDto>): List<ProductoGrupoItem> {
            val grupos = variantes.groupBy { it.producto_id ?: it.producto?.id ?: -1L }
            return grupos.mapNotNull { (prodId, vars) ->
                if (vars.isEmpty()) return@mapNotNull null
                val primerProd = vars.first().producto
                val nombre = primerProd?.nombre ?: "Producto $prodId"
                val marca = primerProd?.marca
                val foto = primerProd?.imagenes?.firstOrNull()
                val desc = primerProd?.descripcion

                ProductoGrupoItem(
                    productoId = prodId,
                    nombre = nombre,
                    marca = marca,
                    categoriaNombre = null,
                    temporadaNombre = null,
                    fotoUrl = foto,
                    descripcion = desc,
                    variantes = vars
                )
            }
        }
    }
}
