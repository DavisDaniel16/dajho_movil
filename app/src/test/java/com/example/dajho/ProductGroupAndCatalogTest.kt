package com.example.dajho

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductGroupAndCatalogTest {

    @Test
    fun `agrupar por productoId diferencia productos aunque tengan el mismo nombre`() {
        val prod1 = ProductoSimpleDto(id = 101L, nombre = "Camisa Polo", marca = "Polo")
        val prod2 = ProductoSimpleDto(id = 102L, nombre = "Camisa Polo", marca = "Lacoste")

        val var1 = VarianteDto(id = 1L, producto_id = 101L, producto = prod1, talla = "M", color = "Rojo", precio_venta = 25.0, stock_actual = 5)
        val var2 = VarianteDto(id = 2L, producto_id = 101L, producto = prod1, talla = "L", color = "Rojo", precio_venta = 25.0, stock_actual = 3)
        val var3 = VarianteDto(id = 3L, producto_id = 102L, producto = prod2, talla = "M", color = "Azul", precio_venta = 35.0, stock_actual = 10)

        val grupos = ProductoGrupoItem.agrupar(listOf(var1, var2, var3))

        assertEquals(2, grupos.size)
        val grupo1 = grupos.find { it.productoId == 101L }!!
        val grupo2 = grupos.find { it.productoId == 102L }!!

        assertEquals("Polo", grupo1.marca)
        assertEquals(8, grupo1.totalStock)
        assertEquals(2, grupo1.variantesCount)

        assertEquals("Lacoste", grupo2.marca)
        assertEquals(10, grupo2.totalStock)
        assertEquals(1, grupo2.variantesCount)
    }

    @Test
    fun `calculo de rango de precios muestra valor unico o rango`() {
        val prod = ProductoSimpleDto(id = 201L, nombre = "Jeans Slim")
        val var1 = VarianteDto(id = 1L, producto_id = 201L, producto = prod, talla = "30", color = "Azul", precio_venta = 30.0, stock_actual = 4)
        val var2 = VarianteDto(id = 2L, producto_id = 201L, producto = prod, talla = "32", color = "Negro", precio_venta = 40.0, stock_actual = 2)

        val grupoRango = ProductoGrupoItem.agrupar(listOf(var1, var2)).first()
        assertEquals("$30.00 - $40.00", grupoRango.precioDisplay)

        val varUniforme = var2.copy(precio_venta = 30.0)
        val grupoUniforme = ProductoGrupoItem.agrupar(listOf(var1, varUniforme)).first()
        assertEquals("$30.00", grupoUniforme.precioDisplay)
    }

    @Test
    fun `clasificacion de estado de stock en grupos`() {
        val prod = ProductoSimpleDto(id = 301L, nombre = "Zapatos Cuero")
        val varAgotada1 = VarianteDto(id = 1L, producto_id = 301L, producto = prod, talla = "40", color = "Café", stock_actual = 0, stock_minimo = 2)
        val varAgotada2 = VarianteDto(id = 2L, producto_id = 301L, producto = prod, talla = "41", color = "Café", stock_actual = 0, stock_minimo = 2)

        val grupoAgotado = ProductoGrupoItem.agrupar(listOf(varAgotada1, varAgotada2)).first()
        assertEquals(RetailStockStatus.OUT, grupoAgotado.stockStatus)

        val varBajoStock = varAgotada1.copy(stock_actual = 1)
        val grupoBajo = ProductoGrupoItem.agrupar(listOf(varBajoStock, varAgotada2)).first()
        assertEquals(RetailStockStatus.LOW, grupoBajo.stockStatus)

        val varSuficiente1 = varAgotada1.copy(stock_actual = 10)
        val varSuficiente2 = varAgotada2.copy(stock_actual = 8)
        val grupoOk = ProductoGrupoItem.agrupar(listOf(varSuficiente1, varSuficiente2)).first()
        assertEquals(RetailStockStatus.AVAILABLE, grupoOk.stockStatus)
    }

    @Test
    fun `clasificacion de stock minimo Levis 501 stock 1 minimo 5 da stock bajo`() {
        val prod = ProductoSimpleDto(id = 302L, nombre = "Levi's 501", marca = "Levi's")
        val varLevis = VarianteDto(
            id = 99L,
            producto_id = 302L,
            producto = prod,
            talla = "XS",
            color = "Azul",
            precio_venta = 45.0,
            stock_actual = 1,
            stock_minimo = 5
        )

        val status1 = RetailStockStatusRules.classify(1, 5)
        assertEquals(RetailStockStatus.LOW, status1)

        val grupoLevis = ProductoGrupoItem.agrupar(listOf(varLevis)).first()
        assertEquals(RetailStockStatus.LOW, grupoLevis.stockStatus)

        val statusIgual = RetailStockStatusRules.classify(5, 5)
        assertEquals(RetailStockStatus.LOW, statusIgual)

        val statusSuficiente = RetailStockStatusRules.classify(6, 5)
        assertEquals(RetailStockStatus.AVAILABLE, statusSuficiente)

        val statusAgotado = RetailStockStatusRules.classify(0, 5)
        assertEquals(RetailStockStatus.OUT, statusAgotado)
    }

    @Test
    fun `conteo correcto de tallas y colores distintos`() {
        val prod = ProductoSimpleDto(id = 501L, nombre = "Polera Algodón")
        val v1 = VarianteDto(id = 1L, producto_id = 501L, producto = prod, talla = "S", color = "Blanco")
        val v2 = VarianteDto(id = 2L, producto_id = 501L, producto = prod, talla = "M", color = "Blanco")
        val v3 = VarianteDto(id = 3L, producto_id = 501L, producto = prod, talla = "L", color = null)

        val grupo = ProductoGrupoItem.agrupar(listOf(v1, v2, v3)).first()

        assertEquals(3, grupo.tallasCount)
        assertEquals(setOf("S", "M", "L"), grupo.tallas.toSet())
        assertEquals(1, grupo.coloresCount)
        assertEquals(listOf("Blanco"), grupo.colores)
    }

    @Test
    fun `formato de catalogo para WhatsApp no expone costos ni precios minimos`() {
        val prod = ProductoSimpleDto(id = 401L, nombre = "Blusa Seda", marca = "Zara")
        val var1 = VarianteDto(
            id = 1L,
            producto_id = 401L,
            producto = prod,
            talla = "S",
            color = "Rosado",
            precio_costo = 12.0,
            precio_venta = 28.0,
            precio_minimo = 20.0,
            stock_actual = 5
        )

        val compartido = ClothingFootwearHelper.formatearCatalogoPrenda("Blusa Seda", "Zara", listOf(var1))

        assertTrue(compartido.contains("Blusa Seda"))
        assertTrue(compartido.contains("Zara"))
        assertTrue(compartido.contains("$28.00"))
        assertFalse(compartido.contains("12.00"))
        assertFalse(compartido.contains("20.00"))
        assertFalse(compartido.contains("costo", ignoreCase = true))
        assertFalse(compartido.contains("minimo", ignoreCase = true))
    }

    @Test
    fun `generacion de matriz de variantes produce SKUs unicos por combinacion`() {
        val variantes = ClothingFootwearHelper.generarMatrizVariantes(
            nombreProducto = "Vestido Fiesta",
            tallas = listOf("S", "M"),
            colores = listOf("Rojo", "Negro"),
            precioCosto = 15.0,
            precioVenta = 35.0,
            stockInicial = 3
        )

        assertEquals(4, variantes.size)
        val skus = variantes.map { it.sku }.distinct()
        assertEquals(4, skus.size)
        assertTrue(variantes.all { it.precioCosto == "15.0" && it.precioVenta == "35.0" && it.stock == "3" })
    }

    @Test
    fun `validacion de nombre rechaza simbolos puros y simbolos con numeros pero acepta marcas legitimas`() {
        assertTrue(ProductValidator.validateNombre("---") is ProductValidator.ValidationResult.Error)
        assertTrue(ProductValidator.validateNombre("***") is ProductValidator.ValidationResult.Error)
        assertTrue(ProductValidator.validateNombre("___") is ProductValidator.ValidationResult.Error)
        assertTrue(ProductValidator.validateNombre("---123---") is ProductValidator.ValidationResult.Error)
        assertTrue(ProductValidator.validateNombre("@@@A##$$$") is ProductValidator.ValidationResult.Error)

        assertTrue(ProductValidator.validateNombre("Pantalón Jean") is ProductValidator.ValidationResult.Success)
        assertTrue(ProductValidator.validateNombre("Nike Air Max 90") is ProductValidator.ValidationResult.Success)
        assertTrue(ProductValidator.validateNombre("Jean 501") is ProductValidator.ValidationResult.Success)
        assertTrue(ProductValidator.validateNombre("Algodón 100%") is ProductValidator.ValidationResult.Success)
        assertTrue(ProductValidator.validateNombre("Levi's 501") is ProductValidator.ValidationResult.Success)
        assertTrue(ProductValidator.validateNombre("H&M Blazer") is ProductValidator.ValidationResult.Success)
    }

    @Test
    fun `tallas por defecto excluyen Sin talla para nuevos productos y filtran Unica en calzado`() {
        val ropaDefaults = SizeCatalogRepository.DEFAULT_ROPA
        assertTrue(ropaDefaults.contains("XS"))
        assertTrue(ropaDefaults.contains("Única"))
        assertFalse(ropaDefaults.contains("Sin talla"))

        val calzadoDefaults = SizeCatalogRepository.DEFAULT_CALZADO
        assertEquals(ClothingFootwearHelper.TALLAS_CALZADO, calzadoDefaults)
        assertTrue(calzadoDefaults.contains("34"))
        assertTrue(calzadoDefaults.contains("44"))
        assertTrue(calzadoDefaults.contains("45"))
        assertFalse(calzadoDefaults.contains("Única"))
        assertFalse(calzadoDefaults.contains("Sin talla"))
    }
}
