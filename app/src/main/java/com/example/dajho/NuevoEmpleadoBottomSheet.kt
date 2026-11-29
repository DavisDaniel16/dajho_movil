package com.example.dajho

import android.os.Bundle
import android.util.Patterns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*

class NuevoEmpleadoBottomSheet() : BottomSheetDialogFragment() {
    constructor(negocioId: Long) : this() {
        arguments = Bundle().apply {
            putString("negocioId", ScreenArgs.json.encodeToString(negocioId))
        }
    }
    private val negocioId: Long get() = ScreenArgs.json.decodeFromString(requireArguments().getString("negocioId")!!)

    companion object {
        const val REQUEST_EMPLEADOS_ACTUALIZADOS = "request_empleados_actualizados"
    }

    private lateinit var etNombreEmpleado: TextInputEditText
    private lateinit var etCorreoEmpleado: TextInputEditText
    private lateinit var etPasswordEmpleado: TextInputEditText
    private lateinit var actvSucursalEmpleado: AutoCompleteTextView
    private lateinit var etTopeDescuento: TextInputEditText
    private lateinit var btnGuardarEmpleado: MaterialButton

    private var sucursalList = mutableListOf<JsonObject>()
    private var selectedSucursalId: Long? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.bottom_sheet_nuevo_empleado, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        etNombreEmpleado = view.findViewById(R.id.etNombreEmpleado)
        etNombreEmpleado.filters = arrayOf(InputSanitizer.LettersOnlyInputFilter(40))
        etCorreoEmpleado = view.findViewById(R.id.etCorreoEmpleado)
        etPasswordEmpleado = view.findViewById(R.id.etPasswordEmpleado)
        actvSucursalEmpleado = view.findViewById(R.id.actvSucursalEmpleado)
        etTopeDescuento = view.findViewById(R.id.etTopeDescuento)
        btnGuardarEmpleado = view.findViewById(R.id.btnGuardarEmpleado)

        if (!requireArguments().containsKey("solicitud")) {
            requireArguments().putString("solicitud", java.util.UUID.randomUUID().toString())
        }

        cargarSucursales()
        btnGuardarEmpleado.setOnClickListener { guardarEmpleado() }
    }

    private fun cargarSucursales() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val db = DajhoDatabase.getInstance(requireContext())
                val userId = SessionAccess.localUser()?.id ?: BusinessSession.localUserId ?: ""
                val cached = if (userId.isNotBlank()) db.getGestionItems(userId, negocioId, "sucursal") else null
                var list = cached?.let { ScreenArgs.json.parseToJsonElement(it).jsonArray.map { row -> row.jsonObject }.toMutableList() } ?: mutableListOf()

                if(requireContext().hasInternetConnection()) {
                    list=SupabaseModule.client.postgrest.rpc("listar_sucursales",buildJsonObject {put("p_negocio",negocioId)}).decodeAs<JsonArray>().map {it.jsonObject}.toMutableList()
                    if (userId.isNotBlank()) db.saveGestionItems(userId, negocioId, "sucursal", JsonArray(list).toString())
                }
                list.add(0,buildJsonObject {put("id",JsonNull);put("nombre","Sin asignar")})

                sucursalList = list
                val nombres = list.map { it.str("nombre").ifEmpty { "Sucursal" } }
                val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, nombres)
                actvSucursalEmpleado.setAdapter(adapter)

                if (nombres.isNotEmpty()) {
                    actvSucursalEmpleado.setText(nombres[0], false)
                    selectedSucursalId = sucursalList[0].str("id").toLongOrNull()
                }

                actvSucursalEmpleado.setOnItemClickListener { _, _, position, _ ->
                    selectedSucursalId = sucursalList.getOrNull(position)?.str("id")?.toLongOrNull()
                }
            } catch (_: Exception) {}
        }
    }

    private fun guardarEmpleado() {
        val nombre = etNombreEmpleado.text.toString().trim()
        val correo = etCorreoEmpleado.text.toString().trim()
        val password = etPasswordEmpleado.text.toString()
        val topeTexto = etTopeDescuento.text.toString().trim()

        if (!InputSanitizer.isValidName(nombre, 40)) {
            etNombreEmpleado.error = "El nombre solo debe contener letras (máximo 40 caracteres)"
            return
        }
        if (correo.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(correo).matches()) {
            etCorreoEmpleado.error = "Ingresa un correo válido"
            return
        }
        if (password.isBlank() || password.length < 8) {
            etPasswordEmpleado.error = "La contraseña debe tener al menos 8 caracteres"
            return
        }
        val tope = topeTexto.toDoubleOrNull()
        if (topeTexto.isEmpty() || tope == null || !tope.isFinite() || tope < 0.0) {
            etTopeDescuento.error = "Ingresa un tope válido (0 o más)"
            return
        }

        btnGuardarEmpleado.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val selectedSucursalNombre = sucursalList.firstOrNull { it.str("id").toLongOrNull() == selectedSucursalId }?.str("nombre") ?: "Matriz"
                val params = buildJsonObject {
                    put("p_solicitud", requireArguments().getString("solicitud"))
                    put("p_negocio", negocioId)
                    put("p_nombre", nombre)
                    put("p_correo", correo)
                    put("p_password", password)
                    put("p_tope_descuento_usd", tope)
                    put("p_sucursal_id", selectedSucursalId)
                    put("p_sucursal_nombre", selectedSucursalNombre)
                }
                require(requireContext().hasInternetConnection()) {"Conéctate para crear el acceso del empleado"}
                val employee=EmployeeService.create(params)
                if(selectedSucursalId!=null) {
                    SupabaseModule.client.postgrest.rpc("editar_empleado_operacion",buildJsonObject {
                        put("p_negocio",negocioId);put("p_solicitud",requireArguments().getString("solicitud"))
                        put("p_datos",buildJsonObject {put("p_usuario",employee);put("p_activo",true);put("p_tope",Money.json(Money.amount(topeTexto)));put("p_sucursal_nombre",selectedSucursalNombre)})
                    })
                }
                AppFeedback.makeText(requireContext(),"Empleado confirmado en $selectedSucursalNombre",AppFeedback.LENGTH_SHORT,AppFeedback.Kind.SUCCESS).show()

                parentFragmentManager.setFragmentResult(
                    REQUEST_EMPLEADOS_ACTUALIZADOS,
                    Bundle.EMPTY
                )
                dismiss()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                AppFeedback.makeText(
                    requireContext(),
                    e.userMessage("registrar el empleado"),
                    AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR
                ).show()
            } finally {
                btnGuardarEmpleado.isEnabled = true
            }
        }
    }
}
