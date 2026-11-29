package com.example.dajho

import android.app.Dialog
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import java.util.Locale
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString

class VentaExitosaBottomSheet : BottomSheetDialogFragment() {

    private val receiptData: ReceiptImageGenerator.ReceiptData
        get() = ScreenArgs.json.decodeFromString(requireArguments().getString("receipt")!!)

    companion object {
        fun create(data: ReceiptImageGenerator.ReceiptData): VentaExitosaBottomSheet {
            val sheet = VentaExitosaBottomSheet()
            sheet.arguments = Bundle().apply { putString("receipt", ScreenArgs.json.encodeToString(data)) }
            return sheet
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return fixedRetailFooter(inflater.inflate(R.layout.bottom_sheet_venta_exitosa, container, false), R.id.btnShareWhatsApp)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val data = receiptData

        view.findViewById<TextView>(R.id.tvSaleTotal)?.text = "$${String.format(Locale.US, "%.2f", data.total)}"
        view.findViewById<TextView>(R.id.tvSaleReference)?.text = "Comprobante N° ${data.referenceId} · ${data.branchName}"

        val paymentText = if (data.isCreditSale) {
            "Pago a Crédito · Saldo pendiente: $${String.format(Locale.US, "%.2f", data.changeOrBalance ?: 0.0)}"
        } else {
            val rec = data.amountPaid?.let { " · Recibido: $${String.format(Locale.US, "%.2f", it)}" }.orEmpty()
            val chg = data.changeOrBalance?.let { " (Cambio: $${String.format(Locale.US, "%.2f", it)})" }.orEmpty()
            "Pago: ${data.paymentMethod}$rec$chg"
        }
        view.findViewById<TextView>(R.id.tvPaymentMethodInfo)?.text = paymentText

        val itemsSummary = data.items.joinToString("\n") { item ->
            val pName = item.variante.producto?.nombre ?: "Producto"
            val talla = item.variante.talla?.takeIf { it.isNotBlank() } ?: "Única"
            val color = item.variante.color?.takeIf { it.isNotBlank() } ?: "Estándar"
            val subtotalVal = (item.variante.precio_venta ?: 0.0) * item.cantidad
            "• ${item.cantidad}x $pName ($talla / $color) · $${String.format(Locale.US, "%.2f", subtotalVal)}"
        }
        view.findViewById<TextView>(R.id.tvItemsSummary)?.text = itemsSummary.ifBlank { data.freeConcept ?: "Venta" } +
            (if (data.discount > 0) "\nDescuento: $" + String.format(Locale.US, "%.2f", data.discount) else "") +
            "\nGuardada en este dispositivo. Sincronización automática."

        view.findViewById<MaterialButton>(R.id.btnShareWhatsApp)?.setOnClickListener {
            shareReceipt(data, whatsapp = true)
        }
        view.findViewById<MaterialButton>(R.id.btnShareImage)?.setOnClickListener {
            shareReceipt(data)
        }

        view.findViewById<MaterialButton>(R.id.btnPrintThermal)?.setOnClickListener {
            ReceiptPrinter.print(requireActivity(), "Venta ${data.referenceId}", ReceiptImageGenerator.text(data).lineSequence().flatMap { it.chunked(40).asSequence() }.joinToString("\n"), isThermal58mm = true)
        }
        view.findViewById<MaterialButton>(R.id.btnSharePdf)?.setOnClickListener {
            shareReceipt(data, pdf = true)
        }

        // New Sale
        view.findViewById<MaterialButton>(R.id.btnNuevaVenta)?.setOnClickListener {
            dismiss()
        }

        // Return Home
        view.findViewById<MaterialButton>(R.id.btnVolverInicio)?.setOnClickListener {
            dismiss()
            (activity as? HomeActivity)?.replaceFragment(HomeFragment())
        }
    }

    private fun shareReceipt(data: ReceiptImageGenerator.ReceiptData, pdf: Boolean = false, whatsapp: Boolean = false) {
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val uri = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    if (pdf) ReceiptImageGenerator.generatePdfUri(appContext, data)
                    else ReceiptImageGenerator.generatePngUri(appContext, data)
                }
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = if (pdf) "application/pdf" else "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, "Comprobante de ${data.businessName} · ${data.referenceId}")
                    clipData = android.content.ClipData.newRawUri("Comprobante", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    if (whatsapp) setPackage("com.whatsapp")
                }
                try { startActivity(if (whatsapp) intent else Intent.createChooser(intent, "Compartir comprobante")) }
                catch (_: android.content.ActivityNotFoundException) {
                    startActivity(Intent.createChooser(intent.apply { setPackage(null) }, "Compartir comprobante"))
                }
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                AppFeedback.makeText(context, "No se pudo compartir el comprobante. Inténtalo otra vez.", AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
            }
        }
    }

    override fun onCreateDialog(state: Bundle?): Dialog = (super.onCreateDialog(state) as BottomSheetDialog).also { expandRetailDialog(it) }
}
