package com.example.dajho

import android.app.Application
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34], application=Application::class)
class SaleReceiptTest {
    private fun receipt() = ReceiptImageGenerator.ReceiptData(
        "Negocio de prueba", "Matriz", "LOCAL-123", "27 nov. 2026",
        "Cliente de prueba", null,
        listOf(ItemCarritoDto(VarianteDto(id=1, precio_venta=10.0,
            producto=ProductoSimpleDto(nombre="Zapato"), talla="38", color="Negro"), 2)),
        18.0, "efectivo: $18.00", 20.0, 2.0
    )

    @Test fun longImageAlwaysRetainsTotalsPaymentsAndLegalFooter() {
        val data = receipt().copy(items = List(100) { receipt().items.single() }, discount = 2.0)
        val lines = ReceiptImageGenerator.imageLines(data)
        assertTrue(lines.size <= 160)
        assertTrue(lines.any { it == "TOTAL: $18.00" })
        assertTrue(lines.any { it.startsWith("Pagos:") })
        assertTrue(lines.any { it == "Descuento: $2.00" })
        assertTrue(lines.contains("No sustituye una factura autorizada"))
        assertTrue(lines.contains("Detalle completo disponible en PDF"))
    }

    @Test fun receiptSurvivesFragmentRecreationFromArguments() {
        val original = VentaExitosaBottomSheet.create(receipt())
        assertNotNull("El comprobante debe persistir en argumentos, no en un campo de instancia", original.arguments)
        val recreated = VentaExitosaBottomSheet()
        recreated.arguments = android.os.Bundle(original.requireArguments())
        assertEquals(original.arguments!!.keySet(), recreated.arguments!!.keySet())
        assertFalse(recreated.requireArguments().isEmpty)
        val restored = ScreenArgs.json.decodeFromString<ReceiptImageGenerator.ReceiptData>(recreated.requireArguments().getString("receipt")!!)
        assertEquals(18.0, restored.total, 0.0)
        assertEquals("Zapato", restored.items.single().variante.producto!!.nombre)
        assertEquals(2, restored.items.single().cantidad)
    }
}
