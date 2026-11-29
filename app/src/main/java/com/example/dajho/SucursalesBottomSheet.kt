package com.example.dajho

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*

class SucursalesBottomSheet() : BottomSheetDialogFragment() {
    constructor(negocioId: Long, esPropietario: Boolean) : this() {
        arguments = Bundle().apply {
            putLong("negocio_id", negocioId)
            putBoolean("es_propietario", esPropietario)
        }
    }

    private val negocioId: Long get() = requireArguments().getLong("negocio_id")
    private val esPropietario: Boolean get() = requireArguments().getBoolean("es_propietario")
    private var sucursales = mutableListOf<JsonObject>()
    private var empleados = mutableListOf<EmpleadoDto>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.bottom_sheet_detalle_compra, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        view.findViewById<TextView>(R.id.tvTituloDetalleCompra).text = "Sucursales del negocio"
        view.findViewById<TextView>(R.id.tvProveedorCompra).text = "Consulta detalles, sucursal activa y empleados asignados."
        view.findViewById<TextView>(R.id.tvFechaCompra).visibility = View.GONE

        parentFragmentManager.setFragmentResultListener(HomeActivity.RESULTADO_CONEXION,viewLifecycleOwner) {_,_ ->cargarDatos()}
        cargarDatos()
    }

    private fun cargarDatos() {
        val view = view ?: return
        val container = view.findViewById<LinearLayout>(R.id.layoutDetallesCompra) ?: return
        container.removeAllViews()

        val btnAgregar = MaterialButton(requireContext()).apply {
            text = "+ Nueva Sucursal"
            setIconResource(R.drawable.ic_plus)
            visibility = if (esPropietario) View.VISIBLE else View.GONE
            setOnClickListener { showFormSucursal(null) }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 16) }
        }
        container.addView(btnAgregar)

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val db = DajhoDatabase.getInstance(requireContext())
                val cachedSuc = db.getGestionItems(negocioId, "sucursal")
                sucursales = cachedSuc?.let { ScreenArgs.json.parseToJsonElement(it).jsonArray.map { row -> row.jsonObject }.toMutableList() } ?: mutableListOf()

                val cachedEmp = db.getGestionItems(negocioId, "empleado")
                empleados = cachedEmp?.let { ScreenArgs.json.decodeFromString<List<EmpleadoDto>>(it).toMutableList() } ?: mutableListOf()

                if (requireContext().hasInternetConnection()) {
                    runCatching {
                        val page = SupabaseModule.client.postgrest.rpc("listar_sucursales", buildJsonObject {
                            put("p_negocio", negocioId)
                        }).decodeAs<JsonArray>().map { it.jsonObject }
                        if (true) {
                            sucursales = page.toMutableList()
                            db.saveGestionItems(negocioId, "sucursal", JsonArray(page).toString())
                        }
                    }
                    runCatching {
                        val empList = SupabaseModule.client.postgrest.rpc(
                            "obtener_empleados_detalle",
                            buildJsonObject { put("p_negocio_id", negocioId) }
                        ).decodeAs<List<EmpleadoDto>>()
                        if (true) {
                            empleados = empList.toMutableList()
                            db.saveGestionItems(negocioId, "empleado", ScreenArgs.json.encodeToString(empList))
                        }
                    }
                }

                StockBranchRepository.context(requireContext(),negocioId,SyncManager.ownerFor(negocioId))
                renderListaSucursales(container)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                renderListaSucursales(container)
            }
        }
    }

    private fun renderListaSucursales(container: LinearLayout) {
        if (sucursales.isEmpty()) {
            container.addView(TextView(requireContext()).apply {
                text = "No hay sucursales registradas"
                textSize = 14f
                setPadding(0, 16, 0, 16)
            })
            return
        }

        val currentActiveId = BusinessSession.activeSucursalId

        sucursales.forEach { s ->
            val id = s.str("id").toLongOrNull() ?: 0L
            val nombre = s.str("nombre").ifEmpty { "Sucursal" }
            val direccion = s.str("direccion").ifEmpty { "Sin dirección" }
            val telefono = s.str("telefono")
            val esMatriz = s["es_matriz"]?.jsonPrimitive?.booleanOrNull ?: (nombre.lowercase().contains("matriz"))
            val isSelected = currentActiveId == id || (currentActiveId == null && esMatriz)

            val empleadosAsignados = empleados.filter { emp ->
                emp.sucursal_id == id || emp.sucursal_nombre.orEmpty().equals(nombre, ignoreCase = true)
            }

            val card = MaterialCardView(requireContext()).apply {
                radius = 16f
                strokeWidth = if (isSelected) 2 else 1
                strokeColor = androidx.core.content.ContextCompat.getColor(requireContext(), if (isSelected) R.color.feedback_success_fg else R.color.sale_outline)
                cardElevation = 0f
                setCardBackgroundColor(androidx.core.content.ContextCompat.getColor(requireContext(), if (isSelected) R.color.feedback_success_bg else R.color.bg_app))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 12) }

                val layout = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(16, 14, 16, 14)

                    val topRow = LinearLayout(requireContext()).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL

                        val tvName = TextView(requireContext()).apply {
                            text = nombre
                            textSize = 15f
                            setTypeface(null, android.graphics.Typeface.BOLD)
                            setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        }

                        val tvBadge = TextView(requireContext()).apply {
                            text = if (isSelected) "SUCURSAL ACTIVA" else if (esMatriz) "MATRIZ" else "SUCURSAL"
                            textSize = 14f
                            setTypeface(null, android.graphics.Typeface.BOLD)
                            setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), if (isSelected || esMatriz) R.color.feedback_success_fg else R.color.feedback_info_fg))
                            setBackgroundColor(androidx.core.content.ContextCompat.getColor(requireContext(), if (isSelected || esMatriz) R.color.feedback_success_bg else R.color.feedback_info_bg))
                            setPadding(12, 4, 12, 4)
                        }

                        addView(tvName)
                        addView(tvBadge)
                    }
                    addView(topRow)

                    val tvDir = TextView(requireContext()).apply {
                        text = if (telefono.isNotBlank()) "Dirección: $direccion  ·  Tel: $telefono" else "Dirección: $direccion"
                        textSize = 14f
                        setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
                        setPadding(0, 4, 0, 0)
                    }
                    addView(tvDir)

                    val empText = if (empleadosAsignados.isNotEmpty()) {
                        "Empleados asignados (${empleadosAsignados.size}): " + empleadosAsignados.joinToString { it.nombre ?: "Empleado" }
                    } else {
                        "Sin empleados asignados"
                    }

                    val tvEmp = TextView(requireContext()).apply {
                        text = empText
                        textSize = 14f
                        setTypeface(null, if (empleadosAsignados.isNotEmpty()) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
                        setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), if (empleadosAsignados.isNotEmpty()) R.color.sale_accent else R.color.text_secondary))
                        setPadding(0, 4, 0, 0)
                    }
                    addView(tvEmp)
                }

                setOnClickListener { showDetalleSucursal(s, empleadosAsignados) }

                addView(layout)
            }

            container.addView(card)
        }
    }

    private fun showDetalleSucursal(s: JsonObject, empleadosAsignados: List<EmpleadoDto>) {
        val ctx = requireContext()
        val id = s.str("id").toLongOrNull() ?: 0L
        val nombre = s.str("nombre").ifEmpty { "Sucursal" }
        val direccion = s.str("direccion").ifEmpty { "Sin dirección" }
        val telefono = s.str("telefono").ifEmpty { "No registrado" }
        val esMatriz = s["es_matriz"]?.jsonPrimitive?.booleanOrNull ?: (nombre.lowercase().contains("matriz"))

        val layout = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 20, 48, 20)
        }

        val tvInfo = TextView(ctx).apply {
            text = "Tipo: ${if (esMatriz) "Matriz Principal" else "Sucursal"}\nDirección: $direccion\nTeléfono: $telefono"
            textSize = 14f
            setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
        }
        layout.addView(tvInfo)

        val tvEmpTitle = TextView(ctx).apply {
            text = "\nEmpleados Asignados (${empleadosAsignados.size}):"
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
        }
        layout.addView(tvEmpTitle)

        if (empleadosAsignados.isEmpty()) {
            layout.addView(TextView(ctx).apply {
                text = "No hay empleados asignados a esta sucursal."
                textSize = 14f
                setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
                setPadding(0, 4, 0, 8)
            })
        } else {
            empleadosAsignados.forEach { emp ->
                val tvEmpItem = TextView(ctx).apply {
                    text = "• ${emp.nombre ?: "Empleado"} (${emp.correo ?: "Sin correo"}) - ${if (emp.activo == true) "Activo" else "Inactivo"}"
                    textSize = 14f
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
                    setPadding(0, 4, 0, 4)
                }
                layout.addView(tvEmpItem)
            }
        }

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle("Sucursal: $nombre")
            .setView(layout)
            .setNeutralButton("Cerrar", null)
            .create()

        val btnActivar = MaterialButton(ctx).apply {
            text = "Seleccionar como Sucursal Activa"
            setIconResource(R.drawable.ic_check)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 16 }
            setOnClickListener {
                try {StockBranchRepository.select(requireContext(),negocioId,SyncManager.ownerFor(negocioId),StockBranch(id,nombre))} catch(e:Exception) {AppFeedback.makeText(ctx,e.userMessage("seleccionar la sucursal"),AppFeedback.LENGTH_LONG,AppFeedback.Kind.ERROR).show();return@setOnClickListener}
                (activity as? HomeActivity)?.findViewById<TextView>(R.id.tvBusinessName)?.text = "$nombre ▾"
                AppFeedback.makeText(ctx, "Sucursal activa cambiada a: $nombre", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.SUCCESS).show()
                dialog.dismiss()
                cargarDatos()
            }
        }
        layout.addView(btnActivar)

        if (esPropietario) {
            val btnEditar = MaterialButton(ctx).apply {
                text = "Editar Datos de Sucursal"
                setIconResource(R.drawable.ic_settings)
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 8 }
                setOnClickListener {
                    dialog.dismiss()
                    showFormSucursal(s)
                }
            }
            layout.addView(btnEditar)

            val btnAddEmp = MaterialButton(ctx).apply {
                text = "+ Asignar Empleado"
                setIconResource(R.drawable.ic_user)
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 8 }
                setOnClickListener {
                    dialog.dismiss()
                    dismiss()
                    NuevoEmpleadoBottomSheet(negocioId).show(parentFragmentManager, "NuevoEmpleadoBottomSheet")
                }
            }
            layout.addView(btnAddEmp)
        }

        dialog.show()
    }

    private fun showFormSucursal(existing: JsonObject?) {
        if(!esPropietario) return
        val request=java.util.UUID.randomUUID().toString()
        showForm(if(existing==null) "Nueva sucursal" else "Editar sucursal",listOf(FormField("Nombre de sucursal",existing.str("nombre")),FormField("Dirección",existing.str("direccion")),FormField("Teléfono",existing.str("telefono"))),{cargarDatos()}) {values ->
            require(values[0].isNotBlank() && values[0].length<=60) {"Nombre requerido, máximo 60 caracteres"}
            require(values[2].isBlank() || InputSanitizer.isValidPhone(values[2])) {"Teléfono inválido"}
            SyncManager.enqueueAndTrySync(requireContext(),negocioId,"guardar_sucursal_idempotente",buildJsonObject {
                put("p_negocio",negocioId);put("p_solicitud",request);put("p_id",existing?.get("id") ?: JsonNull)
                put("p_datos",buildJsonObject {put("nombre",values[0]);put("direccion",values[1]);put("telefono",values[2])})
            },request)
            AppFeedback.makeText(requireContext(),"Sucursal guardada en el dispositivo. Sincronización automática.",AppFeedback.LENGTH_LONG,AppFeedback.Kind.PENDING).show()
        }
    }
}
