package com.example.dajho

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.materialswitch.MaterialSwitch

class TallaConfigAdapter(
    private var items: List<TallaConfigItem> = emptyList(),
    private val isOwner: Boolean = true,
    private val onToggleActive: (TallaConfigItem, Boolean) -> Unit = { _, _ -> }
) : RecyclerView.Adapter<TallaConfigAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvNombre: TextView = view.findViewById(R.id.tvNombreTalla)
        val tvBadge: TextView = view.findViewById(R.id.tvTipoTallaBadge)
        val switchActiva: MaterialSwitch = view.findViewById(R.id.switchTallaActiva)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_talla_config, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.tvNombre.text = item.nombre
        val isCalzado = item.tipo.equals("calzado", ignoreCase = true)
        holder.tvBadge.text = if (isCalzado) "Calzado" else "Ropa"

        val ctx = holder.itemView.context
        if (isCalzado) {
            holder.tvBadge.setTextColor(ContextCompat.getColor(ctx, R.color.info))
        } else {
            holder.tvBadge.setTextColor(ContextCompat.getColor(ctx, R.color.primary))
        }

        holder.switchActiva.setOnCheckedChangeListener(null)
        holder.switchActiva.isChecked = item.activo
        holder.switchActiva.isEnabled = isOwner

        holder.switchActiva.setOnCheckedChangeListener { _, isChecked ->
            onToggleActive(item, isChecked)
        }
    }

    override fun getItemCount(): Int = items.size

    fun updateList(newList: List<TallaConfigItem>) {
        items = newList
        notifyDataSetChanged()
    }
}
