package com.example.dajho

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView

class ProductoGrupoAdapter(
    private var listaGrupos: List<ProductoGrupoItem> = emptyList(),
    var isGridView: Boolean = false,
    private val onItemClick: (ProductoGrupoItem) -> Unit = {}
) : RecyclerView.Adapter<ProductoGrupoAdapter.ViewHolder>() {

    companion object {
        const val VIEW_TYPE_LIST = 0
        const val VIEW_TYPE_GRID = 1
    }

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivPhoto: ImageView = view.findViewById(R.id.ivProductPhoto)
        val ivIcon: ImageView = view.findViewById(R.id.ivProductIcon)
        val tvNombre: TextView = view.findViewById(R.id.tvNombreProducto)
        val tvMarcaInfo: TextView = view.findViewById(R.id.tvMarcaInfo)
        val tvVariantesResumen: TextView = view.findViewById(R.id.tvVariantesResumen)
        val tvTotalStock: TextView = view.findViewById(R.id.tvTotalStock)
        val tvPrecioRango: TextView = view.findViewById(R.id.tvPrecioRango)
        val tvBadge: TextView = view.findViewById(R.id.tvStockStatusBadge)
    }

    override fun getItemViewType(position: Int): Int {
        return if (isGridView) VIEW_TYPE_GRID else VIEW_TYPE_LIST
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val layoutRes = if (viewType == VIEW_TYPE_GRID) {
            R.layout.item_producto_grupo_grid
        } else {
            R.layout.item_producto_grupo_lista
        }
        val view = LayoutInflater.from(parent.context).inflate(layoutRes, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val grupo = listaGrupos[position]

        holder.tvNombre.text = grupo.nombre

        val marcaStr = grupo.marca?.takeIf { it.isNotBlank() }
        holder.tvMarcaInfo.text = if (marcaStr != null) "Marca: $marcaStr" else "Sin marca"

        val tallasCount = grupo.tallasCount
        val coloresCount = grupo.coloresCount
        val varsCount = grupo.variantesCount

        val tallasStr = if (tallasCount == 1) "1 talla" else "$tallasCount tallas"
        val coloresStr = when (coloresCount) {
            0 -> "sin color"
            1 -> "1 color"
            else -> "$coloresCount colores"
        }
        val varsStr = if (varsCount == 1) "1 variante" else "$varsCount variantes"

        holder.tvVariantesResumen.text = if (isGridView) {
            "$tallasStr · $coloresStr"
        } else {
            "$tallasStr · $coloresStr ($varsStr)"
        }

        val totalStock = grupo.totalStock
        holder.tvTotalStock.text = if (isGridView) "Stock: $totalStock uds." else "Stock total: $totalStock uds."
        holder.tvPrecioRango.text = grupo.precioDisplay

        // Photo or 2D Vector Icon
        val photoUrl = grupo.fotoUrl
        if (!photoUrl.isNullOrBlank()) {
            holder.ivPhoto.visibility = View.VISIBLE
            holder.ivIcon.visibility = View.GONE
            BusinessSession.selectedId?.let { ProductImageLoader.load(holder.ivPhoto, it, photoUrl) }
        } else {
            holder.ivPhoto.visibility = View.GONE
            holder.ivIcon.visibility = View.VISIBLE
            val iconRes = if (ClothingFootwearHelper.isFootwear(grupo.categoriaNombre, grupo.nombre, grupo.variantes)) {
                R.drawable.ic_footwear
            } else {
                R.drawable.ic_apparel
            }
            holder.ivIcon.setImageResource(iconRes)
        }

        // Stock Badge Status (Disponible / Stock Bajo / Agotado)
        val ctx = holder.itemView.context
        when (grupo.stockStatus) {
            RetailStockStatus.OUT -> {
                holder.tvBadge.text = "Agotado"
                holder.tvBadge.setBackgroundColor(ContextCompat.getColor(ctx, R.color.feedback_error_bg))
                holder.tvBadge.setTextColor(ContextCompat.getColor(ctx, R.color.feedback_error_fg))
            }
            RetailStockStatus.LOW -> {
                holder.tvBadge.text = "Stock Bajo"
                holder.tvBadge.setBackgroundColor(ContextCompat.getColor(ctx, R.color.feedback_pending_bg))
                holder.tvBadge.setTextColor(ContextCompat.getColor(ctx, R.color.feedback_pending_fg))
            }
            else -> {
                holder.tvBadge.text = "Disponible"
                holder.tvBadge.setBackgroundColor(ContextCompat.getColor(ctx, R.color.feedback_success_bg))
                holder.tvBadge.setTextColor(ContextCompat.getColor(ctx, R.color.feedback_success_fg))
            }
        }

        holder.itemView.setOnClickListener { onItemClick(grupo) }
    }

    override fun getItemCount(): Int = listaGrupos.size

    fun updateList(newList: List<ProductoGrupoItem>, newIsGridView: Boolean = isGridView) {
        listaGrupos = newList
        isGridView = newIsGridView
        notifyDataSetChanged()
    }
}
