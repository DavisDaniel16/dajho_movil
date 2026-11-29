package com.example.dajho

import android.app.Dialog
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import java.math.BigDecimal

object ProductImageLoader {
    fun load(image:ImageView,business:Long,path:String?,localFile:String?=null) {
        val context=image.context;val owner=BusinessSession.localUserId ?: return
        val key="$owner:$business:$path:$localFile";image.tag=key;image.setImageDrawable(null)
        fun activity(value:android.content.Context):FragmentActivity?=when(value) {is FragmentActivity ->value;is android.content.ContextWrapper ->if(value.baseContext!==value) activity(value.baseContext) else null;else ->null}
        val scope=image.findViewTreeLifecycleOwner()?.lifecycleScope ?: activity(context)?.lifecycleScope ?: return
        scope.launch {try {
            val file=if(localFile!=null) java.io.File(localFile) else ProductMediaService.image(context,owner,business,path ?: return@launch)
            val bitmap=withContext(Dispatchers.IO) {
                val bounds=android.graphics.BitmapFactory.Options().apply {inJustDecodeBounds=true};android.graphics.BitmapFactory.decodeFile(file.path,bounds)
                var sample=1;while(bounds.outWidth/sample>800 || bounds.outHeight/sample>800) sample*=2
                android.graphics.BitmapFactory.decodeFile(file.path,android.graphics.BitmapFactory.Options().apply {inSampleSize=sample})
            }
            if(image.tag==key && BusinessSession.localUserId==owner) image.setImageBitmap(bitmap) else bitmap?.recycle()
        } catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;image.contentDescription="Foto no disponible sin conexión"}}
    }
}
internal class ProductContentEditor(private val fragment:Fragment,private val container:LinearLayout,initial:ProductContent,private val pick:()->Unit,private val busy:(Boolean)->Unit={}) {
    var value:ProductContent=initial;private set
    private val photoRows=LinearLayout(fragment.requireContext()).apply {orientation=LinearLayout.VERTICAL}
    init {
        val descriptionBox=TextInputLayout(fragment.requireContext()).apply {hint="Descripción (material, cuidado y detalles)"}
        descriptionBox.addView(TextInputEditText(descriptionBox.context).apply {id=R.id.retailProductDescription;setText(value.descripcion);minLines=2;maxLines=5;inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE;filters=arrayOf(android.text.InputFilter.LengthFilter(2000));doAfterTextChanged {value=value.copy(descripcion=it.toString())}});container.addView(descriptionBox)
        container.addView(MaterialCheckBox(fragment.requireContext()).apply {id=R.id.retailProductVisible;text="Mostrar en el catálogo que compartes";isChecked=value.visible;setOnCheckedChangeListener {_,checked ->value=value.copy(visible=checked)}})
        container.addView(fragment.retailText("Fotos del producto · máximo 3",18f));container.addView(photoRows)
        container.addView(fragment.retailButton("Agregar fotos") {if(value.photos.size<3) pick() else AppFeedback.makeText(container,"Puedes usar hasta tres fotos por producto.",AppFeedback.LENGTH_SHORT,AppFeedback.Kind.INFO).show()})
        render()
    }
    suspend fun importPhotos(uris:List<Uri>,business:Long,owner:String) {
        require(value.photos.size+uris.size<=3) {"Elige como máximo ${3-value.photos.size} fotos más"}
        busy(true)
        try {
            val photos=uris.map {ProductMediaService.importPhoto(fragment.requireContext(),owner,business,it)}
            value=value.copy(photos=value.photos+photos);render()
        } finally {busy(false)}
    }
    private fun render() {
        photoRows.removeAllViews()
        if(value.photos.isEmpty()) photoRows.addView(fragment.retailText("Agrega fotos para reconocer el modelo y compartir su catálogo.",14f))
        value.photos.forEachIndexed {index,photo ->
            val row=LinearLayout(fragment.requireContext()).apply {orientation=LinearLayout.HORIZONTAL;gravity=android.view.Gravity.CENTER_VERTICAL}
            val image=ImageView(fragment.requireContext()).apply {scaleType=ImageView.ScaleType.CENTER_CROP;contentDescription="Foto ${index+1} del producto"}
            row.addView(image,LinearLayout.LayoutParams(96.retailDp,96.retailDp).apply {setMargins(0,8.retailDp,12.retailDp,8.retailDp)})
            val business=BusinessSession.selectedId
            if(business!=null) ProductImageLoader.load(image,business,photo.remotePath,photo.localFile)
            row.addView(fragment.retailButton("Quitar foto ${index+1}") {value=value.copy(photos=value.photos.filterIndexed {i,_ ->i!=index});render()},LinearLayout.LayoutParams(0,-2,1f));photoRows.addView(row)
        }
    }
}

class ProductContentSheet:BottomSheetDialogFragment() {
    companion object {fun create(business:Long,variant:VarianteDto,readOnly:Boolean=false)=ProductContentSheet().apply {arguments=Bundle().apply {putLong("business",business);putString("variant",ScreenArgs.json.encodeToString(variant));putBoolean("read_only",readOnly)}}}
    private var request=java.util.UUID.randomUUID().toString();private var content:ProductContent?=null;private var owner:String?=null
    private var editor:ProductContentEditor?=null;private lateinit var frame:RetailSheetFrame
    private val picker=registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {uris ->if(uris.isNotEmpty()) viewLifecycleOwner.lifecycleScope.launch {try {editor?.importPhotos(uris,requireArguments().getLong("business"),requireNotNull(owner))} catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;frame.message(e.userMessage("preparar las fotos"),true)}}}
    override fun onCreate(state:Bundle?) {super.onCreate(state);request=state?.getString("content_request") ?: request;content=state?.getString("content_draft")?.let {ScreenArgs.json.decodeFromString(it)};owner=state?.getString("content_owner")}
    override fun onSaveInstanceState(out:Bundle) {super.onSaveInstanceState(out);out.putString("content_request",request);out.putString("content_draft",(editor?.value ?: content)?.let {ScreenArgs.json.encodeToString(it)});out.putString("content_owner",owner)}
    override fun onCreateView(inflater:LayoutInflater,container:ViewGroup?,state:Bundle?):View {frame=RetailSheetFrame(this,"Ficha del producto","Guardar ficha");return frame.root}
    override fun onViewCreated(view:View,state:Bundle?) {
        val business=requireArguments().getLong("business");val variant=ScreenArgs.json.decodeFromString<VarianteDto>(requireArguments().getString("variant")!!);val product=variant.producto
        content=content ?: ProductContent(product?.descripcion.orEmpty(),product?.visible_catalogo ?: true,product?.imagenes.orEmpty().map {ProductPhoto(it.substringAfterLast('/').substringBefore('.'),remotePath=it)})
        frame.fields.addView(retailText(product?.nombre ?: "Producto",20f));frame.fields.addView(retailText("${variant.sku.orEmpty()} · ${listOfNotNull(variant.talla,variant.color).joinToString(" / ")}\nVenta: $${Money.decimal(variant.precio_venta ?: 0.0)} · Stock: ${variant.stock_actual ?: 0}"))
        if(product?.visible_catalogo!=false) frame.fields.addView(retailButton("Compartir ficha y fotos") {viewLifecycleOwner.lifecycleScope.launch {try {shareProduct(business,variant)} catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;frame.message(e.userMessage("compartir el producto"),true)}}})
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val prodId = product?.id ?: variant.producto_id
                if (prodId != null) {
                    val allVars = CatalogRepository.load(business, "", requireContext()).filter { it.producto_id == prodId }
                    if (allVars.isNotEmpty()) {
                        val matrixTitle = retailText("Matriz Talla x Color", 16f)
                        val matrixView = TallaColorMatrixView(requireContext()).apply {
                            renderMatrix(allVars) { selectedVar ->
                                AppFeedback.makeText(requireContext(), "SKU: ${selectedVar.sku.orEmpty()} · Stock: ${selectedVar.stock_actual ?: 0}", AppFeedback.LENGTH_SHORT, AppFeedback.Kind.INFO).show()
                            }
                        }
                        frame.fields.addView(matrixTitle)
                        frame.fields.addView(matrixView)
                    }
                }
            } catch (_: Exception) {}
        }

        val readOnly=requireArguments().getBoolean("read_only")
        if(readOnly) {
            frame.fields.addView(retailText(content!!.descripcion.ifBlank {"Sin descripción"}))
            content!!.photos.forEachIndexed {i,photo ->frame.fields.addView(ImageView(requireContext()).apply {contentDescription="Foto ${i+1} del producto";scaleType=ImageView.ScaleType.FIT_CENTER;layoutParams=LinearLayout.LayoutParams(-1,240.retailDp);ProductImageLoader.load(this,business,photo.remotePath)})}
            frame.save.text="Cerrar";frame.save.setOnClickListener {dismiss()};return
        }
        editor=ProductContentEditor(this,frame.fields,requireNotNull(content),{picker.launch(arrayOf("image/*"))},{busy ->frame.save.isEnabled=!busy})
        frame.save.isEnabled=false
        viewLifecycleOwner.lifecycleScope.launch {try {
            val session=BusinessSession.current(requireContext()) ?: error("Inicia sesión");require(session.negocio_id==business && session.rol=="propietario") {"Solo el propietario puede editar la ficha"}
            val user=SyncManager.ownerFor(business);require(owner==null || owner==user) {"La sesión cambió"};owner=user;frame.save.isEnabled=true
        } catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;frame.message(e.userMessage(),true)}}
        frame.save.setOnClickListener {try {
            require(SyncManager.ownerFor(business)==owner && BusinessSession.selectedId==business) {"El negocio o la sesión cambiaron"}
            val productId=product?.id ?: variant.producto_id ?: error("El producto todavía no está sincronizado")
            ProductMediaService.queue(requireContext(),business,requireNotNull(owner),productId,product?.ficha_version ?: 0,requireNotNull(editor).value,request)
            parentFragmentManager.setFragmentResult("request_inventario_actualizado",Bundle.EMPTY);AppFeedback.makeText(requireContext(),"Ficha guardada. Las fotos se subirán al recuperar conexión.",AppFeedback.LENGTH_LONG,AppFeedback.Kind.PENDING).show();dismiss()
        } catch(e:Exception) {frame.message(e.userMessage("guardar la ficha"),true)}}
    }
    override fun onCreateDialog(state:Bundle?):Dialog=(super.onCreateDialog(state) as BottomSheetDialog).also {expandRetailDialog(it)}
}

class PriceCalculatorSheet:BottomSheetDialogFragment() {
    companion object {fun create(cost:String,resultKey:String)=PriceCalculatorSheet().apply {arguments=Bundle().apply {putString("cost",cost);putString("result",resultKey)}}}
    private var cost="";private var percent="30";private var margin=true;private var price:BigDecimal?=null;private lateinit var frame:RetailSheetFrame;private lateinit var result:android.widget.TextView
    override fun onCreate(state:Bundle?) {super.onCreate(state);cost=state?.getString("calculator_cost") ?: requireArguments().getString("cost").orEmpty();percent=state?.getString("calculator_percent") ?: percent;margin=state?.getBoolean("calculator_margin") ?: true}
    override fun onSaveInstanceState(out:Bundle) {super.onSaveInstanceState(out);out.putString("calculator_cost",cost);out.putString("calculator_percent",percent);out.putBoolean("calculator_margin",margin)}
    override fun onCreateView(inflater:LayoutInflater,container:ViewGroup?,state:Bundle?):View {frame=RetailSheetFrame(this,"Calcular precio","Usar este precio");return frame.root}
    override fun onViewCreated(view:View,state:Bundle?) {
        frame.input("Costo unitario ($)",R.id.retailPriceCost,cost,true).doAfterTextChanged {cost=it.toString();calculate()}
        frame.fields.addView(retailButton(if(margin) "Margen sobre precio de venta" else "Recargo sobre el costo") {}.apply {setOnClickListener {margin=!margin;text=if(margin) "Margen sobre precio de venta" else "Recargo sobre el costo";calculate()}})
        frame.input("Porcentaje deseado (%)",R.id.retailPricePercent,percent,true).doAfterTextChanged {percent=it.toString();calculate()}
        result=retailText("",20f);frame.fields.addView(result);calculate()
        frame.save.setOnClickListener {price?.let {value ->parentFragmentManager.setFragmentResult(requireArguments().getString("result")!!,Bundle().apply {putString("price",value.toPlainString())});dismiss()}}
    }
    private fun calculate() {
        if(!::result.isInitialized) return
        try {val original=Money.amount(cost);val target=Money.amount(percent);val value=PriceCalculator.sellingPrice(original,target,margin);price=value;result.text="Precio: $$value\nUtilidad por unidad: $${PriceCalculator.profit(original,value)}\nMargen: ${PriceCalculator.margin(original,value)} %";frame.message(if(margin) "El margen es la parte del precio de venta que queda después del costo." else "El recargo se calcula sobre el costo del producto.");frame.save.isEnabled=true}
        catch(e:Exception) {price=null;result.text="Completa costo y porcentaje";frame.save.isEnabled=false;frame.message(e.message.orEmpty(),true)}
    }
    override fun onCreateDialog(state:Bundle?):Dialog=(super.onCreateDialog(state) as BottomSheetDialog).also {expandRetailDialog(it)}
}
