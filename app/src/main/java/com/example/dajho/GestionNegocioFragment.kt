package com.example.dajho

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.launch

class GestionNegocioFragment : Fragment() {

    private lateinit var rvModulos: RecyclerView
    private lateinit var etBuscar: EditText
    private var adapter: ModuloGestionAdapter? = null
    private var todosLosModulosConSecciones: List<ModuloGestionItem> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_gestion_negocio, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        rvModulos = view.findViewById(R.id.rvModulosGestion)
        etBuscar = view.findViewById(R.id.etBuscarModulo)

        rvModulos.layoutManager = LinearLayoutManager(requireContext())

        cargarModulos()

        etBuscar.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filtrarModulos(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun cargarModulos() {
        viewLifecycleOwner.lifecycleScope.launch {
            val session = try { BusinessSession.current() } catch (_: Exception) { null }
            val esPropietario = session?.rol == "propietario"

            val secciones = mutableListOf<Pair<String, List<ModuloGestionItem>>>()

            // 1. Operaciones Comerciales
            val operComerciales = listOf(
                ModuloGestionItem("ventas", "Historial de ventas", "Listado completo y anulación de ventas", R.drawable.ic_sale, "#DCFCE7", soloPropietario = true),
                ModuloGestionItem("pedidos", "Pedidos", "Registrar pedidos y dar seguimiento al cobro", R.drawable.ic_cart, "#DCFCE7"),
                ModuloGestionItem("cotizaciones", "Cotizaciones", "Preparar, compartir y convertir en venta", R.drawable.ic_catalog, "#DBEAFE")
            )

            // 2. Productos e Inventario
            val prodInventario = listOf(
                ModuloGestionItem("catalogo", "Catálogo de productos", "Administración de prendas y calzado", R.drawable.ic_apparel, "#FFF6D6", soloPropietario = true),
                ModuloGestionItem("configuracion_tallas", "Configuración de tallas", "Administrar tallas activas para ropa y calzado", R.drawable.ic_rule, "#FFF6D6"),
                ModuloGestionItem("categoria", "Categorías", "Clasificación y catálogo de categorías", R.drawable.ic_catalog, "#F3E8FF", soloPropietario = true),
                ModuloGestionItem("temporada", "Temporadas", "Organización de productos por temporada", R.drawable.ic_inventory, "#E0E7FF", soloPropietario = true),
                ModuloGestionItem("inventario_avanzado", "Conteo e importación", "Ajustar existencias e importar productos", R.drawable.ic_inventory, "#E0E7FF", soloPropietario = true),
                ModuloGestionItem("traslados", "Traslados entre sucursales", "Mover tallas y colores con control de existencias", R.drawable.ic_inventory, "#E0E7FF", soloPropietario = true),
                ModuloGestionItem("movimiento_inventario", "Movimientos de inventario", "Auditoría de entradas, salidas y stock", R.drawable.ic_inventory, "#E0E7FF", soloPropietario = true),
                ModuloGestionItem("producto_qr", "Consultar producto (QR)", "Escanea el código QR de una prenda", R.drawable.ic_qr_code, "#DBEAFE")
            )

            // 3. Finanzas
            val finanzas = listOf(
                ModuloGestionItem("caja", "Caja", "Apertura, cierre y control de efectivo", R.drawable.ic_cash_register, "#FEF3C7"),
                ModuloGestionItem("gastos", "Gastos", "Registro de egresos y gastos operativos", R.drawable.ic_minus, "#FEE2E2"),
                ModuloGestionItem("deudas", "Cuentas por cobrar (Fiados)", "Deudas de clientes y registro de abonos", R.drawable.ic_debts, "#FEF3C7"),
                ModuloGestionItem("cuentas_pagar", "Cuentas por pagar", "Proveedores, vencimientos y abonos", R.drawable.ic_providers, "#E0E7FF", soloPropietario = true),
                ModuloGestionItem("reportes", "Reportes y rentabilidad", "Ventas, productos más vendidos y margen", R.drawable.ic_catalog, "#FEF3C7", soloPropietario = true)
            )

            // 4. Contactos y Compras
            val contactos = listOf(
                ModuloGestionItem("cliente", "Clientes", "Directorio, contacto y datos de clientes", R.drawable.ic_clients, "#DBEAFE"),
                ModuloGestionItem("proveedor", "Proveedores", "Gestión y contactos de proveedores", R.drawable.ic_providers, "#E0E7FF", soloPropietario = true),
                ModuloGestionItem("compra", "Compras", "Registro e historial de compras a proveedores", R.drawable.ic_cart, "#D1FAE5", soloPropietario = true),
                ModuloGestionItem("mapa_proveedores", "Mapa de proveedores", "Ubicaciones y rutas para tus compras", R.drawable.ic_map_pin, "#DBEAFE", soloPropietario = true)
            )

            // 5. Administración
            val administracion = listOf(
                ModuloGestionItem("empleados", "Empleados", "Personal del negocio y asignación de roles", R.drawable.ic_employees, "#DCFCE7", soloPropietario = true),
                ModuloGestionItem("sucursales", "Sucursales del negocio", "Administración de sucursales y puntos de venta", R.drawable.ic_home, "#E0E7FF", soloPropietario = true),
                ModuloGestionItem("avisos", "Avisos y actividad", "Vencimientos, stock bajo y notificaciones", R.drawable.ic_warning, "#DBEAFE"),
                ModuloGestionItem("acceso_soporte", "Acceso de soporte", "Autorización y permisos para soporte técnico", R.drawable.ic_privacy, "#FEF3C7", soloPropietario = true),
                ModuloGestionItem("configuracion", "Configuración y perfil", "Ajustes de cuenta, perfil del negocio y tema", R.drawable.ic_settings, "#FEF3C7")
            )

            secciones.add("Operaciones comerciales" to operComerciales)
            secciones.add("Productos e inventario" to prodInventario)
            secciones.add("Finanzas" to finanzas)
            secciones.add("Contactos y compras" to contactos)
            secciones.add("Administración" to administracion)

            val listaFinal = mutableListOf<ModuloGestionItem>()
            for ((tituloSeccion, items) in secciones) {
                val filtradosPorRol = items.filter { !it.soloPropietario || esPropietario }
                if (filtradosPorRol.isNotEmpty()) {
                    listaFinal.add(ModuloGestionItem("header_$tituloSeccion", tituloSeccion, "", 0, "", isHeader = true))
                    listaFinal.addAll(filtradosPorRol)
                }
            }

            todosLosModulosConSecciones = listaFinal
            adapter = ModuloGestionAdapter(todosLosModulosConSecciones) { item ->
                abrirModulo(item.key)
            }
            rvModulos.adapter = adapter
        }
    }

    private fun filtrarModulos(query: String) {
        if (query.isBlank()) {
            adapter?.updateList(todosLosModulosConSecciones)
            return
        }
        val q = query.trim().lowercase()
        val filtrados = todosLosModulosConSecciones.filter {
            !it.isHeader && (it.title.lowercase().contains(q) || it.description.lowercase().contains(q))
        }
        adapter?.updateList(filtrados)
    }

    private fun abrirModulo(moduleKey: String) {
        val activity = activity as? HomeActivity ?: return

        when (moduleKey) {
            "configuracion" -> {
                viewLifecycleOwner.lifecycleScope.launch {
                    val session = try { BusinessSession.current() } catch (_: Exception) { null }
                    val intent = Intent(requireContext(), PerfilActivity::class.java).apply {
                        putExtra("es_propietario", session?.rol == "propietario")
                    }
                    startActivity(intent)
                }
            }
            "mapa_proveedores" -> activity.replaceFragment(ProviderMapFragment())
            "producto_qr" -> activity.replaceFragment(ProductQrFragment())
            "configuracion_tallas" -> activity.replaceFragment(ConfiguracionTallasFragment())
            "reportes" -> {
                viewLifecycleOwner.lifecycleScope.launch {
                    val session = try { BusinessSession.current() } catch (_: Exception) { null }
                    val negocioId = session?.negocio_id ?: 0L
                    activity.replaceFragment(ReportesFragment(negocioId, "Tu negocio"))
                }
            }
            "sucursales" -> {
                viewLifecycleOwner.lifecycleScope.launch {
                    val session = try { BusinessSession.current() } catch (_: Exception) { null }
                    val negocioId = session?.negocio_id ?: 0L
                    val esPropietario = session?.rol == "propietario"
                    SucursalesBottomSheet(negocioId, esPropietario).show(parentFragmentManager, "SucursalesBottomSheet")
                }
            }
            else -> activity.replaceFragment(ManagementFragment.newInstance(moduleKey))
        }
    }
}
