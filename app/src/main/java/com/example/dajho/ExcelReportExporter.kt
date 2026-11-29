package com.example.dajho

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ExcelReportExporter {

    fun generateBusinessReport(context: Context, document: BusinessReportDocument): File =
        buildNativeXlsxFile(context, "Reporte_${System.currentTimeMillis()}.xlsx",
            "Reporte de negocio", document.rows())



    internal fun generateSaleDetailXlsx(context: Context, businessName: String, sale: SaleDetail): File {
        val rows=mutableListOf<List<String>>()
        rows.add(listOf("Negocio",businessName))
        rows.add(listOf("Venta",sale.title))
        sale.date?.let { rows.add(listOf("Fecha",saleDate(it))) }
        sale.state?.let { rows.add(listOf("Estado",it)) }
        sale.customer?.let { rows.add(listOf("Cliente",it)) }
        sale.seller?.let { rows.add(listOf("Vendedor",it)) }
        rows.add(emptyList())
        val header=rows.size
        rows.add(listOf("Cantidad","Producto","SKU","Talla","Color","Precio unitario","Subtotal"))
        sale.details.forEach { line ->
            rows.add(listOf(line.cantidad?.toString().orEmpty(),line.variante?.producto?.nombre.orEmpty(),
                line.variante?.sku.orEmpty(),line.variante?.talla.orEmpty(),line.variante?.color.orEmpty(),
                line.precio_unitario?.let { String.format(Locale.US,"%.2f",it) }.orEmpty(),
                line.lineSubtotal()?.let { String.format(Locale.US,"%.2f",it) }.orEmpty()))
        }
        sale.concept?.let { rows.add(listOf("Concepto",it)) }
        rows.add(emptyList())
        (sale.subtotal ?: sale.productSubtotal)?.let { rows.add(listOf("Subtotal",saleMoney(it))) }
        sale.discount?.let { rows.add(listOf("Descuento",saleMoney(it))) }
        rows.add(listOf("TOTAL VENTA",saleMoney(sale.total)))
        sale.payments.forEach { rows.add(listOf("Pago",it.label())) }
        val reference=(sale.id?.toString() ?: sale.title).replace(Regex("[^a-zA-Z0-9_]"),"_")
        return buildNativeXlsxFile(context,"Venta_$reference.xlsx","Detalle de venta",rows,header)
    }

    fun generateSalesReportXlsx(
        context: Context,
        title: String,
        businessName: String,
        fecha: String?,
        detalles: List<DetalleVentaBalanceDto>
    ): File {
        val fileName = "Reporte_${title.replace(Regex("[^a-zA-Z0-9_]"), "_")}.xlsx"
        val rows = mutableListOf<List<String>>()

        rows.add(listOf("Negocio:", businessName))
        rows.add(listOf("Comprobante / Título:", title))
        if (!fecha.isNullOrBlank()) {
            rows.add(listOf("Fecha:", fecha))
        }
        rows.add(emptyList())

        val headerIdx = rows.size
        rows.add(listOf("Cantidad", "Producto", "SKU", "Talla", "Color", "Precio Unitario ($)", "Subtotal ($)"))

        var totalCalculado = 0.0

        if (detalles.isEmpty()) {
            rows.add(listOf("0", "Sin productos registrados", "", "", "", "0.00", "0.00"))
        } else {
            detalles.forEach { item ->
                val prodNombre = item.variante?.producto?.nombre ?: "Producto"
                val cant = item.cantidad ?: 1
                val pu = item.precio_unitario ?: 0.0
                val subtotal = cant * pu
                totalCalculado += subtotal

                val talla = item.variante?.talla.orEmpty()
                val color = item.variante?.color.orEmpty()
                val sku = item.variante?.sku.orEmpty()

                rows.add(listOf(
                    cant.toString(),
                    prodNombre,
                    sku,
                    talla,
                    color,
                    String.format(Locale.US, "%.2f", pu),
                    String.format(Locale.US, "%.2f", subtotal)
                ))
            }
        }

        rows.add(emptyList())
        rows.add(listOf("TOTAL", "", "", "", "", "", String.format(Locale.US, "%.2f", totalCalculado)))

        return buildNativeXlsxFile(context, fileName, "Reporte de Venta", rows, headerIdx)
    }

    fun generateClientHistoryXlsx(
        context: Context,
        clienteNombre: String,
        businessName: String,
        totalComprado: Double,
        saldoPendiente: Double,
        ventas: List<kotlinx.serialization.json.JsonObject>
    ): File {
        val fileName = "Historial_${clienteNombre.replace(Regex("[^a-zA-Z0-9_]"), "_")}.xlsx"
        val rows = mutableListOf<List<String>>()

        rows.add(listOf("Negocio:", businessName))
        rows.add(listOf("Historial de Compras de:", clienteNombre))
        rows.add(listOf("Fecha de exportación:", DajhoDateFormatter.nowFormatted()))
        rows.add(listOf("Total Comprado ($):", String.format(Locale.US, "%.2f", totalComprado)))
        rows.add(listOf("Saldo Pendiente ($):", String.format(Locale.US, "%.2f", saldoPendiente)))
        rows.add(listOf("Compras registradas:", ventas.size.toString()))
        rows.add(emptyList())

        val headerIdx = rows.size
        rows.add(listOf("ID Venta", "Fecha", "Estado", "Total ($)", "Productos Comprados"))

        if (ventas.isEmpty()) {
            rows.add(listOf("-", "-", "-", "0.00", "Sin compras registradas"))
        } else {
            ventas.forEach { v ->
                val vId = v.str("id")
                val fechaRaw = v.str("registrada").ifEmpty { v.str("fecha_dispositivo").ifEmpty { v.str("fecha") } }
                val fechaForm = DajhoDateFormatter.format(fechaRaw)
                val total = v["total"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                val estado = v.str("estado").ifEmpty { "completada" }

                val detallesList = (v["detalle_venta"] ?: v["detallesVenta"] ?: v["detalles"])?.let {
                    runCatching { ScreenArgs.json.decodeFromJsonElement<List<DetalleVentaBalanceDto>>(it) }.getOrNull()
                } ?: emptyList()

                val productosSummary = if (detallesList.isNotEmpty()) {
                    detallesList.joinToString(" | ") { d ->
                        val pNombre = d.variante?.producto?.nombre ?: "Producto"
                        val cant = d.cantidad ?: 1
                        val pu = d.precio_unitario ?: 0.0
                        "${cant}x $pNombre ($${String.format(Locale.US, "%.2f", pu)})"
                    }
                } else {
                    "Sin detalle"
                }

                rows.add(listOf(
                    "#$vId",
                    fechaForm,
                    estado.replaceFirstChar { it.uppercase() },
                    String.format(Locale.US, "%.2f", total),
                    productosSummary
                ))
            }
        }

        return buildNativeXlsxFile(context, fileName, "Historial de Cliente", rows, headerIdx)
    }

    fun generateCatalogReportXlsx(
        context: Context,
        businessName: String,
        variantes: List<VarianteDto>
    ): File {
        val fileName = "Reporte_Catalogo_${businessName.replace(Regex("[^a-zA-Z0-9_]"), "_")}.xlsx"
        val rows = mutableListOf<List<String>>()

        rows.add(listOf("Negocio:", businessName))
        rows.add(emptyList())

        val headerIdx = rows.size
        rows.add(listOf("Producto", "SKU", "Código de Barras", "Talla", "Color", "Precio Venta ($)", "Stock Actual", "Descripción"))

        variantes.filter {it.producto?.visible_catalogo!=false}.forEach { v ->
            val prod = v.producto?.nombre ?: "Producto"
            val sku = v.sku.orEmpty()
            val cb = v.codigo_barras.orEmpty()
            val talla = v.talla.orEmpty()
            val color = v.color.orEmpty()
            val pv = v.precio_venta ?: 0.0
            val pc = v.precio_costo ?: 0.0
            val stock = v.stock_actual ?: 0

            rows.add(listOf(
                prod,
                sku,
                cb,
                talla,
                color,
                String.format(Locale.US, "%.2f", pv),
                stock.toString(),
                v.producto?.descripcion.orEmpty()
            ))
        }

        return buildNativeXlsxFile(context, fileName, "Catálogo de Productos", rows, headerIdx)
    }

    fun generatePurchaseReportXlsx(
        context: Context,
        title: String,
        businessName: String,
        providerName: String,
        fecha: String?,
        items: List<kotlinx.serialization.json.JsonObject>
    ): File {
        val fileName = "Reporte_Compra_${title.replace(Regex("[^a-zA-Z0-9_]"), "_")}.xlsx"
        val rows = mutableListOf<List<String>>()

        rows.add(listOf("Negocio:", businessName))
        rows.add(listOf("Proveedor:", providerName))
        if (!fecha.isNullOrBlank()) {
            rows.add(listOf("Fecha:", fecha))
        }
        rows.add(emptyList())

        val headerIdx = rows.size
        rows.add(listOf("Cantidad", "Variante / ID", "Costo Unitario ($)", "Subtotal ($)"))

        var totalCalculado = 0.0

        items.forEach { item ->
            val qty = item.str("cantidad").toIntOrNull() ?: 1
            val cost = item.str("costo_unitario").toDoubleOrNull() ?: 0.0
            val subtotal = qty * cost
            val varId = item.str("variante_id")
            totalCalculado += subtotal

            rows.add(listOf(
                qty.toString(),
                "Variante #$varId",
                String.format(Locale.US, "%.2f", cost),
                String.format(Locale.US, "%.2f", subtotal)
            ))
        }

        rows.add(emptyList())
        rows.add(listOf("TOTAL COMPRA", "", "", String.format(Locale.US, "%.2f", totalCalculado)))

        return buildNativeXlsxFile(context, fileName, "Detalle de Compra", rows, headerIdx)
    }

    fun generateTopSellingProductsXlsx(
        context: Context,
        businessName: String,
        periodText: String,
        items: List<Pair<String, Pair<Int, Double>>>
    ): File {
        val fileName = "Reporte_Productos_Mas_Vendidos_${businessName.replace(Regex("[^a-zA-Z0-9_]"), "_")}.xlsx"
        val rows = mutableListOf<List<String>>()

        rows.add(listOf("Negocio:", businessName))
        rows.add(listOf("Período:", periodText))
        rows.add(emptyList())

        val headerIdx = rows.size
        rows.add(listOf("Ranking", "Producto / Variante", "Unidades Vendidas", "Ingresos Generados ($)"))

        items.forEachIndexed { index, pair ->
            rows.add(listOf(
                (index + 1).toString(),
                pair.first,
                pair.second.first.toString(),
                String.format(Locale.US, "%.2f", pair.second.second)
            ))
        }

        return buildNativeXlsxFile(context, fileName, "Productos Más Vendidos", rows, headerIdx)
    }

    fun generateProfitabilityReportXlsx(
        context: Context,
        businessName: String,
        periodText: String,
        ingresos: Double,
        egresos: Double,
        gananciaNeta: Double,
        margenPorcentaje: Double
    ): File {
        val fileName = "Reporte_Rentabilidad_${businessName.replace(Regex("[^a-zA-Z0-9_]"), "_")}.xlsx"
        val rows = mutableListOf<List<String>>()

        rows.add(listOf("Negocio:", businessName))
        rows.add(listOf("Período:", periodText))
        rows.add(emptyList())

        val headerIdx = rows.size
        rows.add(listOf("Concepto", "Monto ($)"))

        rows.add(listOf("Ingresos por Ventas", String.format(Locale.US, "%.2f", ingresos)))
        rows.add(listOf("Egresos / Costos / Compras", String.format(Locale.US, "%.2f", egresos)))
        rows.add(listOf("Ganancia Neta", String.format(Locale.US, "%.2f", gananciaNeta)))
        rows.add(listOf("Margen de Rentabilidad", String.format(Locale.US, "%.2f%%", margenPorcentaje)))

        return buildNativeXlsxFile(context, fileName, "Rentabilidad", rows, headerIdx)
    }

    fun generateFullTreintaReportXlsx(
        context: Context,
        businessName: String,
        periodText: String,
        totalVentas: Double,
        totalEgresos: Double,
        gananciaNeta: Double,
        margenPct: Double,
        ticketPromedio: Double,
        cantidadVentas: Int,
        topProductos: List<Pair<String, Pair<Int, Double>>>
    ): File {
        val fileName = "Reporte_Completo_${businessName.replace(Regex("[^a-zA-Z0-9_]"), "_")}.xlsx"
        val rows = mutableListOf<List<String>>()

        rows.add(listOf("Negocio:", businessName))
        rows.add(listOf("Período:", periodText))
        rows.add(emptyList())

        val headerIdx = rows.size
        rows.add(listOf("Métrica / Concepto", "Valor"))
        rows.add(listOf("Ventas Totales (Ingresos)", String.format(Locale.US, "%.2f", totalVentas)))
        rows.add(listOf("Egresos (Compras y Gastos)", String.format(Locale.US, "%.2f", totalEgresos)))
        rows.add(listOf("Ganancia Neta", String.format(Locale.US, "%.2f", gananciaNeta)))
        rows.add(listOf("Margen % de Rentabilidad", String.format(Locale.US, "%.1f%%", margenPct)))
        rows.add(listOf("Total de Ventas Realizadas", cantidadVentas.toString()))
        rows.add(listOf("Ticket Promedio por Venta", String.format(Locale.US, "%.2f", ticketPromedio)))

        rows.add(emptyList())
        rows.add(listOf("TOP PRODUCTOS MÁS VENDIDOS", ""))
        rows.add(listOf("Ranking", "Producto / Variante", "Unidades", "Ingresos ($)"))

        topProductos.forEachIndexed { idx, pair ->
            rows.add(listOf(
                (idx + 1).toString(),
                pair.first,
                pair.second.first.toString(),
                String.format(Locale.US, "%.2f", pair.second.second)
            ))
        }

        return buildNativeXlsxFile(context, fileName, "Resumen Financiero", rows, headerIdx)
    }

    fun shareXlsxReport(context: Context, file: File, subject: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(subject, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Compartir reporte Excel (.xlsx)"))
    }

    private fun buildNativeXlsxFile(
        context: Context,
        fileName: String,
        sheetName: String,
        rows: List<List<String>>,
        headerRowIndex: Int = -1
    ): File {
        val file = File(context.cacheDir, fileName)

        val contentTypesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
 <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
 <Default Extension="xml" ContentType="application/xml"/>
 <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
 <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
 <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>""".trimIndent()

        val rootRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
 <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>""".trimIndent()

        val workbookRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
 <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
 <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>""".trimIndent()

        val workbookXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
 <sheets>
  <sheet name="${escapeXml(sheetName)}" sheetId="1" r:id="rId1"/>
 </sheets>
</workbook>""".trimIndent()

        val stylesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
 <fonts count="2">
  <font><sz val="11"/><color rgb="FF000000"/><name val="Calibri"/></font>
  <font><b val="1"/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
 </fonts>
 <fills count="3">
  <fill><patternFill patternType="none"/></fill>
  <fill><patternFill patternType="gray125"/></fill>
  <fill><patternFill patternType="solid"><fgColor rgb="FF0F172A"/></patternFill></fill>
 </fills>
 <borders count="1"><border/></borders>
 <cellStyleXfs count="1"><xf/></cellStyleXfs>
 <cellXfs count="2">
  <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
  <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
 </cellXfs>
</styleSheet>""".trimIndent()

        val sheetSb = StringBuilder()
        sheetSb.appendLine("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        sheetSb.appendLine("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
        sheetSb.appendLine(" <sheetData>")

        rows.forEachIndexed { rIdx, row ->
            val rowNum = rIdx + 1
            val isHeader = (rIdx == headerRowIndex)
            val styleAttr = if (isHeader) " s=\"1\"" else ""

            sheetSb.appendLine("  <row r=\"$rowNum\">")
            row.forEachIndexed { cIdx, cellValue ->
                val colLetter = getColumnLetter(cIdx)
                val cellRef = "$colLetter$rowNum"

                if (cellValue.toDoubleOrNull() != null && !isHeader) {
                    val num = cellValue.toDouble()
                    sheetSb.appendLine("   <c r=\"$cellRef\"$styleAttr><v>$num</v></c>")
                } else {
                    val escaped = escapeXml(cellValue)
                    sheetSb.appendLine("   <c r=\"$cellRef\" t=\"inlineStr\"$styleAttr><is><t>$escaped</t></is></c>")
                }
            }
            sheetSb.appendLine("  </row>")
        }

        sheetSb.appendLine(" </sheetData>")
        sheetSb.appendLine("</worksheet>")

        FileOutputStream(file).use { fos ->
            ZipOutputStream(fos).use { zos ->
                writeZipEntry(zos, "[Content_Types].xml", contentTypesXml)
                writeZipEntry(zos, "_rels/.rels", rootRelsXml)
                writeZipEntry(zos, "xl/_rels/workbook.xml.rels", workbookRelsXml)
                writeZipEntry(zos, "xl/workbook.xml", workbookXml)
                writeZipEntry(zos, "xl/styles.xml", stylesXml)
                writeZipEntry(zos, "xl/worksheets/sheet1.xml", sheetSb.toString())
            }
        }

        return file
    }

    private fun writeZipEntry(zos: ZipOutputStream, entryName: String, content: String) {
        zos.putNextEntry(ZipEntry(entryName))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun getColumnLetter(colIndex: Int): String {
        var index = colIndex
        val sb = StringBuilder()
        while (index >= 0) {
            sb.insert(0, 'A' + (index % 26))
            index = (index / 26) - 1
        }
        return sb.toString()
    }

    private fun escapeXml(input: String): String {
        return input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}
