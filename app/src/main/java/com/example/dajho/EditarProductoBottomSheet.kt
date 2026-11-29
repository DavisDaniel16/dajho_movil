package com.example.dajho

import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString

import android.app.Dialog
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

class EditarProductoBottomSheet() : BottomSheetDialogFragment() {
    constructor(variante: VarianteDto) : this() {
        arguments = android.os.Bundle().apply {
            putString("variante", ScreenArgs.json.encodeToString(variante))
        }
    }
    private val variante: VarianteDto get() = ScreenArgs.json.decodeFromString(requireArguments().getString("variante")!!)


    private var stockEsperado: Int? = null
    private var editRequest=java.util.UUID.randomUUID().toString()
    override fun onCreate(state:Bundle?) {super.onCreate(state);stockEsperado=state?.takeIf {it.containsKey("stock_expected")}?.getInt("stock_expected");editRequest=state?.getString("edit_request") ?: editRequest}
    override fun onSaveInstanceState(out:Bundle) {super.onSaveInstanceState(out);stockEsperado?.let {out.putInt("stock_expected",it)};out.putString("edit_request",editRequest)}
    private lateinit var tvProductoNombre: TextView
    private lateinit var tvSku: TextView
    private lateinit var etStock: TextInputEditText
    private lateinit var etPrecioVenta: TextInputEditText
    private lateinit var etPrecioCosto: TextInputEditText
    private lateinit var btnGuardarCambios: MaterialButton
    private lateinit var priceMinimum: TextInputEditText
    private lateinit var stockMinimum: TextInputEditText

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return fixedRetailFooter(inflater.inflate(R.layout.bottom_sheet_editar_producto, container, false),R.id.btnGuardarCambios)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tvProductoNombre = view.findViewById(R.id.tvProductoNombre)
        tvSku = view.findViewById(R.id.tvSku)
        etStock = view.findViewById(R.id.etStock)
        etPrecioVenta = view.findViewById(R.id.etPrecioVenta)
        etPrecioCosto = view.findViewById(R.id.etPrecioCosto)
        btnGuardarCambios = view.findViewById(R.id.btnGuardarCambios)
        (etStock.parent.parent.parent as android.view.ViewGroup).addView(MaterialButton(requireContext()).apply {
            text = "Nombre, marca, categoría y temporada"
            setOnClickListener {
                variante.producto_id?.let { id -> editProduct(id) {
                    parentFragmentManager.setFragmentResult("request_inventario_actualizado", Bundle.EMPTY)
                    dismiss()
                } }
            }
        })
        (etStock.parent.parent.parent as android.view.ViewGroup).addView(MaterialButton(requireContext()).apply {
            text = "Generar QR de esta variante"
            setOnClickListener {
                val sku = variante.sku?.trim().orEmpty()
                if (sku.isEmpty()) {
                    AppFeedback.makeText(
                        requireContext(),
                        "Esta variante no tiene SKU",
                        AppFeedback.LENGTH_SHORT,
                        AppFeedback.Kind.ERROR
                    ).show()
                    return@setOnClickListener
                }
                try {
                    val image = ProductQrLabelGenerator.bitmap(sku)
                    val imageView = android.widget.ImageView(requireContext()).apply {
                        setImageBitmap(image)
                        setPadding(24, 24, 24, 24)
                        contentDescription = "Código QR de $sku"
                    }
                    com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                        .setTitle("QR de la variante")
                        .setMessage("SKU: $sku\nImprime al 100 % y conserva el margen blanco.")
                        .setView(imageView)
                        .setNegativeButton("Cerrar") { _, _ -> image.recycle() }
                        .setPositiveButton("Imprimir") { _, _ ->
                            ProductQrLabelPrinter.print(
                                requireActivity(),
                                variante.producto?.nombre ?: "Producto",
                                sku
                            )
                            image.recycle()
                        }
                        .show()
                } catch (e: Exception) {
                    AppFeedback.makeText(
                        requireContext(),
                        e.userMessage("generar el QR"),
                        AppFeedback.LENGTH_LONG,
                        AppFeedback.Kind.ERROR
                    ).show()
                }
            }
        })

        val form=etStock.parent.parent.parent as android.widget.LinearLayout
        form.addView(retailButton("Fotos, descripción y catálogo") {BusinessSession.selectedId?.let {ProductContentSheet.create(it,variante).show(parentFragmentManager,"product_content")}})
        val calcKey="edit_price"
        childFragmentManager.setFragmentResultListener(calcKey,viewLifecycleOwner) {_,result ->etPrecioVenta.setText(result.getString("price"))}
        form.addView(retailButton("Calcular precio de venta") {PriceCalculatorSheet.create(etPrecioCosto.text.toString(),calcKey).show(childFragmentManager,calcKey)})
        fun field(label:String,id:Int,value:String):TextInputEditText {
            val box=com.google.android.material.textfield.TextInputLayout(requireContext()).apply {hint=label}
            val input=TextInputEditText(box.context).apply {this.id=id;inputType=android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL;setText(value)}
            box.addView(input);form.addView(box,form.indexOfChild(btnGuardarCambios));return input
        }
        priceMinimum=field("Precio mínimo permitido",R.id.etVariantMinimum,Money.decimal(variante.precio_minimo ?: variante.precio_costo ?: 0.0).toPlainString())
        stockMinimum=field("Alerta de stock mínimo",R.id.etVariantStockMinimum,(variante.stock_minimo ?: 0).toString())
        // Pre-llenar datos
        val nombre = variante.producto?.nombre ?: "Producto"
        val talla = variante.talla ?: "-"
        val color = variante.color ?: "-"
        tvProductoNombre.text = "$nombre ($talla / $color)"
        tvSku.text = "SKU: ${variante.sku ?: "Sin SKU"}"

        etStock.setText("")
        btnGuardarCambios.isEnabled = false
        etPrecioVenta.setText(String.format(Locale.US, "%.2f", variante.precio_venta ?: 0.0))
        etPrecioCosto.setText(String.format(Locale.US, "%.2f", variante.precio_costo ?: 0.0))

        btnGuardarCambios.setOnClickListener {
            guardarCambios()
        }
        if(stockEsperado==null) cargarStockActual() else btnGuardarCambios.isEnabled=true
    }

    private fun cargarStockActual() {
        val varianteId = variante.id
        if (varianteId == null) {
            etStock.error = "No se pudo identificar la variante"
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val business=BusinessSession.requireId(requireContext())
                val db=DajhoDatabase.getInstance(requireContext())
                val account=SyncManager.ownerFor(business)
                val actual = if(variante.sucursal_id!=null) CatalogRepository.load(business,context=requireContext(),forceRefresh=true).firstOrNull {it.id==varianteId} ?: error("Variante no disponible") else if(!requireContext().hasInternetConnection() || db.hasPending(PendingScope(account,business,PendingResource.STOCK,variante.sucursal_id,varianteId))) db.getVariantes(business).firstOrNull {it.id==varianteId} ?: error("No hay una copia local del producto") else SupabaseModule.client.from("variante")
                    .select(Columns.raw("id,stock_actual")) {
                        filter {
                            eq("id", varianteId)
                        }
                    }
                    .decodeSingle<VarianteDto>()

                val stock = actual.stock_actual
                if (stock == null) {
                    etStock.error = "La variante no tiene stock registrado"
                    return@launch
                }

                stockEsperado = stock
                etStock.setText(stock.toString())
                btnGuardarCambios.isEnabled = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.e("EditarProducto", "Error al consultar stock" + ": " + e.userMessage())
                AppFeedback.makeText(requireContext(), e.userMessage("consultar las existencias del producto"), AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
            }
        }
    }

    private fun guardarCambios() {
        val stockStr = etStock.text.toString().trim()
        val precioVentaStr = etPrecioVenta.text.toString().trim()
        val precioCostoStr = etPrecioCosto.text.toString().trim()

        val nuevoStock = stockStr.toIntOrNull()
        val nuevoPrecioVenta = precioVentaStr.toDoubleOrNull()
        val nuevoPrecioCosto = precioCostoStr.toDoubleOrNull()

        if (nuevoStock == null || nuevoStock < 0 || nuevoPrecioVenta == null || !nuevoPrecioVenta.isFinite() || nuevoPrecioCosto == null || !nuevoPrecioCosto.isFinite() || nuevoPrecioCosto <= 0 || nuevoPrecioVenta < nuevoPrecioCosto) {
            AppFeedback.makeText(requireContext(), "Por favor ingresa valores válidos", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
            return
        }

        val varianteId = variante.id
        if (varianteId == null) {
            AppFeedback.makeText(requireContext(), "No se pudo identificar el producto. Cierra este formulario y ábrelo de nuevo desde Inventario.", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.ERROR).show()
            return
        }

        btnGuardarCambios.isEnabled = false

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                // Actualizar variante localmente (Offline First)
                val negocio = BusinessSession.requireId(requireContext())
                val payload = buildJsonObject {
                    require(variante.sucursal_id==null || BusinessSession.branchFor(negocio)==variante.sucursal_id) {"La sucursal cambió"}
                    put("_sucursal",variante.sucursal_id ?: StockBranchRepository.ensureSelected(requireContext(),negocio).id)
                    put("p_negocio", negocio)
                    put("p_variante", varianteId)
                    put("p_stock_esperado", requireNotNull(stockEsperado))
                    put("p_stock", nuevoStock)
                    put("p_costo", Money.json(Money.amount(precioCostoStr)))
                    put("p_precio", Money.json(Money.amount(precioVentaStr)))
                    put("p_motivo", "Conteo físico desde inventario")
                    put("p_minimo",Money.json(Money.amount(priceMinimum.text.toString())))
                    put("p_stock_minimo",stockMinimum.text.toString().toIntOrNull() ?: error("El stock mínimo debe ser entero"))
                }

                DajhoDatabase.getInstance(requireContext()).saveVariantEditLocal(negocio,SyncManager.ownerFor(negocio),payload,editRequest)
                SyncManager.notifyChanged();SyncManager.triggerSync(requireContext())

                AppFeedback.makeText(requireContext(), getString(R.string.sync_product_saved), AppFeedback.LENGTH_SHORT, AppFeedback.Kind.SUCCESS).show()

                // Notificar al InventarioFragment para refrescar la lista
                parentFragmentManager.setFragmentResult(
                    "request_inventario_actualizado",
                    bundleOf("actualizado" to true)
                )

                dismiss()

            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.e("EditarProducto", "Error al actualizar producto" + ": " + e.userMessage())
                btnGuardarCambios.isEnabled = true
                AppFeedback.makeText(requireContext(), e.userMessage("actualizar el producto"), AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
            }
        }
    }

    override fun onCreateDialog(state:Bundle?):Dialog=(super.onCreateDialog(state) as BottomSheetDialog).also {expandRetailDialog(it)}
}
