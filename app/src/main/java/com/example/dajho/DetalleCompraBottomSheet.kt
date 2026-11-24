package com.example.dajho

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import kotlinx.serialization.json.*
import java.util.Locale

class DetalleCompraBottomSheet() : BottomSheetDialogFragment() {

    constructor(
        compraId: Long,
        proveedorNombre: String,
        fecha: String,
        total: Double,
        itemsJson: String
    ) : this() {
        arguments = Bundle().apply {
            putLong("compraId", compraId)
            putString("proveedorNombre", proveedorNombre)
            putString("fecha", fecha)
            putDouble("total", total)
            putString("itemsJson", itemsJson)
        }
    }

    private val compraId: Long get() = requireArguments().getLong("compraId")
    private val proveedorNombre: String get() = requireArguments().getString("proveedorNombre") ?: "Proveedor"
    private val fecha: String get() = requireArguments().getString("fecha").orEmpty()
    private val total: Double get() = requireArguments().getDouble("total")
    private val itemsJson: String get() = requireArguments().getString("itemsJson").orEmpty()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.bottom_sheet_detalle_compra, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        view.findViewById<TextView>(R.id.tvTituloDetalleCompra).text = "Compra #$compraId"
        view.findViewById<TextView>(R.id.tvProveedorCompra).text = getString(R.string.purchase_provider_label, proveedorNombre)
        val fechaFormateada = DajhoDateFormatter.format(fecha)
        view.findViewById<TextView>(R.id.tvFechaCompra).text = getString(R.string.purchase_date_label, fechaFormateada)

        val lista = view.findViewById<LinearLayout>(R.id.layoutDetallesCompra)
        val negocioNombre = (activity as? HomeActivity)?.findViewById<TextView>(R.id.tvBusinessName)?.text?.toString()?.replace(" ▾", "")?.trim() ?: "DAJHO"

        val items = runCatching {
            ScreenArgs.json.parseToJsonElement(itemsJson).jsonArray.map { it.jsonObject }
        }.getOrDefault(emptyList())

        // Botones de Acción
        val layoutBotones = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 16) }
        }

        val btnImprimir = MaterialButton(requireContext()).apply {
            text = "Imprimir comprobante"
            setIconResource(R.drawable.ic_printer)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 8 }
            setOnClickListener {
                val comprobanteText = buildString {
                    appendLine("================================")
                    appendLine("       COMPROBANTE DE COMPRA    ")
                    appendLine("================================")
                    appendLine("Negocio: $negocioNombre")
                    appendLine("Compra #$compraId")
                    appendLine("Proveedor: $proveedorNombre")
                    if (fecha.isNotBlank()) appendLine("Fecha: $fecha")
                    appendLine("--------------------------------")
                    items.forEach { item ->
                        val qty = item.str("cantidad")
                        val cost = item.str("costo_unitario")
                        val varId = item.str("variante_id")
                        appendLine("Variante #$varId: $qty x $$cost")
                    }
                    appendLine("--------------------------------")
                    appendLine("TOTAL COMPRA: $${String.format(Locale.US, "%.2f", total)}")
                    appendLine("================================")
                }
                ReceiptPrinter.print(requireActivity(), "Compra #$compraId", comprobanteText)
            }
        }

        val btnExportar = MaterialButton(requireContext()).apply {
            text = "Exportar Excel (.xlsx)"
            setIconResource(R.drawable.ic_catalog)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = 8 }
            setOnClickListener {
                val excelFile = ExcelReportExporter.generatePurchaseReportXlsx(
                    requireContext(),
                    "Compra_#$compraId",
                    negocioNombre,
                    proveedorNombre,
                    fecha,
                    items
                )
                ExcelReportExporter.shareXlsxReport(requireContext(), excelFile, "Reporte Compra #$compraId")
            }
        }

        layoutBotones.addView(btnImprimir)
        layoutBotones.addView(btnExportar)
        lista.addView(layoutBotones)

        if (items.isEmpty()) {
            lista.addView(TextView(requireContext()).apply {
                text = "No hay productos registrados en esta compra"
                textSize = 14f
                setPadding(0, 16, 0, 16)
            })
            return
        }

        var totalCalculado = 0.0

        items.forEach { item ->
            val qty = item.str("cantidad").toIntOrNull() ?: 1
            val cost = item.str("costo_unitario").toDoubleOrNull() ?: 0.0
            val subtotal = qty * cost
            totalCalculado += subtotal
            val varId = item.str("variante_id")

            val itemCard = MaterialCardView(requireContext()).apply {
                radius = 16f
                strokeWidth = 1
                strokeColor = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_outline)
                cardElevation = 0f
                setCardBackgroundColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.bg_app))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 12) }

                val container = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(16, 14, 16, 14)

                    val topRow = LinearLayout(requireContext()).apply {
                        orientation = LinearLayout.HORIZONTAL

                        val tvProd = TextView(requireContext()).apply {
                            text = "${qty}x  Variante #$varId"
                            textSize = 15f
                            setTypeface(null, android.graphics.Typeface.BOLD)
                            setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        }

                        val tvSub = TextView(requireContext()).apply {
                            text = "$${String.format(Locale.US, "%.2f", subtotal)}"
                            textSize = 15f
                            setTypeface(null, android.graphics.Typeface.BOLD)
                            setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                        }

                        addView(tvProd)
                        addView(tvSub)
                    }
                    addView(topRow)

                    val tvUnitPrice = TextView(requireContext()).apply {
                        text = "Costo unitario: $${String.format(Locale.US, "%.2f", cost)}"
                        textSize = 14f
                        setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
                        setPadding(0, 2, 0, 0)
                    }
                    addView(tvUnitPrice)
                }

                addView(container)
            }

            lista.addView(itemCard)
        }

        // Card Total
        val totalCard = MaterialCardView(requireContext()).apply {
            radius = 16f
            setCardBackgroundColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.ui_header_bg))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 8, 0, 0) }

            val totalContainer = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(20, 16, 20, 16)

                val tvTotalLabel = TextView(requireContext()).apply {
                    text = "TOTAL COMPRA"
                    textSize = 15f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(android.graphics.Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }

                val displayTotal = if (total > 0) total else totalCalculado
                val tvTotalVal = TextView(requireContext()).apply {
                    text = "$${String.format(Locale.US, "%.2f", displayTotal)}"
                    textSize = 18f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.ui_header_positive))
                }

                addView(tvTotalLabel)
                addView(tvTotalVal)
            }

            addView(totalContainer)
        }

        lista.addView(totalCard)
    }
}
