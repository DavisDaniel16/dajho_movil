package com.example.dajho

import kotlinx.serialization.json.*
import android.app.Application
import android.content.res.Configuration
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.graphics.ColorUtils
import com.google.android.material.button.MaterialButton
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class CheckoutLayoutTest {
    private fun context(night:Boolean):android.content.Context {
        val base=RuntimeEnvironment.getApplication()
        val config=Configuration(base.resources.configuration).apply {
            uiMode=(uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if(night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            fontScale=1.3f
        }
        return ContextThemeWrapper(base.createConfigurationContext(config),R.style.Theme_DAJHO)
    }
    private fun named(root:View,name:String):View? =
        root.findViewById(root.resources.getIdentifier(name,"id",root.context.packageName))

    @Test fun cartQuantitySymbolsAreReadableInBothThemes() {
        for(night in listOf(false,true)) {
            val root=LayoutInflater.from(context(night)).inflate(R.layout.item_carrito,null,false)
            for((id,symbol) in listOf(R.id.btnMas to "+",R.id.btnMenos to "−")) {
                val button=root.findViewById<MaterialButton>(id)
                assertEquals(symbol,button.text.toString())
                val background=requireNotNull(button.backgroundTintList).getColorForState(button.drawableState,0)
                assertTrue("Contraste de $symbol en tema oscuro=$night",
                    ColorUtils.calculateContrast(button.currentTextColor,background)>=4.5)
            }
        }
    }

    @Test fun checkoutOffersExactlyFourConsistentPaymentOptions() {
        for(night in listOf(false,true)) {
            val root=LayoutInflater.from(context(night)).inflate(R.layout.bottom_sheet_cobro,null,false)
            val names=listOf("btnEfectivo","btnTransferencia","btnFiado","btnPagoCombinado")
            val buttons=names.map {name ->
                assertNotNull("Falta método de pago $name",named(root,name))
                named(root,name) as MaterialButton
            }
            assertEquals(listOf("Efectivo","Transferencia","Fiado","Pago combinado"),buttons.map {it.text.toString()})
            assertTrue(buttons.all {it.icon!=null})
            assertEquals(1,buttons.map {it.minHeight}.distinct().size)
            assertTrue(buttons.all {it.minHeight>=48*root.resources.displayMetrics.density})
        }
    }

    @Test fun methodsShowOnlyTheirOwnFieldsAndSelectedColorsKeepContrast() {
        for(night in listOf(false,true)) {
            val root=LayoutInflater.from(context(night)).inflate(R.layout.bottom_sheet_cobro,null,false)
            val ui=CheckoutPaymentUi(root)
            val panels=listOf(R.id.layoutEfectivo,R.id.layoutReferencia,R.id.layoutFiado,R.id.layoutPagoCombinado)
            val methods=listOf("Efectivo","Transferencia","Fiado","Mixto","QR")
            val selected=listOf(R.id.btnEfectivo,R.id.btnTransferencia,R.id.btnFiado,R.id.btnPagoCombinado,R.id.btnTransferencia)
            for((index,method) in methods.withIndex()) {
                ui.show(method)
                val active=if(method=="QR") 1 else index
                panels.forEachIndexed {i,id -> assertEquals(if(i==active) View.VISIBLE else View.GONE,root.findViewById<View>(id).visibility)}
                val button=root.findViewById<MaterialButton>(selected[index])
                assertTrue(button.isChecked)
                val background=requireNotNull(button.backgroundTintList).getColorForState(button.drawableState,0)
                assertTrue(ColorUtils.calculateContrast(button.currentTextColor,background)>=4.5)
            }
            ui.customer(null,true)
            assertTrue(root.findViewById<TextView>(R.id.btnSeleccionarCliente).text.contains("obligatorio"))
            ui.customer("Ana",true)
            assertEquals("Cliente: Ana",root.findViewById<TextView>(R.id.btnSeleccionarCliente).text.toString())
        }
    }

    @Test fun historicQrPaymentKeepsItsBackendCodeAndReference() {
        val qr=PaymentPart("qr","10.00","HISTORICO-QR")
        val result=PaymentDraft.validate(java.math.BigDecimal.TEN,listOf(qr),null)
        assertEquals("qr",result[0].jsonObject["metodo"]!!.jsonPrimitive.content)
        assertEquals("HISTORICO-QR",result[0].jsonObject["referencia"]!!.jsonPrimitive.content)
        assertEquals("Transferencia (QR)",CheckoutPaymentUi.paymentLabel(qr.method))
    }

    @Test fun totalAndConfirmationStayOutsideTheScrollableFormOnNarrowScreens() {
        for(night in listOf(false,true)) {
            val root=LayoutInflater.from(context(night)).inflate(R.layout.bottom_sheet_cobro,null,false)
            val footer=named(root,"checkoutFooter")
            val scroll=named(root,"checkoutScroll")
            assertNotNull("El total necesita un pie fijo",footer)
            assertNotNull(scroll)
            val density=root.resources.displayMetrics.density
            val width=(320*density).toInt();val height=(640*density).toInt()
            root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY))
            root.layout(0,0,width,height)
            assertTrue(requireNotNull(footer).top>=requireNotNull(scroll).bottom)
            assertTrue(footer.bottom<=root.height)
            assertSame(footer,root.findViewById<TextView>(R.id.tvTotalFinal).parent.parent)
            assertSame(footer,root.findViewById<View>(R.id.btnConfirmarVenta).parent)
        }
    }
}
