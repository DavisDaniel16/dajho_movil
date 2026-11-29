package com.example.dajho

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

class DetalleVentaBottomSheet() : BottomSheetDialogFragment() {
    constructor(tituloVenta: String, detalles: List<DetalleVentaBalanceDto>) : this() {
        arguments=Bundle().apply { putString("sale_detail",ScreenArgs.json.encodeToString(SaleDetail(tituloVenta,details=detalles))) }
    }
    companion object {
        internal fun create(detail: SaleDetail, business: Long?) = DetalleVentaBottomSheet().apply {
            arguments=Bundle().apply {
                putString("sale_detail",ScreenArgs.json.encodeToString(detail))
                business?.let { putLong("business",it) }
            }
        }
    }
    private lateinit var detail: SaleDetail
    private val businessName get() = (activity as? HomeActivity)?.findViewById<TextView>(R.id.tvBusinessName)?.text
        ?.toString()?.replace(" ▾","")?.trim() ?: "DAJHO"
    private val Int.dp get() = (this * resources.displayMetrics.density).toInt()
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
        inflater.inflate(R.layout.bottom_sheet_detalle_venta,container,false)

    override fun onViewCreated(view: View, state: Bundle?) {
        val args=requireArguments()
        detail=state?.getString("sale_detail")?.let { ScreenArgs.json.decodeFromString(it) }
            ?: args.getString("sale_detail")?.let { ScreenArgs.json.decodeFromString(it) }
            // Preserve restoration of sheets opened by an earlier app version.
            ?: SaleDetail(ScreenArgs.json.decodeFromString(args.getString("tituloVenta")!!),
                details=ScreenArgs.json.decodeFromString(args.getString("detalles")!!))
        render()
        view.findViewById<View>(R.id.saleDetailPrint).setOnClickListener {
            ReceiptPrinter.print(requireActivity(),detail.title,detail.receipt(businessName).lineSequence()
                .flatMap { it.chunked(40).ifEmpty { listOf("") }.asSequence() }.joinToString("\n"),isThermal58mm=true)
        }
        view.findViewById<View>(R.id.saleDetailPdf).setOnClickListener { export("pdf") }
        view.findViewById<View>(R.id.saleDetailImage).setOnClickListener { export("png") }
        view.findViewById<View>(R.id.saleDetailExcel).setOnClickListener { export("xlsx") }
        val business=args.getLong("business").takeIf { it>0 } ?: return
        val ctx=requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val owner=SyncManager.ownerFor(business)
                SaleDetailRepository.observe(ctx,business,owner,detail).collect { snapshot ->
                    if (BusinessSession.selectedId!=business || BusinessSession.localUserId!=owner) return@collect
                    snapshot.error?.let { failure ->
                        val diagnostic=when(failure) {
                            is io.github.jan.supabase.exceptions.RestException -> "HTTP ${failure.statusCode}: ${failure.description?.take(400) ?: failure.error}"
                            is kotlinx.serialization.SerializationException -> failure.message?.substringBefore("JSON input:")?.take(240)
                            else -> failure.javaClass.simpleName
                        }
                        android.util.Log.w("SaleDetailLoad", "Detalle no actualizado: $diagnostic")
                    }
                    snapshot.value?.let { detail=it;render() }
                    view.findViewById<TextView>(R.id.saleDetailStatus).apply {
                        text=snapshot.statusText()
                        visibility=if (text.isBlank()) View.GONE else View.VISIBLE
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                view.findViewById<TextView>(R.id.saleDetailStatus).apply { text="Detalle guardado · No se pudo actualizar";visibility=View.VISIBLE }
            }
        }
    }
    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        if (::detail.isInitialized) out.putString("sale_detail",ScreenArgs.json.encodeToString(detail))
    }
    override fun onStart() {
        super.onStart()
        val sheet=dialog?.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet) ?: return
        sheet.layoutParams=sheet.layoutParams.apply { height=(resources.displayMetrics.heightPixels*.88f).toInt() }
        com.google.android.material.bottomsheet.BottomSheetBehavior.from(sheet).apply {
            skipCollapsed=true;state=com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
        }
    }
    private fun label(value: String, size: Float=14f, bold: Boolean=false, secondary: Boolean=false) =
        TextView(requireContext()).apply {
            text=value;textSize=size;setPadding(0,4.dp,0,4.dp)
            setTextColor(ContextCompat.getColor(context,if(secondary) R.color.text_secondary else R.color.text_primary))
            if (bold) setTypeface(typeface,android.graphics.Typeface.BOLD)
            layoutParams=LinearLayout.LayoutParams(-1,-2)
        }
    private fun render() {
        val root=view ?: return
        root.findViewById<TextView>(R.id.tvTituloDetalleVenta).text=detail.title
        root.findViewById<TextView>(R.id.saleDetailMetadata).text=listOfNotNull(
            detail.date?.let(::saleDate),detail.state?.replaceFirstChar(Char::uppercase)
        ).joinToString(" · ").ifBlank { "Fecha y estado no disponibles en este registro" }
        val list=root.findViewById<LinearLayout>(R.id.layoutDetallesVenta)
        list.removeAllViews()
        detail.customer?.let { list.addView(label("Cliente: $it")) }
        detail.seller?.let { list.addView(label("Vendedor: $it",secondary=true)) }
        detail.concept?.let { list.addView(label(it,16f,true)) }
        list.addView(label("Productos",16f,true))
        if(detail.details.isEmpty()) list.addView(label("Sin líneas de productos disponibles",secondary=true))
        detail.details.forEach { line ->
            val box=LinearLayout(requireContext()).apply {
                orientation=LinearLayout.VERTICAL;setPadding(12.dp,10.dp,12.dp,10.dp)
                addView(label(line.variante?.producto?.nombre ?: "Producto sin nombre registrado",16f,true))
                line.specifications().takeIf(String::isNotBlank)?.let { addView(label(it,secondary=true)) }
                addView(label(listOfNotNull(line.cantidad?.let { "Cantidad: $it" },
                    line.precio_unitario?.let { "Precio unitario: "+saleMoney(it) }).joinToString(" · ")
                    .ifBlank { "Cantidad y precio no disponibles" },secondary=true))
                addView(label("Subtotal: "+saleMoney(line.lineSubtotal()),bold=true))
            }
            list.addView(MaterialCardView(requireContext()).apply {
                radius=12.dp.toFloat();cardElevation=0f;strokeWidth=1.dp
                strokeColor=ContextCompat.getColor(context,R.color.outline)
                setCardBackgroundColor(ContextCompat.getColor(context,R.color.surface))
                layoutParams=LinearLayout.LayoutParams(-1,-2).apply { topMargin=8.dp }
                addView(box)
            })
        }
        (detail.subtotal ?: detail.productSubtotal)?.let { list.addView(label("Subtotal: "+saleMoney(it))) }
        detail.discount?.let { list.addView(label("Descuento: "+saleMoney(it))) }
        list.addView(label("Total de la venta",14f,secondary=true).apply { setPadding(0,20.dp,0,0) })
        list.addView(label(saleMoney(detail.total),28f,true).apply { id=R.id.saleDetailTotal })
        list.addView(label("Métodos de pago",16f,true))
        if (detail.payments.isEmpty()) list.addView(label("Detalle de pagos no disponible",secondary=true))
        detail.payments.forEach { list.addView(label(it.label())) }
    }
    private fun export(format: String) {
        val data=detail
        val name=businessName
        val ctx=requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val uri=withContext(Dispatchers.IO) {
                    if(format=="xlsx") {
                        val file=ExcelReportExporter.generateSaleDetailXlsx(ctx,name,data)
                        androidx.core.content.FileProvider.getUriForFile(ctx,"${ctx.packageName}.fileprovider",file)
                    } else if(format=="pdf") ReceiptImageGenerator.generatePdfUri(ctx,data.id?.toString() ?: "venta",data.receipt(name))
                    else ReceiptImageGenerator.generatePngUri(ctx,data.id?.toString() ?: "venta",data.receipt(name))
                }
                val intent=Intent(Intent.ACTION_SEND).apply {
                    type=when(format) {"xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";"pdf" -> "application/pdf";else -> "image/png"}
                    putExtra(Intent.EXTRA_STREAM,uri);clipData=android.content.ClipData.newRawUri("Comprobante",uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(intent,"Compartir "+data.title))
            } catch(e: Exception) {
                if(e is kotlinx.coroutines.CancellationException) throw e
                AppFeedback.makeText(context,"No se pudo exportar el comprobante. Inténtalo otra vez.",AppFeedback.LENGTH_LONG,AppFeedback.Kind.ERROR).show()
            }
        }
    }
}
