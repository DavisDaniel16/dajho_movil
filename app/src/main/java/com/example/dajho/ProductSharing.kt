package com.example.dajho

import android.content.Intent
import androidx.fragment.app.Fragment
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal suspend fun Fragment.shareProduct(business:Long,variant:VarianteDto) {
    val owner=SyncManager.ownerFor(business)
    require(variant.producto?.visible_catalogo!=false) {"Esta ficha está oculta del catálogo"}
    val context=requireContext();val files=mutableListOf<android.net.Uri>()
    for(path in variant.producto?.imagenes.orEmpty()) {
        val source=ProductMediaService.image(context,owner,business,path)
        val copy=withContext(Dispatchers.IO) {File(context.cacheDir,"shared-products").apply {mkdirs()}.let {directory ->File(directory,"${variant.producto_id}-${path.substringAfterLast('/')}").also {source.copyTo(it,true)}}}
        files.add(FileProvider.getUriForFile(context,"${context.packageName}.fileprovider",copy))
    }
    require(BusinessSession.selectedId==business && SyncManager.ownerFor(business)==owner) {"El negocio o la cuenta cambiaron"}
    val text="${variant.producto?.nombre ?: "Producto"}\n${variant.producto?.descripcion.orEmpty()}\n${listOfNotNull(variant.talla,variant.color).filter {it.isNotBlank()}.joinToString(" / ")}\nPrecio: $${Money.decimal(variant.precio_venta ?: 0.0)}\nSKU: ${variant.sku.orEmpty()}".trim()
    val intent=Intent(if(files.size>1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND).apply {
        type=if(files.isEmpty()) "text/plain" else "image/webp";putExtra(Intent.EXTRA_TEXT,text)
        if(files.size==1) putExtra(Intent.EXTRA_STREAM,files.single()) else if(files.isNotEmpty()) putParcelableArrayListExtra(Intent.EXTRA_STREAM,ArrayList(files))
        if(files.isNotEmpty()) {addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);clipData=android.content.ClipData.newUri(context.contentResolver,"Fotos del producto",files.first()).apply {files.drop(1).forEach {addItem(android.content.ClipData.Item(it))}}}
    }
    startActivity(Intent.createChooser(intent,"Compartir ficha del producto"))
}
