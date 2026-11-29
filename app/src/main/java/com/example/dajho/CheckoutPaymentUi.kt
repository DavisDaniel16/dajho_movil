package com.example.dajho

import android.content.res.ColorStateList
import android.view.View
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton

/** Presentation only: persisted payment codes and financial validation stay in PaymentDraft. */
internal class CheckoutPaymentUi(private val root:View) {
    private val buttons=listOf(
        "Efectivo" to root.findViewById<MaterialButton>(R.id.btnEfectivo),
        "Transferencia" to root.findViewById<MaterialButton>(R.id.btnTransferencia),
        "Fiado" to root.findViewById<MaterialButton>(R.id.btnFiado),
        "Mixto" to root.findViewById<MaterialButton>(R.id.btnPagoCombinado)
    )

    fun show(method:String) {
        val selected=when(method) {
            "QR","Transferencia / QR" -> "Transferencia"
            else -> method
        }
        buttons.forEach { (name,button) ->
            val checked=name==selected
            button.isCheckable=true
            button.isChecked=checked
            button.isSelected=checked
            val foreground=ContextCompat.getColor(root.context,if(checked) R.color.on_primary else R.color.text_primary)
            button.backgroundTintList=ColorStateList.valueOf(ContextCompat.getColor(root.context,
                if(checked) R.color.primary else R.color.surface_variant))
            button.setTextColor(foreground)
            button.iconTint=ColorStateList.valueOf(foreground)
            button.strokeColor=ColorStateList.valueOf(ContextCompat.getColor(root.context,
                if(checked) R.color.primary else R.color.outline))
            button.contentDescription=button.text.toString()+if(checked) ", seleccionado" else ""
        }
        root.findViewById<View>(R.id.layoutEfectivo).visibility=if(selected=="Efectivo") View.VISIBLE else View.GONE
        root.findViewById<View>(R.id.layoutReferencia).visibility=if(selected=="Transferencia") View.VISIBLE else View.GONE
        root.findViewById<View>(R.id.layoutFiado).visibility=if(selected=="Fiado") View.VISIBLE else View.GONE
        root.findViewById<View>(R.id.layoutPagoCombinado).visibility=if(selected=="Mixto") View.VISIBLE else View.GONE
    }

    fun customer(name:String?,required:Boolean) {
        root.findViewById<MaterialButton>(R.id.btnSeleccionarCliente).apply {
            text=if(name!=null) "Cliente: $name" else if(required) "Seleccionar cliente (obligatorio)" else "Seleccionar cliente (opcional)"
            contentDescription=if(required) "Cliente obligatorio para fiado. $text" else text
        }
    }

    companion object {
        fun paymentLabel(method:String)=when(method) {
            "efectivo" -> "Efectivo"
            "transferencia" -> "Transferencia"
            "qr" -> "Transferencia (QR)"
            "fiado" -> "Fiado"
            else -> method
        }
    }
}
