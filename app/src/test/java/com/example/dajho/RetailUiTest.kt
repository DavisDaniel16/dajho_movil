package com.example.dajho

import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf
import android.os.Looper
import kotlinx.serialization.encodeToString

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class,qualifiers="w360dp-h800dp")
class RetailUiTest {
    private fun host(block:(AppCompatActivity)->Unit) {
        val controller=Robolectric.buildActivity(AppCompatActivity::class.java);controller.get().setTheme(R.style.Theme_DAJHO);val activity=controller.setup().visible().get()
        try {block(activity)} finally {controller.pause().stop().destroy();BusinessSession.clear()}
    }
    private fun measure(view:View,height:Int=700) {view.measure(View.MeasureSpec.makeMeasureSpec(360.retailDp,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height.retailDp,View.MeasureSpec.EXACTLY));view.layout(0,0,view.measuredWidth,view.measuredHeight)}
    private fun texts(view:View):List<TextView> = (if(view is TextView) listOf(view) else emptyList()) + if(view is ViewGroup) (0 until view.childCount).flatMap {texts(view.getChildAt(it))} else emptyList()
    @Test fun existingProductAndSaleFormsInflateWithFixedActions()=host {activity ->
        val variant=VarianteDto(id=11,sku="ZAP-38",stock_actual=5,precio_costo=10.0,precio_venta=20.0,producto=ProductoSimpleDto(nombre="Zapato"))
        listOf(NuevoProductoBottomSheet() to R.id.btnCrearProducto,EditarProductoBottomSheet(variant) to R.id.btnGuardarCambios,CobroBottomSheet(20.0,listOf(ItemCarritoDto(variant))) to R.id.btnConfirmarVenta).forEach {(sheet,action) ->
            sheet.showNow(activity.supportFragmentManager,"probe");shadowOf(Looper.getMainLooper()).idle();val root=sheet.requireView();measure(root,360)
            val button=root.findViewById<View>(action);assertTrue(button.isShown);assertTrue(button.height>=48.retailDp)
            val location=IntArray(2);val rootPosition=IntArray(2);button.getLocationOnScreen(location);root.getLocationOnScreen(rootPosition);assertTrue(location[1]+button.height<=rootPosition[1]+root.height)
            sheet.dismissNow()
        }
    }
    @Test fun payableExpenseHasNoPaymentFieldsAndRestoresDraft()=host {activity ->
        val sheet=GastoBottomSheet(7).apply {requireArguments().putBoolean("unpaid",true)};sheet.showNow(activity.supportFragmentManager,"expense");shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Guardar cuenta por pagar",sheet.requireView().findViewById<TextView>(R.id.btnGuardarGasto).text.toString())
        assertFalse(sheet.requireView().findViewById<View>(R.id.etExpenseReference).isShown)
        sheet.requireView().findViewById<android.widget.EditText>(R.id.etMonto).setText("123.45")
        val saved=activity.supportFragmentManager.saveFragmentInstanceState(sheet);sheet.dismissNow()
        val restored=GastoBottomSheet(7).apply {setInitialSavedState(saved)};restored.showNow(activity.supportFragmentManager,"restored");shadowOf(Looper.getMainLooper()).idle()
        assertEquals("123.45",restored.requireView().findViewById<TextView>(R.id.etMonto).text.toString());assertEquals("Guardar cuenta por pagar",restored.requireView().findViewById<TextView>(R.id.btnGuardarGasto).text.toString())
    }
    @Test @Config(qualifiers="w360dp-h800dp-night") fun calculatorSupportsNightThemeAndComputesRealMargin()=host {activity ->
        val sheet=PriceCalculatorSheet.create("60.00","result");sheet.showNow(activity.supportFragmentManager,"calc");measure(sheet.requireView())
        sheet.requireView().findViewById<android.widget.EditText>(R.id.retailPricePercent).setText("40")
        assertTrue(texts(sheet.requireView()).any {it.text.contains("Precio: $100.00")})
        assertTrue(texts(sheet.requireView()).any {it.text.toString()=="Usar este precio" && it.isEnabled})
    }
    @Test fun recycledVariantEditorsOnlyChangeTheCurrentlyBoundRow()=host {activity ->
        val rows=mutableListOf(VarianteInputDto(talla="38",precioVenta="20"),VarianteInputDto(talla="40",precioVenta="25"));val adapter=VarianteInputAdapter(rows) {}
        val holder=adapter.onCreateViewHolder(android.widget.FrameLayout(activity),0);adapter.onBindViewHolder(holder,0);adapter.onBindViewHolder(holder,1);holder.etTalla.setText("42")
        assertEquals("38",rows[0].talla);assertEquals("20",rows[0].precioVenta);assertEquals("42",rows[1].talla)
    }
    @Test fun productDescriptionVisibilityAndCalculatorFieldsSurviveRecreation()=host {activity ->
        val variant=VarianteDto(id=11,producto_id=1,producto=ProductoSimpleDto(id=1,nombre="Botín",descripcion="Cuero",visible_catalogo=false))
        val sheet=ProductContentSheet.create(7,variant);sheet.showNow(activity.supportFragmentManager,"content");shadowOf(Looper.getMainLooper()).idle()
        sheet.requireView().findViewById<android.widget.EditText>(R.id.retailProductDescription).setText("Cuero suave")
        val saved=activity.supportFragmentManager.saveFragmentInstanceState(sheet);sheet.dismissNow()
        val restored=ProductContentSheet.create(7,variant).apply {setInitialSavedState(saved)};restored.showNow(activity.supportFragmentManager,"content2");shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Cuero suave",restored.requireView().findViewById<TextView>(R.id.retailProductDescription).text.toString());assertFalse(restored.requireView().findViewById<android.widget.CheckBox>(R.id.retailProductVisible).isChecked)
    }
    @Test fun footerStaysReachableWithLargeTextAndReducedFormHeight()=host {activity ->
        val config=android.content.res.Configuration(activity.resources.configuration).apply {fontScale=1.6f}
        @Suppress("DEPRECATION") activity.resources.updateConfiguration(config,activity.resources.displayMetrics)
        val sheet=PriceCalculatorSheet.create("10.00","result");sheet.showNow(activity.supportFragmentManager,"large");val root=sheet.requireView();measure(root,340)
        val button=texts(root).first {it.text.toString()=="Usar este precio"};assertTrue(button.height>=48.retailDp)
        val buttonLocation=IntArray(2);val rootLocation=IntArray(2);button.getLocationOnScreen(buttonLocation);root.getLocationOnScreen(rootLocation)
        assertTrue(buttonLocation[1]>=rootLocation[1]);assertTrue(buttonLocation[1]+button.height<=rootLocation[1]+root.height)
    }

}
