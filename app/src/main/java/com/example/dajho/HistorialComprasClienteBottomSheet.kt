package com.example.dajho

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import java.util.Locale

class HistorialComprasClienteBottomSheet() : BottomSheetDialogFragment() {
    constructor(negocioId: Long, clienteId: Long, clienteNombre: String) : this() {
        arguments = Bundle().apply {
            putLong("negocio_id", negocioId)
            putLong("cliente_id", clienteId)
            putString("cliente_nombre", clienteNombre)
        }
    }

    private val negocioId: Long get() = requireArguments().getLong("negocio_id")
    private val clienteId: Long get() = requireArguments().getLong("cliente_id")
    private val clienteNombre: String get() = requireArguments().getString("cliente_nombre") ?: "Cliente"

    private lateinit var containerVentas: LinearLayout
    private var ventasCliente = mutableListOf<JsonObject>()
    private var deudasCliente = listOf<DeudaDto>()
    private var totalComprado = 0.0
    private var saldoPendiente = 0.0
    private var comprasCount = 0
    private var ultimaCompraFecha: String? = null
    private var clienteTelefono: String? = null
    private var selectedFilter = "Todas"

    private val Int.dp: Int get() = (this * resources.displayMetrics.density).toInt()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.bottom_sheet_detalle_compra, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        view.findViewById<TextView>(R.id.tvTituloDetalleCompra).text = "Ficha del Cliente"
        view.findViewById<TextView>(R.id.tvProveedorCompra).text = "Historial y saldo de $clienteNombre"
        view.findViewById<TextView>(R.id.tvFechaCompra).visibility = View.GONE

        containerVentas = view.findViewById(R.id.layoutDetallesCompra)
        containerVentas.removeAllViews()

        cargarComprasCliente()
    }

    private fun cargarComprasCliente() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val db = DajhoDatabase.getInstance(requireContext())
                val cachedVentas = db.getGestionItems(negocioId, "ventas")
                var allVentas = cachedVentas?.let {
                    runCatching { ScreenArgs.json.parseToJsonElement(it).jsonArray.map { row -> row.jsonObject } }.getOrNull()
                } ?: emptyList()

                if (requireContext().hasInternetConnection()) {
                    runCatching {
                        val remote = SupabaseModule.client.from("venta").select(
                            Columns.raw(SaleDetailRepository.COLUMNS)
                        ) {
                            filter {
                                eq("negocio_id", negocioId)
                                eq("cliente_id", clienteId)
                            }
                            order("id", Order.DESCENDING)
                        }.decodeAs<JsonArray>().map { it.jsonObject }
                        if (remote.isNotEmpty()) {
                            allVentas = remote
                        }
                    }
                }

                ventasCliente = allVentas.filter { v ->
                    val cId = v.str("cliente_id").toLongOrNull()
                        ?: (v["cliente"] as? JsonObject)?.str("id")?.toLongOrNull()
                    cId == clienteId
                }.sortedByDescending { v ->
                    v.str("id").toLongOrNull() ?: 0L
                }.toMutableList()

                // Cargar deudas y teléfono del cliente
                runCatching {
                    val allDebts = CustomerRepository.debts(negocioId, context = requireContext())
                    deudasCliente = allDebts.filter { it.cliente_id == clienteId }
                    saldoPendiente = deudasCliente.filter { (it.estado ?: "").lowercase(Locale.ROOT) != "pagado" }
                        .sumOf { it.saldo ?: it.monto_original ?: 0.0 }

                    val allCustomers = CustomerRepository.clients(negocioId, context = requireContext())
                    clienteTelefono = allCustomers.firstOrNull { it.id == clienteId }?.telefono
                }

                val comprasValidas = ventasCliente.filter { v -> v.str("estado").lowercase(Locale.ROOT) != "anulada" }
                totalComprado = comprasValidas.sumOf { v -> v["total"]?.jsonPrimitive?.doubleOrNull ?: 0.0 }
                comprasCount = comprasValidas.size
                ultimaCompraFecha = comprasValidas.firstOrNull()?.let { v ->
                    v.str("registrada").ifEmpty { v.str("fecha_dispositivo").ifEmpty { v.str("fecha") } }
                }

                renderUI()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                renderUI()
            }
        }
    }

    private fun renderUI() {
        containerVentas.removeAllViews()

        // 1. Tarjeta Resumen / Ficha del Cliente
        val cardResumen = MaterialCardView(requireContext()).apply {
            radius = 16.dp.toFloat()
            setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.card_bg))
            strokeWidth = 1.dp
            strokeColor = ContextCompat.getColor(requireContext(), R.color.sale_outline)
            cardElevation = 1.dp.toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 16.dp }

            val layout = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(16.dp, 16.dp, 16.dp, 16.dp)

                // Header Cliente
                val headerRow = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL

                    val avatarCard = MaterialCardView(requireContext()).apply {
                        radius = 20.dp.toFloat()
                        setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.sky_light))
                        cardElevation = 0f
                        strokeWidth = 0
                        layoutParams = LinearLayout.LayoutParams(40.dp, 40.dp).apply { marginEnd = 12.dp }

                        val icon = android.widget.ImageView(requireContext()).apply {
                            setImageResource(R.drawable.ic_user_avatar)
                            setPadding(8.dp, 8.dp, 8.dp, 8.dp)
                            setColorFilter(ContextCompat.getColor(requireContext(), R.color.text_primary))
                        }
                        addView(icon)
                    }

                    val infoLayout = LinearLayout(requireContext()).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

                        addView(TextView(requireContext()).apply {
                            text = clienteNombre
                            textSize = 16f
                            setTypeface(null, android.graphics.Typeface.BOLD)
                            setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
                        })

                        val subText = if (ultimaCompraFecha.isNullOrBlank()) "Sin compras registradas"
                        else "Última compra: ${DajhoDateFormatter.format(ultimaCompraFecha)}"
                        addView(TextView(requireContext()).apply {
                            text = subText
                            textSize = 13f
                            setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary))
                        })
                    }

                    addView(avatarCard)
                    addView(infoLayout)
                }
                addView(headerRow)

                // Separador
                addView(View(requireContext()).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1.dp).apply {
                        topMargin = 12.dp
                        bottomMargin = 12.dp
                    }
                    setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.sale_outline))
                })

                // Métricas 2x2
                val metricsLayout = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.HORIZONTAL
                    weightSum = 2f

                    // Columna 1: Total Comprado
                    val col1 = LinearLayout(requireContext()).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

                        addView(TextView(requireContext()).apply {
                            text = "TOTAL COMPRADO"
                            textSize = 11f
                            setTypeface(null, android.graphics.Typeface.BOLD)
                            setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary))
                        })
                        addView(TextView(requireContext()).apply {
                            text = "$${String.format(Locale.US, "%.2f", totalComprado)}"
                            textSize = 18f
                            setTypeface(null, android.graphics.Typeface.BOLD)
                            setTextColor(ContextCompat.getColor(requireContext(), R.color.feedback_success_fg))
                        })
                        addView(TextView(requireContext()).apply {
                            text = "$comprasCount compras registradas"
                            textSize = 12f
                            setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary))
                        })
                    }

                    // Columna 2: Saldo Pendiente (Deuda)
                    val col2 = LinearLayout(requireContext()).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

                        addView(TextView(requireContext()).apply {
                            text = "SALDO PENDIENTE"
                            textSize = 11f
                            setTypeface(null, android.graphics.Typeface.BOLD)
                            setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary))
                        })
                        addView(TextView(requireContext()).apply {
                            text = "$${String.format(Locale.US, "%.2f", saldoPendiente)}"
                            textSize = 18f
                            setTypeface(null, android.graphics.Typeface.BOLD)
                            setTextColor(ContextCompat.getColor(requireContext(), if (saldoPendiente > 0) R.color.feedback_pending_fg else R.color.text_secondary))
                        })
                        addView(TextView(requireContext()).apply {
                            text = if (saldoPendiente > 0) "${deudasCliente.count { (it.estado ?: "").lowercase(Locale.ROOT) != "pagado" }} deudas fijas" else "Sin deudas activas"
                            textSize = 12f
                            setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary))
                        })
                    }

                    addView(col1)
                    addView(col2)
                }
                addView(metricsLayout)

                if (saldoPendiente > 0) {
                    val btnWhatsapp = MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                        text = "Enviar Recordatorio por WhatsApp"
                        setIconResource(R.drawable.ic_catalog)
                        textSize = 13f
                        cornerRadius = 10.dp
                        strokeColor = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.sale_outline))
                        setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
                        iconTint = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.text_primary))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = 12.dp }
                        setOnClickListener {
                            val negocioNombre = (activity as? HomeActivity)?.findViewById<TextView>(R.id.tvBusinessName)?.text?.toString()?.replace(" ▾", "")?.trim() ?: "DAJHO"
                            val phone = clienteTelefono
                            val msg = "Hola $clienteNombre, de parte de $negocioNombre. Te compartimos el estado de tu cuenta: tienes un saldo pendiente de $${String.format(Locale.US, "%.2f", saldoPendiente)}. ¡Agradecemos tu preferencia!"
                            WhatsappHelper.send(requireContext(), phone, msg)
                        }
                    }
                    addView(btnWhatsapp)
                }
            }
            addView(layout)
        }
        containerVentas.addView(cardResumen)

        // 2. Filtro Chips por Estado
        val filterScrollView = HorizontalScrollView(requireContext()).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12.dp }

            val filterLayout = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
            }

            val filterOptions = listOf("Todas", "Completadas", "Fiadas", "Anuladas")
            filterOptions.forEach { opt ->
                val isSelected = opt == selectedFilter
                val chip = MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    text = opt
                    textSize = 13f
                    cornerRadius = 16.dp
                    strokeWidth = 1.dp
                    strokeColor = android.content.res.ColorStateList.valueOf(
                        ContextCompat.getColor(requireContext(), if (isSelected) R.color.sale_accent else R.color.sale_outline)
                    )
                    backgroundTintList = android.content.res.ColorStateList.valueOf(
                        ContextCompat.getColor(requireContext(), if (isSelected) R.color.sale_accent else R.color.bg_app)
                    )
                    setTextColor(ContextCompat.getColor(requireContext(), if (isSelected) android.R.color.white else R.color.text_primary))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = 8.dp }
                    setOnClickListener {
                        selectedFilter = opt
                        renderUI()
                    }
                }
                filterLayout.addView(chip)
            }
            addView(filterLayout)
        }
        containerVentas.addView(filterScrollView)

        // Filtrar lista de ventas
        val ventasFiltradas = ventasCliente.filter { v ->
            val st = v.str("estado").lowercase(Locale.ROOT)
            val pagoStr = (v["venta_pago"] ?: v["venta_pagos"] ?: v["pagos"] ?: v["pago"] ?: v["metodo"])?.toString()?.lowercase(Locale.ROOT).orEmpty()
            val hasFiado = st.contains("fiad") || pagoStr.contains("fiado")
            val isAnulada = st.contains("anul") || st.contains("cancel")

            when (selectedFilter) {
                "Completadas" -> !isAnulada && !hasFiado
                "Fiadas" -> !isAnulada && hasFiado
                "Anuladas" -> isAnulada
                else -> true
            }
        }

        if (ventasFiltradas.isEmpty()) {
            containerVentas.addView(TextView(requireContext()).apply {
                text = if (selectedFilter == "Todas") "Este cliente no tiene compras registradas."
                else "No hay compras con estado \"$selectedFilter\"."
                textSize = 14f
                setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary))
                setPadding(0, 16.dp, 0, 16.dp)
            })
        } else {
            // Renderizar Tarjetas de Venta
            ventasFiltradas.forEach { v ->
                val vId = v.str("id")
                val fechaRaw = v.str("registrada").ifEmpty { v.str("fecha_dispositivo").ifEmpty { v.str("fecha") } }
                val fechaForm = DajhoDateFormatter.format(fechaRaw)
                val total = v["total"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                val estadoRaw = v.str("estado").lowercase(Locale.ROOT).ifEmpty { "completada" }

                val detallesList = (v["detalle_venta"] ?: v["detallesVenta"] ?: v["detalles"])?.let {
                    runCatching { ScreenArgs.json.decodeFromJsonElement<List<DetalleVentaBalanceDto>>(it) }.getOrNull()
                } ?: emptyList()

                val card = MaterialCardView(requireContext()).apply {
                    radius = 12.dp.toFloat()
                    strokeWidth = 1.dp
                    strokeColor = ContextCompat.getColor(requireContext(), R.color.sale_outline)
                    cardElevation = 0f
                    setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.bg_app))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = 10.dp }

                    val layout = LinearLayout(requireContext()).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(14.dp, 12.dp, 14.dp, 12.dp)

                        // Top Row: Venta #ID & Total
                        val topRow = LinearLayout(requireContext()).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL

                            val tvId = TextView(requireContext()).apply {
                                text = "Venta #$vId"
                                textSize = 15f
                                setTypeface(null, android.graphics.Typeface.BOLD)
                                setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
                                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                            }

                            val tvTotal = TextView(requireContext()).apply {
                                text = "$${String.format(Locale.US, "%.2f", total)}"
                                textSize = 15f
                                setTypeface(null, android.graphics.Typeface.BOLD)
                                setTextColor(ContextCompat.getColor(requireContext(), if (estadoRaw == "anulada") R.color.feedback_error_fg else R.color.feedback_success_fg))
                            }

                            addView(tvId)
                            addView(tvTotal)
                        }
                        addView(topRow)

                        // Middle Row: Fecha & Estado Badge
                        val midRow = LinearLayout(requireContext()).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(0, 4.dp, 0, 0)

                            val tvFecha = TextView(requireContext()).apply {
                                text = "Fecha: $fechaForm"
                                textSize = 13f
                                setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary))
                                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                            }

                            val st = estadoRaw.lowercase(Locale.ROOT)
                            val pagoStr = (v["venta_pago"] ?: v["venta_pagos"] ?: v["pagos"] ?: v["pago"] ?: v["metodo"])?.toString()?.lowercase(Locale.ROOT).orEmpty()
                            val hasFiado = st.contains("fiad") || pagoStr.contains("fiado")
                            val isAnulada = st.contains("anul") || st.contains("cancel")

                            val badgeText = when {
                                isAnulada -> "Anulada"
                                hasFiado -> "Fiada"
                                else -> "Completada"
                            }
                            val badgeBg = when {
                                isAnulada -> R.color.feedback_error_bg
                                hasFiado -> R.color.feedback_pending_bg
                                else -> R.color.feedback_success_bg
                            }
                            val badgeFg = when {
                                isAnulada -> R.color.feedback_error_fg
                                hasFiado -> R.color.feedback_pending_fg
                                else -> R.color.feedback_success_fg
                            }

                            val tvStatus = TextView(requireContext()).apply {
                                text = badgeText
                                textSize = 12f
                                setTypeface(null, android.graphics.Typeface.BOLD)
                                setTextColor(ContextCompat.getColor(requireContext(), badgeFg))
                                setBackgroundColor(ContextCompat.getColor(requireContext(), badgeBg))
                                setPadding(10.dp, 3.dp, 10.dp, 3.dp)
                            }

                            addView(tvFecha)
                            addView(tvStatus)
                        }
                        addView(midRow)

                        // Resumen de productos
                        if (detallesList.isNotEmpty()) {
                            val itemsText = detallesList.take(3).joinToString("  ·  ") { d ->
                                "${d.cantidad ?: 1}x ${d.variante?.producto?.nombre ?: "Producto"}"
                            } + if (detallesList.size > 3) "  (+${detallesList.size - 3} más)" else ""

                            addView(TextView(requireContext()).apply {
                                text = itemsText
                                textSize = 13f
                                setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary))
                                setPadding(0, 6.dp, 0, 0)
                            })
                        }

                        // Indicador de acción
                        addView(TextView(requireContext()).apply {
                            text = "Toca para ver comprobante o reimprimir ›"
                            textSize = 12f
                            setTextColor(ContextCompat.getColor(requireContext(), R.color.sale_accent))
                            setPadding(0, 6.dp, 0, 0)
                        })
                    }

                    setOnClickListener {
                        DetalleVentaBottomSheet.create(SaleDetail.fromJson(v, SaleDetail("Venta #$vId", details=detallesList)), negocioId).show(childFragmentManager, "DetalleVentaBottomSheet")
                    }

                    addView(layout)
                }

                containerVentas.addView(card)
            }
        }

        // Botón Abono si el cliente tiene saldo pendiente por cobrar
        if (saldoPendiente > 0) {
            val btnAbono = MaterialButton(requireContext()).apply {
                text = "Registrar Abono ($${String.format(Locale.US, "%.2f", saldoPendiente)} pendiente)"
                setIconResource(R.drawable.ic_balance)
                backgroundTintList = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.feedback_pending_fg))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 12.dp }
                setOnClickListener {
                    DeudasDetalleBottomSheet(clienteNombre, deudasCliente).show(childFragmentManager, "DeudasDetalleBottomSheet")
                }
            }
            containerVentas.addView(btnAbono)
        }

        // Botón Exportar XLSX del cliente
        val btnExport = MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Exportar Historial del Cliente (.xlsx)"
            setIconResource(R.drawable.ic_catalog)
            strokeColor = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.sale_outline))
            setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
            iconTint = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 12.dp }
            setOnClickListener {
                val negocioNombre = (activity as? HomeActivity)?.findViewById<TextView>(R.id.tvBusinessName)?.text?.toString()?.replace(" ▾", "")?.trim() ?: "DAJHO"
                val file = ExcelReportExporter.generateClientHistoryXlsx(
                    requireContext(), clienteNombre, negocioNombre, totalComprado, saldoPendiente, ventasCliente
                )
                ExcelReportExporter.shareXlsxReport(requireContext(), file, "Historial de Compras - $clienteNombre")
            }
        }
        containerVentas.addView(btnExport)
    }
}
