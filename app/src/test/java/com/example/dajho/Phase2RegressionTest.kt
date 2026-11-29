package com.example.dajho

import org.junit.Assert.*
import org.junit.Test

class Phase2RegressionTest {

    @Test
    fun testTallaNormalizationDeduplication() {
        val raw1 = "UNICA"
        val raw2 = "Única"
        val raw3 = "ÚNICA"
        val raw4 = "  unica  "

        val norm1 = ClothingFootwearHelper.normalizeTalla(raw1)
        val norm2 = ClothingFootwearHelper.normalizeTalla(raw2)
        val norm3 = ClothingFootwearHelper.normalizeTalla(raw3)
        val norm4 = ClothingFootwearHelper.normalizeTalla(raw4)

        assertEquals("Única", norm1)
        assertEquals("Única", norm2)
        assertEquals("Única", norm3)
        assertEquals("Única", norm4)

        val set = setOf(norm1, norm2, norm3, norm4)
        assertEquals(1, set.size)
    }

    @Test
    fun testFormalFootwearClassification() {
        // Categories that must be recognized as footwear
        val footwearCategories = listOf(
            "Botas", "Sandalias", "Mocasines", "Zapatos de Hombre",
            "Tacones Elegantes", "Pantuflas", "Calzado Deportivo", "Crocs / Chancletas"
        )

        footwearCategories.forEach { cat ->
            assertTrue(
                "Expected '$cat' to be classified as footwear",
                ClothingFootwearHelper.isFootwear(cat, "Producto $cat")
            )
            assertFalse(
                "Expected '$cat' NOT to be classified as apparel",
                ClothingFootwearHelper.isApparel(cat, "Producto $cat")
            )
        }

        // Apparel categories
        val apparelCategories = listOf(
            "Camisetas", "Jeans", "Chaquetas", "Vestidos", "Blusas", "Ropa Formal"
        )

        apparelCategories.forEach { cat ->
            assertFalse(
                "Expected '$cat' NOT to be classified as footwear",
                ClothingFootwearHelper.isFootwear(cat, "Producto $cat")
            )
            assertTrue(
                "Expected '$cat' to be classified as apparel",
                ClothingFootwearHelper.isApparel(cat, "Producto $cat")
            )
        }
    }

    @Test
    fun testFootwearClassificationByNumericVariantTallas() {
        val customCategoryName = "Accesorios y Varios"

        val varianteCalzado = listOf(
            VarianteDto(id = 1L, sku = "SHO-01", talla = "38", color = "Negro")
        )

        val varianteRopa = listOf(
            VarianteDto(id = 2L, sku = "APP-01", talla = "M", color = "Azul")
        )

        assertTrue(
            "Expected product with numeric shoe size (38) to be classified as footwear",
            ClothingFootwearHelper.isFootwear(customCategoryName, "Producto X", varianteCalzado)
        )

        assertFalse(
            "Expected product with apparel size (M) in generic category NOT to be classified as footwear",
            ClothingFootwearHelper.isFootwear(customCategoryName, "Producto Y", varianteRopa)
        )
    }

    @Test
    fun testSyncQueuePolicyLocalSizePreferenceDetection() {
        val payloadSizeConfig = "{\"p_negocio\": 10, \"p_modulo\": \"configuracion_tallas\"}"
        val itemSizeConfig = PendingSyncItem(
            id = 1L,
            ownerId = "owner-1",
            negocioId = 10L,
            tipo = "guardar_catalogo",
            payloadJson = payloadSizeConfig,
            requestId = "req-1"
        )

        val payloadSale = "{\"p_negocio\": 10, \"p_uuid_dispositivo\": \"req-2\", \"p_items\": []}"
        val itemSale = PendingSyncItem(
            id = 2L,
            ownerId = "owner-1",
            negocioId = 10L,
            tipo = "registrar_venta",
            payloadJson = payloadSale,
            requestId = "req-2"
        )

        assertTrue(SyncQueuePolicy.isLocalSizePreference(itemSizeConfig))
        assertFalse(SyncQueuePolicy.isLocalSizePreference(itemSale))
    }

    @Test
    fun testIndependentSalesNotBlockedByBlockedConfig() {
        val itemBlockedConfig = PendingSyncItem(
            id = 1L,
            ownerId = "owner-1",
            negocioId = 10L,
            tipo = "guardar_catalogo",
            payloadJson = "{\"p_negocio\": 10, \"p_modulo\": \"configuracion_tallas\"}",
            requestId = "req-1",
            status = "requiere_revision"
        )

        val itemSale = PendingSyncItem(
            id = 2L,
            ownerId = "owner-1",
            negocioId = 10L,
            tipo = "registrar_venta",
            payloadJson = "{\"p_negocio\": 10, \"p_uuid_dispositivo\": \"req-2\", \"p_items\": [{\"variante_id\": 99}]}",
            requestId = "req-2",
            status = "pendiente"
        )

        val items = listOf(itemBlockedConfig, itemSale)
        val nextItem = SyncQueuePolicy.next(items, "owner-1", 10L, System.currentTimeMillis())

        assertNotNull(nextItem)
        assertEquals(2L, nextItem!!.id)
        assertEquals("registrar_venta", nextItem.tipo)
    }
}
