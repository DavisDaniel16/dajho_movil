package com.example.dajho

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.util.zip.ZipFile

@RunWith(AndroidJUnit4::class)
class BusinessReportExportTest {
    @Test fun exportsKeepAmountsAndEscapeNamesAndPaginateAllProducts() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val products = (1L..100L).map {
            ReportProduct(it, "Producto <&> $it", 1, BigDecimal("0.30"), sku = "00001")
        }
        val report = BusinessReport(ventas = BigDecimal("30.00"), costo = BigDecimal("10.00"),
            cantidad = 100, productos = products, variantes = products)
        val doc = BusinessReportDocument("Negocio <&>", "01/11/2026 – 23/11/2026", "Todos",
            ReportSnapshot(report, null, "2026-11-23T12:00:00Z"))
        val excel = ExcelReportExporter.generateBusinessReport(context, doc)
        val pdf = PdfReportExporter.generateBusinessReport(context, doc)
        try {
            ZipFile(excel).use { zip ->
                val xml = zip.getInputStream(zip.getEntry("xl/worksheets/sheet1.xml")).bufferedReader().use { it.readText() }
                assertTrue(xml.contains("Negocio &lt;&amp;&gt;"))
                assertTrue(xml.contains("Producto &lt;&amp;&gt; 100"))
                assertTrue(xml.contains("SKU: 00001"))
                assertTrue(xml.contains("<v>0.3</v>"))
            }
            ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { renderer ->
                    assertTrue("All products must fit across multiple pages", renderer.pageCount > 1)
                }
            }
        } finally {
            excel.delete()
            pdf.delete()
        }
    }
}
