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
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_ITEM = 1
    }

    class HeaderViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvSectionTitle: TextView = view.findViewById(R.id.tvSectionTitle)
    }

    class ItemViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val card: MaterialCardView = view.findViewById(R.id.cardModulo)
        val iconContainer: MaterialCardView = view.findViewById(R.id.cardIconContainer)
        val ivIcon: ImageView = view.findViewById(R.id.ivIconoModulo)
        val tvTitle: TextView = view.findViewById(R.id.tvTituloModulo)
        val tvDesc: TextView = view.findViewById(R.id.tvDescripcionModulo)
    }

    override fun getItemViewType(position: Int): Int {
        return if (items[position].isHeader) TYPE_HEADER else TYPE_ITEM
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return if (viewType == TYPE_HEADER) {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_modulo_seccion, parent, false)
            HeaderViewHolder(view)
        } else {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_modulo_gestion, parent, false)
            ItemViewHolder(view)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = items[position]
        if (holder is HeaderViewHolder) {
            holder.tvSectionTitle.text = item.title
        } else if (holder is ItemViewHolder) {
            holder.tvTitle.text = item.title
            holder.tvDesc.text = item.description
            holder.ivIcon.setImageResource(item.iconRes)
            try {
                holder.iconContainer.setCardBackgroundColor(
                    androidx.core.content.ContextCompat.getColor(holder.itemView.context, R.color.surface_variant)
                )
            } catch (_: Exception) {}

            holder.card.setOnClickListener { onItemClick(item) }
        }
    }

    override fun getItemCount(): Int = items.size

    fun updateList(newList: List<ModuloGestionItem>) {
        items = newList
        notifyDataSetChanged()
    }
}
