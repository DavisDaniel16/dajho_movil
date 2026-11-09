package com.example.dajho

import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

class ShelvesFragment : Fragment() {
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private var business = 0L
    private var owner = false
    private var variants = emptyList<VarianteDto>()
    private var store: ShelfStore? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        content = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        return ScrollView(requireContext()).apply { addView(content) }
    }

    override fun onViewCreated(view: View, state: Bundle?) { load() }

    private fun load() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val membership = BusinessSession.current(requireContext()) ?: error("No hay negocio activo")
                business = requireNotNull(membership.negocio_id)
                owner = membership.rol.equals("propietario", true)
                store = ShelfStore(requireContext(), business)
                variants = CatalogRepository.load(business, context = requireContext())
                render()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                content.removeAllViews()
                content.addView(TextView(requireContext()).apply { text = e.userMessage("cargar estanterías") })
                button("Reintentar", ::load)
            }
        }
    }

    private fun render() {
        content.removeAllViews()
        content.addView(TextView(requireContext()).apply { text = "Estanterías"; textSize = 24f })
        status = TextView(requireContext()).apply {
            text = "Asigna variantes y coloca su marcador impreso. Las asignaciones se guardan solo en este dispositivo. El stock corresponde a la última consulta y puede estar pendiente de sincronizar."
        }
        content.addView(status)
        button("Actualizar catálogo", ::load)
        if (owner) button("Nueva estantería") { edit(null) }
        val shelves = store?.all().orEmpty()
        if (shelves.isEmpty()) content.addView(TextView(requireContext()).apply {
            text = if (owner) "Crea una estantería para comenzar." else "El propietario debe configurar las estanterías en este dispositivo."
        })
        shelves.forEach { shelf ->
            content.addView(TextView(requireContext()).apply {
                text = "\n" + shelf.name; textSize = 20f
            })
            val assigned = variants.filter { it.id in shelf.variantIds }
            content.addView(TextView(requireContext()).apply {
                text = assigned.joinToString("\n") { variant ->
                    "${variant.producto?.nombre.orEmpty()} · ${variant.talla.orEmpty()} ${variant.color.orEmpty()} · stock ${variant.stock_actual ?: 0}"
                }.ifEmpty { "Las variantes asignadas no están disponibles en el catálogo local." }
            })
            button("Ver en realidad aumentada") {
                (activity as? HomeActivity)?.replaceFragment(ShelfArFragment.newInstance(business, shelf.id))
            }
            button("Ver marcador") {
                val image = ImageView(requireContext()).apply {
                    setImageBitmap(ShelfMarker.bitmap(shelf.id))
                    adjustViewBounds = true
                    contentDescription = "Marcador de " + shelf.name
                }
                MaterialAlertDialogBuilder(requireContext()).setTitle(shelf.name).setView(image)
                    .setMessage("Imprime al 100 % y coloca la imagen de 15 × 15 cm en esta estantería.")
                    .setPositiveButton("Imprimir PDF") { _, _ -> ShelfMarker.print(requireActivity(), shelf) }
                    .setNegativeButton("Cerrar", null).show()
            }
            if (owner) {
                button("Cambiar variantes") { edit(shelf) }
                button("Eliminar estantería") {
                    MaterialAlertDialogBuilder(requireContext()).setTitle("Eliminar " + shelf.name)
                        .setMessage("Se elimina la asignación local. Los productos y el stock se conservan.")
                        .setNegativeButton("Cancelar", null).setPositiveButton("Eliminar") { _, _ ->
                            mutate { store!!.remove(shelf.id) }
                        }.show()
                }
            }
        }
    }

    private fun edit(shelf: Shelf?) {
        if (variants.isEmpty()) {
            status.text = "Registra productos o actualiza el catálogo antes de asignarlos."
            return
        }
        val name = EditText(requireContext()).apply {
            hint = "Ejemplo: Calzado / Estantería A"
            setText(shelf?.name.orEmpty())
            filters = arrayOf(android.text.InputFilter.LengthFilter(60))
        }
        MaterialAlertDialogBuilder(requireContext()).setTitle("Nombre de la estantería").setView(name)
            .setNegativeButton("Cancelar", null).setPositiveButton("Elegir variantes") { _, _ ->
                if (name.text.toString().isBlank()) { status.text = "Ingresa un nombre"; return@setPositiveButton }
                val available = variants.filter { (it.id ?: 0) > 0 }
                val checked = BooleanArray(available.size) { available[it].id in shelf?.variantIds.orEmpty() }
                MaterialAlertDialogBuilder(requireContext()).setTitle("Variantes de " + name.text)
                    .setMultiChoiceItems(available.map { "${it.producto?.nombre} · ${it.sku} · ${it.talla.orEmpty()} ${it.color.orEmpty()}" }.toTypedArray(), checked) { _, index, selected ->
                        checked[index] = selected
                    }.setNegativeButton("Cancelar", null).setPositiveButton("Guardar") { _, _ ->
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

    private fun button(label: String, action: () -> Unit) {
        content.addView(MaterialButton(requireContext()).apply { text = label; setOnClickListener { action() } })
    }
}
