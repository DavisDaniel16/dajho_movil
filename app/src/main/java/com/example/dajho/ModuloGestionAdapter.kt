package com.example.dajho

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView

class ModuloGestionAdapter(
    private var items: List<ModuloGestionItem>,
    private val onItemClick: (ModuloGestionItem) -> Unit
) : RecyclerView.Adapter<ModuloGestionAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val card: MaterialCardView = view.findViewById(R.id.cardModulo)
        val iconContainer: MaterialCardView = view.findViewById(R.id.cardIconContainer)
        val ivIcon: ImageView = view.findViewById(R.id.ivIconoModulo)
        val tvTitle: TextView = view.findViewById(R.id.tvTituloModulo)
        val tvDesc: TextView = view.findViewById(R.id.tvDescripcionModulo)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_modulo_gestion, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.tvTitle.text = item.title
        holder.tvDesc.text = item.description
        holder.ivIcon.setImageResource(item.iconRes)
        try {
            holder.iconContainer.setCardBackgroundColor(
                androidx.core.content.ContextCompat.getColor(holder.itemView.context, R.color.sale_product_bg)
            )
        } catch (_: Exception) {}

        holder.card.setOnClickListener { onItemClick(item) }
    }

    override fun getItemCount(): Int = items.size

    fun updateList(newList: List<ModuloGestionItem>) {
        items = newList
        notifyDataSetChanged()
    }
}
