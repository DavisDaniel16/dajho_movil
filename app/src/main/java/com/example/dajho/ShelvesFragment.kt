package com.example.dajho

import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

class ShelvesFragment : Fragment() {
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private lateinit var loading: ProgressBar
    private lateinit var refresh: MaterialButton
    private lateinit var create: MaterialButton
    private var business = 0L
    private var owner = false
    private var variants = emptyList<VarianteDto>()
    private var store: ShelfStore? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val root = inflater.inflate(R.layout.fragment_shelves, container, false)
        root.findViewById<TextView>(R.id.spatialHeaderTitle).setText(R.string.spatial_shelves_title)
        root.findViewById<TextView>(R.id.spatialHeaderSubtitle).setText(R.string.spatial_shelves_subtitle)
        content = root.findViewById(R.id.shelfItems)
        status = root.findViewById(R.id.tvShelfStatus)
        loading = root.findViewById(R.id.shelvesLoading)
        refresh = root.findViewById(R.id.btnRefreshShelves)
        create = root.findViewById(R.id.btnNewShelf)
        return root
    }

    override fun onViewCreated(view: View, state: Bundle?) {
        refresh.setOnClickListener { load() }
        create.setOnClickListener { edit(null) }
        load()
    }

    private fun load() {
        viewLifecycleOwner.lifecycleScope.launch {
            loading.visibility = View.VISIBLE
            refresh.isEnabled = false
            create.isEnabled = false
            try {
                val membership = BusinessSession.current(requireContext()) ?: error("No hay negocio activo")
                business = requireNotNull(membership.negocio_id)
                owner = membership.rol.equals("propietario", true)
                store = ShelfStore(requireContext(), business)
                variants = CatalogRepository.load(business, context = requireContext())
                render()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                status.text = e.userMessage("cargar estanterías")
                refresh.setText(R.string.spatial_retry)
            } finally {
                loading.visibility = View.GONE
                refresh.isEnabled = true
                create.isEnabled = true
            }
        }
    }

    private fun render() {
        content.removeAllViews()
        status.setText(R.string.spatial_local_shelves)
        refresh.setText(R.string.spatial_refresh)
        create.visibility = if (owner) View.VISIBLE else View.GONE
        val shelves = store?.all().orEmpty()
        val inflater = LayoutInflater.from(content.context)
        if (shelves.isEmpty()) {
            val empty = inflater.inflate(R.layout.view_spatial_empty, content, false)
            empty.findViewById<TextView>(R.id.tvSpatialEmptyBody).setText(
                if (owner) R.string.spatial_empty_shelves_owner else R.string.spatial_empty_shelves_seller
            )
            content.addView(empty)
        }
        shelves.forEach { shelf ->
            val card = inflater.inflate(R.layout.item_shelf, content, false)
            card.findViewById<TextView>(R.id.tvShelfName).text = shelf.name
            card.findViewById<TextView>(R.id.tvShelfCount).text = resources.getQuantityString(
                R.plurals.spatial_variant_count, shelf.variantIds.size, shelf.variantIds.size
            )
            val assigned = variants.filter { it.id in shelf.variantIds }
            card.findViewById<TextView>(R.id.tvShelfVariants).text = assigned.joinToString("\n") { variant ->
                "${variant.producto?.nombre.orEmpty()} · ${variant.talla.orEmpty()} ${variant.color.orEmpty()} · stock ${variant.stock_actual ?: 0}"
            }.ifEmpty { getString(R.string.spatial_no_variants) }
            card.findViewById<MaterialButton>(R.id.btnShelfAr).setOnClickListener {
                (activity as? HomeActivity)?.replaceFragment(ShelfArFragment.newInstance(business, shelf.id))
            }
            card.findViewById<MaterialButton>(R.id.btnShelfMarker).setOnClickListener { showMarker(shelf) }
            card.findViewById<MaterialButton>(R.id.btnShelfOptions).apply {
                visibility = if (owner) View.VISIBLE else View.GONE
                contentDescription = getString(R.string.spatial_options, shelf.name)
                setOnClickListener { anchor ->
                    PopupMenu(content.context, anchor).apply {
                        menu.add(0, 1, 0, R.string.spatial_edit)
                        menu.add(0, 2, 1, R.string.spatial_delete)
                        setOnMenuItemClickListener { item ->
                            if (item.itemId == 1) edit(shelf)
                            else MaterialAlertDialogBuilder(content.context).setTitle(getString(R.string.spatial_delete))
                                .setMessage("Se elimina la asignación local. Los productos y el stock se conservan.")
                                .setNegativeButton(R.string.spatial_cancel, null).setPositiveButton(R.string.spatial_delete) { _, _ ->
                                    mutate { store!!.remove(shelf.id) }
                                }.show()
                            true
                        }
                        show()
                    }
                }
            }
            content.addView(card)
        }
    }

    private fun showMarker(shelf: Shelf) {
        val marker = ShelfMarker.bitmap(shelf.id)
        val image = ImageView(content.context).apply {
            setImageBitmap(marker)
            adjustViewBounds = true
            contentDescription = getString(R.string.spatial_marker) + ": " + shelf.name
            val padding = (16 * resources.displayMetrics.density).toInt()
            setPadding(padding, padding, padding, padding)
        }
        MaterialAlertDialogBuilder(content.context).setTitle(shelf.name).setView(image)
            .setMessage(getString(R.string.spatial_marker_hint))
            .setPositiveButton(R.string.spatial_print_marker) { _, _ -> ShelfMarker.print(requireActivity(), shelf) }
            .setNegativeButton(R.string.spatial_close, null)
            .setOnDismissListener { image.setImageDrawable(null); marker.recycle() }.show()
    }

    private fun edit(shelf: Shelf?) {
        if (variants.isEmpty()) {
            status.text = "Registra productos o actualiza el catálogo antes de asignarlos."
            return
        }
        val field = LayoutInflater.from(content.context).inflate(
            R.layout.view_spatial_shelf_name, content, false
        ) as TextInputLayout
        val name = field.findViewById<TextInputEditText>(R.id.etShelfName)
        name.setText(shelf?.name.orEmpty())
        MaterialAlertDialogBuilder(content.context).setTitle(R.string.spatial_shelf_name).setView(field)
            .setNegativeButton(R.string.spatial_cancel, null).setPositiveButton(R.string.spatial_select_variants) { _, _ ->
                if (name.text.toString().isBlank()) { status.text = "Ingresa un nombre"; return@setPositiveButton }
                val available = variants.filter { (it.id ?: 0) > 0 }
                val checked = BooleanArray(available.size) { available[it].id in shelf?.variantIds.orEmpty() }
                MaterialAlertDialogBuilder(content.context).setTitle("Variantes de " + name.text)
                    .setMultiChoiceItems(available.map { "${it.producto?.nombre} · ${it.sku} · ${it.talla.orEmpty()} ${it.color.orEmpty()}" }.toTypedArray(), checked) { _, index, selected ->
                        checked[index] = selected
                    }.setNegativeButton(R.string.spatial_cancel, null).setPositiveButton("Guardar") { _, _ ->
                        mutate {
                            val ids = available.filterIndexed { index, _ -> checked[index] }.mapNotNull { it.id }.distinct()
                            store!!.save(Shelf(shelf?.id ?: UUID.randomUUID().toString(), name.text.toString().trim(), ids))
                        }
                    }.show()
            }.show()
    }

    private fun mutate(action: () -> Unit) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                require(BusinessSession.current(requireContext())?.let { it.negocio_id == business && it.rol.equals("propietario", true) } == true) {
                    "Solo el propietario de este negocio puede cambiar estanterías"
                }
                action()
                render()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                status.text = e.userMessage("guardar estanterías")
            }
        }
    }
}
