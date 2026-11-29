package com.example.dajho

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch

class ConfiguracionTallasFragment : Fragment() {

    private lateinit var btnTypeRopa: MaterialButton
    private lateinit var btnTypeCalzado: MaterialButton
    private lateinit var tvCountActivas: TextView
    private lateinit var tvCountInactivas: TextView
    private lateinit var btnActivarTodas: MaterialButton
    private lateinit var btnDesactivarTodas: MaterialButton
    private lateinit var etNuevaTallaConfig: TextInputEditText
    private lateinit var btnAgregarTallaConfig: MaterialButton
    private lateinit var chipGroupTallasCatalog: ChipGroup

    private var isCalzadoType = false
    private var isOwner = true
    private var currentNegocioId: Long? = null
    private var currentOwnerId: String = ""

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_configuracion_tallas, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        btnTypeRopa = view.findViewById(R.id.btnTypeRopa)
        btnTypeCalzado = view.findViewById(R.id.btnTypeCalzado)
        tvCountActivas = view.findViewById(R.id.tvCountActivas)
        tvCountInactivas = view.findViewById(R.id.tvCountInactivas)
        btnActivarTodas = view.findViewById(R.id.btnActivarTodas)
        btnDesactivarTodas = view.findViewById(R.id.btnDesactivarTodas)
        etNuevaTallaConfig = view.findViewById(R.id.etNuevaTallaConfig)
        btnAgregarTallaConfig = view.findViewById(R.id.btnAgregarTallaConfig)
        chipGroupTallasCatalog = view.findViewById(R.id.chipGroupTallasCatalog)

        btnTypeRopa.setOnClickListener {
            isCalzadoType = false
            updateTypeToggleUI()
            cargarTallas()
        }

        btnTypeCalzado.setOnClickListener {
            isCalzadoType = true
            updateTypeToggleUI()
            cargarTallas()
        }

        btnAgregarTallaConfig.setOnClickListener {
            val input = etNuevaTallaConfig.text.toString().trim()
            if (input.isBlank()) {
                AppFeedback.makeText(requireContext(), "Escribe el nombre de la talla", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                return@setOnClickListener
            }

            val tipoStr = if (isCalzadoType) "calzado" else "ropa"
            val negocioId = currentNegocioId
            if (negocioId != null) {
                val ok = SizeCatalogRepository.addSize(requireContext(), negocioId, tipoStr, input, currentOwnerId)
                if (ok) {
                    etNuevaTallaConfig.text?.clear()
                    AppFeedback.makeText(requireContext(), "Talla '$input' agregada al catálogo", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.SUCCESS).show()
                    cargarTallas()
                } else {
                    AppFeedback.makeText(requireContext(), "La talla '$input' es inválida o contiene símbolos no permitidos", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                }
            }
        }

        btnActivarTodas.setOnClickListener {
            val negocioId = currentNegocioId ?: return@setOnClickListener
            if (!isOwner) return@setOnClickListener
            val tipoStr = if (isCalzadoType) "calzado" else "ropa"
            SizeCatalogRepository.setAllActive(requireContext(), negocioId, tipoStr, true, currentOwnerId)
            AppFeedback.makeText(requireContext(), "Todas las tallas de $tipoStr fueron activadas", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.SUCCESS).show()
            cargarTallas()
        }

        btnDesactivarTodas.setOnClickListener {
            val negocioId = currentNegocioId ?: return@setOnClickListener
            if (!isOwner) return@setOnClickListener
            val tipoStr = if (isCalzadoType) "calzado" else "ropa"
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Desactivar todas las tallas")
                .setMessage("¿Estás seguro de que deseas desactivar todas las tallas de $tipoStr?")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Desactivar") { _, _ ->
                    SizeCatalogRepository.setAllActive(requireContext(), negocioId, tipoStr, false, currentOwnerId)
                    AppFeedback.makeText(requireContext(), "Todas las tallas de $tipoStr fueron desactivadas", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.SUCCESS).show()
                    cargarTallas()
                }.show()
        }

        inicializarDatos()
    }

    private fun inicializarDatos() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val session = BusinessSession.current(requireContext())
                val negocioId = session?.negocio_id ?: BusinessSession.selectedId
                currentNegocioId = negocioId
                isOwner = session?.rol == "propietario"
                currentOwnerId = session?.usuario_id ?: BusinessSession.localUserId.orEmpty()

                btnAgregarTallaConfig.isEnabled = isOwner
                etNuevaTallaConfig.isEnabled = isOwner
                btnActivarTodas.isEnabled = isOwner
                btnDesactivarTodas.isEnabled = isOwner

                updateTypeToggleUI()
                cargarTallas()

                if (negocioId != null) {
                    SizeCatalogRepository.refreshRemote(requireContext(), negocioId)
                    cargarTallas()
                }
            } catch (_: Exception) {}
        }
    }

    private fun updateTypeToggleUI() {
        val primaryBg = ContextCompat.getColorStateList(requireContext(), R.color.primary)
        val primaryFg = ContextCompat.getColor(requireContext(), R.color.on_primary)
        val outlineBg = ContextCompat.getColorStateList(requireContext(), R.color.surface)
        val outlineFg = ContextCompat.getColor(requireContext(), R.color.on_surface)

        if (isCalzadoType) {
            btnTypeCalzado.backgroundTintList = primaryBg
            btnTypeCalzado.setTextColor(primaryFg)
            btnTypeCalzado.strokeWidth = 0

            btnTypeRopa.backgroundTintList = outlineBg
            btnTypeRopa.setTextColor(outlineFg)
            btnTypeRopa.strokeColor = ContextCompat.getColorStateList(requireContext(), R.color.outline)
            btnTypeRopa.strokeWidth = (1 * resources.displayMetrics.density).toInt()
        } else {
            btnTypeRopa.backgroundTintList = primaryBg
            btnTypeRopa.setTextColor(primaryFg)
            btnTypeRopa.strokeWidth = 0

            btnTypeCalzado.backgroundTintList = outlineBg
            btnTypeCalzado.setTextColor(outlineFg)
            btnTypeCalzado.strokeColor = ContextCompat.getColorStateList(requireContext(), R.color.outline)
            btnTypeCalzado.strokeWidth = (1 * resources.displayMetrics.density).toInt()
        }
    }

    private fun cargarTallas() {
        val negocioId = currentNegocioId ?: return
        val allSizes = SizeCatalogRepository.loadSizes(requireContext(), negocioId)
        val tipoFiltro = if (isCalzadoType) "calzado" else "ropa"

        val filtered = allSizes.filter { it.tipo.equals(tipoFiltro, ignoreCase = true) }
            .sortedWith(SizeCatalogRepository.sizeComparator)

        val activas = filtered.count { it.activo }
        val inactivas = filtered.count { !it.activo }

        tvCountActivas.text = activas.toString()
        tvCountInactivas.text = inactivas.toString()

        renderChipsGrid(filtered)
    }

    private fun renderChipsGrid(items: List<TallaConfigItem>) {
        chipGroupTallasCatalog.removeAllViews()

        val activeBg = ContextCompat.getColorStateList(requireContext(), R.color.primary_container)
        val activeFg = ContextCompat.getColor(requireContext(), R.color.on_primary_container)
        val activeStroke = ContextCompat.getColor(requireContext(), R.color.primary)

        val inactiveBg = ContextCompat.getColorStateList(requireContext(), R.color.surface_variant)
        val inactiveFg = ContextCompat.getColor(requireContext(), R.color.on_surface_variant)
        val inactiveStroke = ContextCompat.getColor(requireContext(), R.color.outline)

        for (item in items) {
            val chip = Chip(requireContext()).apply {
                text = item.nombre
                isCheckable = true
                isChecked = item.activo
                isEnabled = isOwner

                fun applyChipStyle(active: Boolean) {
                    if (active) {
                        chipBackgroundColor = activeBg
                        setTextColor(activeFg)
                        chipStrokeColor = android.content.res.ColorStateList.valueOf(activeStroke)
                        chipStrokeWidth = 2 * resources.displayMetrics.density
                        isCheckedIconVisible = true
                    } else {
                        chipBackgroundColor = inactiveBg
                        setTextColor(inactiveFg)
                        chipStrokeColor = android.content.res.ColorStateList.valueOf(inactiveStroke)
                        chipStrokeWidth = 1 * resources.displayMetrics.density
                        isCheckedIconVisible = false
                    }
                }

                applyChipStyle(isChecked)

                setOnCheckedChangeListener { _, isChecked ->
                    val negocioId = currentNegocioId
                    if (negocioId != null && isOwner) {
                        SizeCatalogRepository.toggleSizeActive(requireContext(), negocioId, item.id, isChecked, currentOwnerId)
                        applyChipStyle(isChecked)
                        cargarTallas()
                    }
                }
            }
            chipGroupTallasCatalog.addView(chip)
        }
    }
}
