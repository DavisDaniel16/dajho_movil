package com.example.dajho

import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.*

class EmpleadosFragment : Fragment() {

    private lateinit var adapter: EmpleadosAdapter
    private lateinit var progressBar: ProgressBar
    private var negocioIdActual: Long? = null
    private var allEmployees=emptyList<EmpleadoDto>()
    private var query=""
    private var activeFilter:Int=0
    override fun onSaveInstanceState(out:Bundle) {super.onSaveInstanceState(out);out.putString("employee_query",query);out.putInt("employee_filter",activeFilter)}
    private fun filterEmployees() {
        if(!::adapter.isInitialized) return
        val rows=allEmployees.filter {"${it.nombre} ${it.correo} ${it.sucursal_nombre}".contains(query,true) && (activeFilter==0 || it.activo==(activeFilter==1))}
        adapter.updateList(rows)
        view?.findViewById<TextView>(R.id.tvEstadoVacio)?.apply {text="No hay empleados para este filtro";visibility=if(rows.isEmpty()) View.VISIBLE else View.GONE}
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        query=savedInstanceState?.getString("employee_query").orEmpty();activeFilter=savedInstanceState?.getInt("employee_filter") ?: 0
        val root=android.widget.LinearLayout(requireContext()).apply {orientation=android.widget.LinearLayout.VERTICAL}
        val box=com.google.android.material.textfield.TextInputLayout(requireContext()).apply {hint="Buscar empleado, correo o sucursal"}
        val input=com.google.android.material.textfield.TextInputEditText(box.context).apply {setText(query);isSingleLine=true};box.addView(input);root.addView(box)
        input.addTextChangedListener(object:android.text.TextWatcher {
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) {}
            override fun afterTextChanged(s:android.text.Editable?) {query=s.toString();filterEmployees()}
        })
        root.addView(com.google.android.material.button.MaterialButton(requireContext(),null,com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            val labels=arrayOf("Todos los empleados","Activos","Inactivos");text=labels[activeFilter]
            setOnClickListener {com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext()).setTitle("Estado").setItems(labels) {_,i ->activeFilter=i;text=labels[i];filterEmployees()}.show()}
        })
        root.addView(inflater.inflate(R.layout.fragment_empleados,root,false),android.widget.LinearLayout.LayoutParams(-1,0,1f));return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        if ((activity as? HomeActivity)?.esPropietario() != true) {
            (activity as? HomeActivity)?.replaceFragment(HomeFragment())
            return
        }

        progressBar = view.findViewById(R.id.progressEmpleados)
        adapter = EmpleadosAdapter { empleado ->
            mostrarDialogoEditarEmpleado(empleado)
        }

        view.findViewById<RecyclerView>(R.id.rvEmpleados).apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@EmpleadosFragment.adapter
        }

        childFragmentManager.setFragmentResultListener(
            NuevoEmpleadoBottomSheet.REQUEST_EMPLEADOS_ACTUALIZADOS,
            viewLifecycleOwner
        ) { _, _ ->
            cargarEmpleados()
        }

        view.findViewById<FloatingActionButton>(R.id.fabAgregarEmpleado)
            .setOnClickListener {
                if ((activity as? HomeActivity)?.esPropietario() != true) return@setOnClickListener

                val negocioId = negocioIdActual
                if (negocioId == null) {
                    AppFeedback.makeText(requireContext(), "Cargando negocio...", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.INFO).show()
                    return@setOnClickListener
                }
                NuevoEmpleadoBottomSheet(negocioId)
                    .show(childFragmentManager, "NuevoEmpleadoBottomSheet")
            }

        parentFragmentManager.setFragmentResultListener(HomeActivity.RESULTADO_CONEXION, viewLifecycleOwner) { _, _ -> cargarEmpleados() }
        cargarEmpleados()
    }

    private fun mostrarDialogoEditarEmpleado(empleado: EmpleadoDto) {
        if (empleado.usuario_id == null) return
        val negocioId = negocioIdActual ?: return

        if (!requireContext().hasInternetConnection()) {
            AppFeedback.makeText(
                requireContext(),
                "Para realizar cambios administrativos en el personal se requiere conexión a Internet",
                AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR
            ).show()
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val db = DajhoDatabase.getInstance(requireContext())
                val userId = SessionAccess.localUser()?.id ?: BusinessSession.localUserId ?: ""
                val cached = if (userId.isNotBlank()) db.getGestionItems(userId, negocioId, "sucursal") else null
                var branchList = cached?.let { ScreenArgs.json.parseToJsonElement(it).jsonArray.map { row -> row.jsonObject }.toMutableList() } ?: mutableListOf<JsonObject>()

                if (requireContext().hasInternetConnection()) {
                    val rawList = SupabaseModule.client.postgrest.rpc("listar_sucursales", buildJsonObject { put("p_negocio", negocioId) }).decodeAs<JsonArray>()
                    branchList = rawList.map { it.jsonObject }.toMutableList()
                    if (userId.isNotBlank()) db.saveGestionItems(userId, negocioId, "sucursal", JsonArray(branchList).toString())
                }

                branchList.add(0, buildJsonObject { put("id", JsonNull); put("nombre", "Sin asignar") })

                val branchNames = branchList.map { it["nombre"]?.jsonPrimitive?.contentOrNull.orEmpty().ifEmpty { "Sucursal" } }
                val currentBranchName = empleado.sucursal_nombre.orEmpty()
                val idxFound = branchList.indexOfFirst {
                    it["nombre"]?.jsonPrimitive?.contentOrNull.orEmpty().equals(currentBranchName, ignoreCase = true)
                }
                val currentBranchIndex = if (idxFound < 0) 0 else idxFound

                val container = android.widget.LinearLayout(requireContext()).apply {
                    orientation = android.widget.LinearLayout.VERTICAL
                    setPadding(48, 32, 48, 16)
                }

                val tvCorreo = TextView(requireContext()).apply {
                    text = "Correo: ${empleado.correo ?: "Sin correo"}"
                    textSize = 14f
                    setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
                }
                container.addView(tvCorreo)

                val boxEstado = com.google.android.material.textfield.TextInputLayout(requireContext()).apply {
                    hint = "Estado del empleado"
                    layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = 24 }
                }
                val actvEstado = AutoCompleteTextView(boxEstado.context).apply {
                    inputType = android.text.InputType.TYPE_NULL
                    val estados = arrayOf("Activo", "Inactivo")
                    setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, estados))
                    setText(if (empleado.activo == true) "Activo" else "Inactivo", false)
                }
                boxEstado.addView(actvEstado)
                container.addView(boxEstado)

                val boxSucursal = com.google.android.material.textfield.TextInputLayout(requireContext()).apply {
                    hint = "Sucursal asignada"
                    layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = 24 }
                }
                val actvSucursal = AutoCompleteTextView(boxSucursal.context).apply {
                    inputType = android.text.InputType.TYPE_NULL
                    setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, branchNames))
                    setText(branchNames.getOrElse(currentBranchIndex) { "Sin asignar" }, false)
                }
                boxSucursal.addView(actvSucursal)
                container.addView(boxSucursal)

                val boxTope = com.google.android.material.textfield.TextInputLayout(requireContext()).apply {
                    hint = "Límite de descuento USD"
                    layoutParams = android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = 24 }
                }
                val etTope = com.google.android.material.textfield.TextInputEditText(boxTope.context).apply {
                    inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                    setText(empleado.tope_descuento_usd?.toString() ?: "0.0")
                }
                boxTope.addView(etTope)
                container.addView(boxTope)

                com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Editar ${empleado.nombre}")
                    .setView(container)
                    .setNegativeButton("Cancelar", null)
                    .setPositiveButton("Guardar cambios") { _, _ ->
                        val nuevoEstadoText = actvEstado.text.toString().trim()
                        val esActivoNuevo = nuevoEstadoText.equals("Activo", ignoreCase = true)
                        val nuevaSucursalNombre = actvSucursal.text.toString().trim()
                        val topeTexto = etTope.text.toString().trim()
                        val topeMonto = topeTexto.toDoubleOrNull()

                        if (topeMonto == null || !topeMonto.isFinite() || topeMonto < 0.0) {
                            AppFeedback.makeText(requireContext(), "Límite de descuento inválido (0 o más)", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
                            return@setPositiveButton
                        }

                        if (!esActivoNuevo && empleado.activo == true) {
                            com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                                .setTitle("Desactivar empleado")
                                .setMessage("¿Estás seguro de desactivar a ${empleado.nombre}? El empleado no podrá iniciar sesión ni realizar ventas.")
                                .setNegativeButton("Cancelar", null)
                                .setPositiveButton("Desactivar") { _, _ ->
                                    ejecutarEditarEmpleado(empleado, esActivoNuevo, topeTexto, nuevaSucursalNombre)
                                }.show()
                        } else {
                            ejecutarEditarEmpleado(empleado, esActivoNuevo, topeTexto, nuevaSucursalNombre)
                        }
                    }.show()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                AppFeedback.makeText(requireContext(), "Error al cargar sucursales: ${e.userMessage()}", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
            }
        }
    }

    private fun ejecutarEditarEmpleado(
        empleado: EmpleadoDto,
        esActivoNuevo: Boolean,
        topeTexto: String,
        nuevaSucursalNombre: String
    ) {
        val negocioId = negocioIdActual ?: return
        if (!requireContext().hasInternetConnection()) {
            AppFeedback.makeText(requireContext(), "Conexión a Internet requerida para aplicar cambios de permisos", AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            progressBar.visibility = View.VISIBLE
            try {
                val requestId = java.util.UUID.randomUUID().toString()
                val payload = buildJsonObject {
                    put("p_usuario", empleado.usuario_id)
                    put("p_activo", esActivoNuevo)
                    put("p_tope", Money.json(Money.amount(topeTexto)))
                    put("p_sucursal_nombre", nuevaSucursalNombre)
                }

                SupabaseModule.client.postgrest.rpc(
                    "editar_empleado_operacion",
                    buildJsonObject {
                        put("p_negocio", negocioId)
                        put("p_solicitud", requestId)
                        put("p_datos", payload)
                    }
                )

                AppFeedback.makeText(requireContext(), "Empleado ${empleado.nombre} actualizado correctamente", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.SUCCESS).show()
                cargarEmpleados()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                AppFeedback.makeText(requireContext(), "Error al guardar cambios: ${e.userMessage()}", AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }

    private fun mostrarEmpleados(empleados: List<EmpleadoDto>) {
        allEmployees=empleados
        filterEmployees()
    }

    private fun cargarEmpleados() {
        progressBar.visibility = View.VISIBLE

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val userId = SessionAccess.localUser()?.id ?: BusinessSession.localUserId
                    ?: throw IllegalStateException("No hay sesión activa")

                val membresia = BusinessSession.current()

                val negocioId = membresia?.negocio_id
                if (membresia?.rol != "propietario" || negocioId == null) {
                    AppFeedback.makeText(
                        requireContext(),
                        "No tienes acceso al módulo de empleados",
                        AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR
                    ).show()
                    (activity as? HomeActivity)?.replaceFragment(HomeFragment())
                    return@launch
                }

                negocioIdActual = negocioId
                val db = DajhoDatabase.getInstance(requireContext())
                val empleados = if (requireContext().hasInternetConnection()) {
                    try {
                        val list = SupabaseModule.client.postgrest.rpc(
                            "obtener_empleados_detalle",
                            buildJsonObject { put("p_negocio_id", negocioId) }
                        ).decodeList<EmpleadoDto>()
                        db.saveGestionItems(userId, negocioId, "empleado", ScreenArgs.json.encodeToString(list))
                        list
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        val localStr = db.getGestionItems(userId, negocioId, "empleado")
                        if (localStr != null) {
                            ScreenArgs.json.decodeFromString<List<EmpleadoDto>>(localStr)
                        } else emptyList()
                    }
                } else {
                    val localStr = db.getGestionItems(userId, negocioId, "empleado")
                    if (localStr != null) {
                        ScreenArgs.json.decodeFromString<List<EmpleadoDto>>(localStr)
                    } else emptyList()
                }

                mostrarEmpleados(empleados)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.e("EmpleadosFragment", "Error al cargar empleados" + ": " + e.userMessage())
                AppFeedback.makeText(
                    requireContext(),
                    e.userMessage("cargar la lista de empleados"),
                    AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR
                ).show()
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }
}

private class EmpleadosAdapter(
    private val onItemClick: (EmpleadoDto) -> Unit
) : RecyclerView.Adapter<EmpleadosAdapter.ViewHolder>() {

    private var empleados: List<EmpleadoDto> = emptyList()

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val nombre: TextView = view.findViewById(R.id.tvNombreEmpleado)
        val correo: TextView = view.findViewById(R.id.tvCorreoEmpleado)
        val sucursal: TextView = view.findViewById(R.id.tvSucursalEmpleado)
        val estado: TextView = view.findViewById(R.id.tvEstadoEmpleado)
        val editar: ImageView = view.findViewById(R.id.ivEditarEmpleado)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_empleado, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val empleado = empleados[position]

        holder.nombre.text = empleado.nombre
            ?.takeIf { it.isNotBlank() } ?: "Empleado sin nombre"
        holder.correo.text = empleado.correo ?: "Correo pendiente"
        val sucNombre = empleado.sucursal_nombre ?: "Sin asignar"
        holder.sucursal.text = holder.itemView.context.getString(R.string.spatial_employee_branch_hint) + ": " + sucNombre

        holder.estado.text = when (empleado.activo) {
            true -> "Activo"
            false -> "Inactivo"
            null -> "Estado desconocido"
        }
        holder.estado.setTextColor(
            androidx.core.content.ContextCompat.getColor(holder.itemView.context, if (empleado.activo == true) R.color.feedback_success_fg else R.color.text_secondary)
        )

        holder.itemView.setOnClickListener { onItemClick(empleado) }
        holder.editar.setOnClickListener { onItemClick(empleado) }
    }

    override fun getItemCount(): Int = empleados.size

    fun updateList(nuevosEmpleados: List<EmpleadoDto>) {
        empleados = nuevosEmpleados
        notifyDataSetChanged()
    }
}
