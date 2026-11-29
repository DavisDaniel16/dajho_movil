package com.example.dajho

import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SaleReceiptExportTest {
    private fun receipt(count: Int = 1) = ReceiptImageGenerator.ReceiptData(
        "NEGOCIO SOLO PRUEBA", "Sucursal prueba", "LOCAL-test-export", "27 nov. 2026",
        "Cliente de prueba", null,
        (1..count).map { ItemCarritoDto(VarianteDto(id=it.toLong(), precio_venta=10.0,
            producto=ProductoSimpleDto(nombre="Zapato de prueba $it"), talla="38", color="Negro"), 2) },
        count * 20.0 - 2.0, "efectivo", count * 20.0, 2.0, discount=2.0
    )

    @Test fun postSaleSheetKeepsReceiptAfterActivityRecreation() {
        ActivityScenario.launch(RestorationHostActivity::class.java).use { scenario ->
            scenario.onActivity { host -> VentaExitosaBottomSheet.create(receipt()).showNow(host.supportFragmentManager, "receipt") }
            scenario.recreate()
            scenario.onActivity { host ->
                val sheet = host.supportFragmentManager.findFragmentByTag("receipt")!!
                assertEquals("$18.00", sheet.requireView().findViewById<TextView>(R.id.tvSaleTotal).text.toString())
                assertTrue(sheet.requireView().findViewById<TextView>(R.id.tvSaleReference).text.contains("LOCAL-test-export"))
                assertNotNull(sheet.requireView().findViewById<android.view.View>(R.id.btnSharePdf))
            }
        }
    }

    @Test fun pngAndMultipagePdfAreReadableThroughFileProvider() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val data = receipt(80)
        val png = ReceiptImageGenerator.generatePngUri(context, data)
        assertEquals("content", png.scheme)
        context.contentResolver.openInputStream(png).use { stream ->
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeStream(stream, null, options)
            assertEquals(720, options.outWidth)
            assertTrue(options.outHeight in 100..5300)
        }
        val pdf = ReceiptImageGenerator.generatePdfUri(context, data)
        context.contentResolver.openFileDescriptor(pdf, "r")!!.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                assertTrue("El PDF no debe truncar ventas extensas", renderer.pageCount > 1)
            }
        }
        assertTrue(ReceiptImageGenerator.text(data).contains("Zapato de prueba 80"))
        assertTrue(ReceiptImageGenerator.text(data).contains("Descuento: $2.00"))
    }
}
