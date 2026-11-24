package com.example.dajho

import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder

fun Fragment.showSaleTypeDialog() {
    MaterialAlertDialogBuilder(requireContext()).setTitle("Registrar venta")
        .setItems(arrayOf("Productos del inventario","Venta libre o servicio")) {_,index ->
            if(index==0) (activity as? HomeActivity)?.replaceFragment(VentaFragment())
            else showForm("Venta libre",listOf(FormField("Concepto"),FormField("Monto",numeric=true))) {values ->
                require(values[0].isNotBlank() && values[0].length<=200) {"Escribe el concepto"}
                val amount=Money.amount(values[1]);require(amount.signum()>0) {"El monto debe ser positivo"}
                CobroBottomSheet(amount.toDouble(),emptyList()).apply {requireArguments().putString("free_concept",values[0])}
                    .show(parentFragmentManager,"CobroLibre")
            }
        }.show()
}
