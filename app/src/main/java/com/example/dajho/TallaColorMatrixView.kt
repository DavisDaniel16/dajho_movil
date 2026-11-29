package com.example.dajho

import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import androidx.core.content.ContextCompat

class TallaColorMatrixView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : HorizontalScrollView(context, attrs, defStyleAttr) {

    private val tableLayout = TableLayout(context).apply {
        layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
        isStretchAllColumns = false
    }

    init {
        addView(tableLayout)
        isFillViewport = true
    }

    fun renderMatrix(
        variantes: List<VarianteDto>,
        onVariantSelected: (VarianteDto) -> Unit = {}
    ) {
        tableLayout.removeAllViews()
        if (variantes.isEmpty()) return

        val tallas = variantes.mapNotNull { it.talla?.takeIf { t -> t.isNotBlank() } }.distinct().sorted()
        val colores = variantes.mapNotNull { it.color?.takeIf { c -> c.isNotBlank() } }.distinct().sorted()

        if (tallas.isEmpty() || colores.isEmpty()) return

        val density = resources.displayMetrics.density
        val cellPaddingPx = (8 * density).toInt()
        val cellMinWidthPx = (60 * density).toInt()

        // 1. Header Row (Colores / Tallas)
        val headerRow = TableRow(context).apply {
            setPadding(0, 0, 0, (8 * density).toInt())
        }

        val cornerHeader = TextView(context).apply {
            text = "Color / Talla"
            setTypeface(null, Typeface.BOLD)
            setTextSize(12f)
            setTextColor(ContextCompat.getColor(context, R.color.on_surface_variant))
            setPadding(cellPaddingPx, cellPaddingPx, cellPaddingPx, cellPaddingPx)
            minWidth = (90 * density).toInt()
            gravity = Gravity.CENTER_VERTICAL
        }
        headerRow.addView(cornerHeader)

        for (talla in tallas) {
            val tallaHeader = TextView(context).apply {
                text = talla
                setTypeface(null, Typeface.BOLD)
                setTextSize(13f)
                setTextColor(ContextCompat.getColor(context, R.color.on_surface))
                setBackgroundResource(R.drawable.bg_bottom_sheet)
                setBackgroundColor(ContextCompat.getColor(context, R.color.primary_container))
                setTextColor(ContextCompat.getColor(context, R.color.on_primary_container))
                setPadding(cellPaddingPx, cellPaddingPx, cellPaddingPx, cellPaddingPx)
                minWidth = cellMinWidthPx
                gravity = Gravity.CENTER
            }
            headerRow.addView(tallaHeader)
        }
        tableLayout.addView(headerRow)

        // 2. Data Rows (One per Color)
        for (color in colores) {
            val dataRow = TableRow(context).apply {
                setPadding(0, (2 * density).toInt(), 0, (2 * density).toInt())
            }

            val colorLabel = TextView(context).apply {
                text = color
                setTypeface(null, Typeface.BOLD)
                setTextSize(13f)
                setTextColor(ContextCompat.getColor(context, R.color.on_surface))
                setPadding(cellPaddingPx, cellPaddingPx, cellPaddingPx, cellPaddingPx)
                minWidth = (90 * density).toInt()
                gravity = Gravity.CENTER_VERTICAL
            }
            dataRow.addView(colorLabel)

            for (talla in tallas) {
                val match = variantes.find {
                    it.color?.equals(color, ignoreCase = true) == true &&
                        it.talla?.equals(talla, ignoreCase = true) == true
                }

                val cellView = TextView(context).apply {
                    minWidth = cellMinWidthPx
                    minHeight = (44 * density).toInt()
                    setPadding(cellPaddingPx, cellPaddingPx, cellPaddingPx, cellPaddingPx)
                    gravity = Gravity.CENTER
                    setTextSize(13f)

                    if (match == null) {
                        text = "--"
                        setTextColor(ContextCompat.getColor(context, R.color.on_surface_variant))
                        setBackgroundColor(ContextCompat.getColor(context, R.color.surface_variant))
                        contentDescription = "$color / Talla $talla: No fabricada"
                    } else {
                        val stock = match.stock_actual ?: 0
                        val minStock = match.stock_minimo ?: 0

                        when {
                            stock == 0 -> {
                                text = "Agotado\n(0)"
                                setTypeface(null, Typeface.BOLD)
                                setTextColor(ContextCompat.getColor(context, R.color.error))
                                setBackgroundColor(ContextCompat.getColor(context, R.color.error_container))
                                contentDescription = "$color / Talla $talla: Agotado"
                            }
                            stock <= minStock -> {
                                text = "Bajo\n($stock)"
                                setTypeface(null, Typeface.BOLD)
                                setTextColor(ContextCompat.getColor(context, R.color.warning))
                                setBackgroundColor(ContextCompat.getColor(context, R.color.warning_container))
                                contentDescription = "$color / Talla $talla: Stock bajo ($stock unidades)"
                            }
                            else -> {
                                text = "Stock\n($stock)"
                                setTypeface(null, Typeface.BOLD)
                                setTextColor(ContextCompat.getColor(context, R.color.success))
                                setBackgroundColor(ContextCompat.getColor(context, R.color.success_container))
                                contentDescription = "$color / Talla $talla: Disponible ($stock unidades)"
                            }
                        }

                        isFocusable = true
                        isClickable = true
                        setOnClickListener { onVariantSelected(match) }
                    }
                }
                dataRow.addView(cellView)
            }
            tableLayout.addView(dataRow)
        }
    }
}
