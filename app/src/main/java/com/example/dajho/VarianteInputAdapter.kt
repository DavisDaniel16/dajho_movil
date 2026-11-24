package com.example.dajho

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.textfield.TextInputEditText

@kotlinx.serialization.Serializable
data class VarianteInputDto(
    val localId: String = java.util.UUID.randomUUID().toString(),
    var talla: String = "",
    var color: String = "",
    var sku: String = "",
    var precioCosto: String = "",
    var precioVenta: String = "",
    var precioMinimo: String = "",
    var stock: String = "",
    var stockMinimo: String = ""
)

class VarianteInputAdapter(
    private val listaVariantes: MutableList<VarianteInputDto>,
    private val getNombreProducto: () -> String = { "" },
    private val onCalculate: ((VarianteInputDto)->Unit)? = null,
    private val onDeleteClicked: (Int) -> Unit
) : RecyclerView.Adapter<VarianteInputAdapter.VarianteInputViewHolder>() {

    class VarianteInputViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        var bound: VarianteInputDto? = null
        val tvVarianteTitulo: TextView = view.findViewById(R.id.tvVarianteTitulo)
        val ivEliminarVariante: ImageView = view.findViewById(R.id.ivEliminarVariante)
        val etTalla: TextInputEditText = view.findViewById(R.id.etTalla)
        val etColor: TextInputEditText = view.findViewById(R.id.etColor)
        val tilSku: com.google.android.material.textfield.TextInputLayout = view.findViewById(R.id.tilSku)
        val etSku: TextInputEditText = view.findViewById(R.id.etSku)
        val etPrecioCosto: TextInputEditText = view.findViewById(R.id.etPrecioCosto)
        val etPrecioVenta: TextInputEditText = view.findViewById(R.id.etPrecioVenta)
        val etPrecioMinimo: TextInputEditText = view.findViewById(R.id.etPrecioMinimo)
        val etStock: TextInputEditText = view.findViewById(R.id.etStock)
        val etStockMinimo: TextInputEditText = view.findViewById(R.id.etStockMinimo)
        init {
            etTalla.doAfterTextChanged {bound?.talla=it.toString()};etColor.doAfterTextChanged {bound?.color=it.toString()}
            etSku.doAfterTextChanged {bound?.sku=it.toString()};etPrecioCosto.doAfterTextChanged {bound?.precioCosto=it.toString()}
            etPrecioVenta.doAfterTextChanged {bound?.precioVenta=it.toString()};etPrecioMinimo.doAfterTextChanged {bound?.precioMinimo=it.toString()}
            etStock.doAfterTextChanged {bound?.stock=it.toString()};etStockMinimo.doAfterTextChanged {bound?.stockMinimo=it.toString()}
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VarianteInputViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_variante_form, parent, false)
        return VarianteInputViewHolder(view)
    }

    override fun onBindViewHolder(holder: VarianteInputViewHolder, position: Int) {
        val variante = listaVariantes[position]
        holder.bound=null
        holder.tvVarianteTitulo.text = "Variante #${position + 1}"

        holder.etTalla.setText(variante.talla)
        holder.etColor.setText(variante.color)
        holder.etSku.setText(variante.sku)
        holder.etPrecioCosto.setText(variante.precioCosto)
        holder.etPrecioVenta.setText(variante.precioVenta)
        holder.etPrecioMinimo.setText(variante.precioMinimo)
        holder.etStock.setText(variante.stock)
        holder.etStockMinimo.setText(variante.stockMinimo)

        holder.bound=variante
        (holder.etPrecioVenta.parent.parent as com.google.android.material.textfield.TextInputLayout).apply {
            endIconMode=com.google.android.material.textfield.TextInputLayout.END_ICON_CUSTOM
            setEndIconDrawable(R.drawable.ic_balance);endIconContentDescription="Calcular precio de venta"
            setEndIconOnClickListener {onCalculate?.invoke(variante)}
        }

        holder.tilSku.setEndIconOnClickListener {
            val nombre = getNombreProducto().trim()
            val talla = variante.talla.trim()
            val color = variante.color.trim()
            if (nombre.isEmpty() || talla.isEmpty() || color.isEmpty()) {
                holder.tilSku.error = "Completa nombre, talla y color para generar el SKU"
                return@setEndIconOnClickListener
            }
            holder.tilSku.error = null
            val generated = SkuGenerator.generate(nombre, talla, color)
            variante.sku = generated
            holder.etSku.setText(generated)
        }

        if (listaVariantes.size > 1) {
            holder.ivEliminarVariante.visibility = View.VISIBLE
            holder.ivEliminarVariante.setOnClickListener {
                holder.bindingAdapterPosition.takeIf {it!=RecyclerView.NO_POSITION}?.let(onDeleteClicked)
            }
        } else {
            holder.ivEliminarVariante.visibility = View.GONE
        }
    }

    override fun getItemCount(): Int = listaVariantes.size
}
