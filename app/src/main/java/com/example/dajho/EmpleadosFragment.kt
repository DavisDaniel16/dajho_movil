package com.example.dajho

import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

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
            if (empleado.usuario_id == null) return@EmpleadosAdapter
            showForm("Editar ${empleado.nombre}", listOf(
                FormField("Activo (sí/no)", if (empleado.activo == true) "sí" else "no"),
                FormField("Tope de descuento USD", empleado.tope_descuento_usd?.toString() ?: "0", true),
                FormField("Sucursal (vacío: sin asignar)", empleado.sucursal_nombre.orEmpty())
            ), { cargarEmpleados() }) { values ->
                require(values[0].lowercase() in listOf("si", "sí", "no")) { "Escribe sí o no" }
                val tope = Money.amount(values[1]); require(tope.signum() >= 0)
                val nuevaSucursal = values[2].trim()

                val payload = buildJsonObject {
                    put("p_negocio", requireNotNull(negocioIdActual))
                    put("p_usuario", empleado.usuario_id)
                    put("p_activo", values[0].lowercase() != "no")
                    put("p_tope", Money.json(tope))
                    put("p_sucursal_nombre", nuevaSucursal)
                }

                val request=java.util.UUID.randomUUID().toString()
                SyncManager.enqueueAndTrySync(requireContext(),requireNotNull(negocioIdActual),"editar_empleado_operacion",buildJsonObject {
                    put("p_negocio",negocioIdActual);put("p_solicitud",request);put("p_datos",payload)
                },request)
                AppFeedback.makeText(requireContext(),"Cambio de empleado guardado. Sincronización automática.",AppFeedback.LENGTH_LONG,AppFeedback.Kind.PENDING).show()
            }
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

    private fun mostrarEmpleados(empleados: List<EmpleadoDto>) {
        allEmployees=empleados
        filterEmployees()
    }

    private fun cargarEmpleados() {
        progressBar.visibility = View.VISIBLE

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val userId = SupabaseModule.client.auth.currentUserOrNull()?.id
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
