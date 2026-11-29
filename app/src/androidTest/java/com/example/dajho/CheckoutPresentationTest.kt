package com.example.dajho

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class CheckoutPresentationTest {
    private fun show(host:RestorationHostActivity):CobroBottomSheet =
        CobroBottomSheet(20.0,listOf(ItemCarritoDto(VarianteDto(
            id=-999,precio_venta=20.0,stock_actual=2,
            producto=ProductoSimpleDto(nombre="Producto solo prueba")),1)))
            .also {it.showNow(host.supportFragmentManager,"checkout")}

    @Test fun realSheetRecalculatesCashAndOnlyShowsSelectedPaymentFields() {
        ActivityScenario.launch(RestorationHostActivity::class.java).use {scenario ->
            scenario.onActivity {host ->
                val root=show(host).requireView()
                root.findViewById<TextInputEditText>(R.id.etMontoRecibido).setText("25")
                assertEquals("Cambio: $5.00",root.findViewById<TextView>(R.id.tvCambio).text.toString())
                root.findViewById<TextInputEditText>(R.id.etDescuento).setText("2")
                assertEquals("$18.00",root.findViewById<TextView>(R.id.tvTotalFinal).text.toString())
                assertEquals("Cambio: $7.00",root.findViewById<TextView>(R.id.tvCambio).text.toString())
                val panels=listOf(R.id.layoutEfectivo,R.id.layoutReferencia,R.id.layoutFiado,R.id.layoutPagoCombinado)
                listOf(R.id.btnEfectivo,R.id.btnTransferencia,R.id.btnFiado,R.id.btnPagoCombinado).forEachIndexed {index,id ->
                    root.findViewById<View>(id).performClick()
                    panels.forEachIndexed {panel,viewId ->
                        assertEquals(if(panel==index) View.VISIBLE else View.GONE,root.findViewById<View>(viewId).visibility)
                    }
                    assertTrue(root.findViewById<MaterialButton>(id).isChecked)
                }
                root.findViewById<View>(R.id.btnFiado).performClick()
                assertTrue(root.findViewById<TextView>(R.id.btnSeleccionarCliente).text.contains("obligatorio"))
                assertNull(root.findViewById<View>(R.id.etNotaFisica))
                assertNull(root.findViewById<View>(R.id.etBuyerIdentification))
                assertNull(root.findViewById<View>(R.id.retailSaleNote))
            }
        }
    }

    @Test fun recreationPreservesUuidAutomaticDateTransferReferenceAndDiscount() {
        val before=Bundle()
        ActivityScenario.launch(RestorationHostActivity::class.java).use {scenario ->
            scenario.onActivity {host ->
                val sheet=show(host);val root=sheet.requireView()
                root.findViewById<View>(R.id.btnTransferencia).performClick()
                root.findViewById<TextInputEditText>(R.id.etReferencia).setText("PRUEBA-123")
                root.findViewById<TextInputEditText>(R.id.etDescuento).setText("2")
                sheet.onSaveInstanceState(before)
            }
            scenario.recreate()
            scenario.onActivity {host ->
                val sheet=host.supportFragmentManager.findFragmentByTag("checkout") as CobroBottomSheet
                val root=sheet.requireView();val after=Bundle();sheet.onSaveInstanceState(after)
                assertEquals(before.getString("sale_request"),after.getString("sale_request"))
                assertEquals(before.getString("sale_date"),after.getString("sale_date"))
                assertTrue(root.findViewById<MaterialButton>(R.id.btnTransferencia).isChecked)
                assertEquals("PRUEBA-123",root.findViewById<TextInputEditText>(R.id.etReferencia).text.toString())
                assertEquals("$18.00",root.findViewById<TextView>(R.id.tvTotalFinal).text.toString())
            }
        }
    }

    @Test fun keyboardLeavesEntireTitleTotalAndConfirmationVisible() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        ActivityScenario.launch(RestorationHostActivity::class.java).use {scenario ->
            scenario.onActivity {host -> show(host) }
            instrumentation.waitForIdleSync()
            scenario.onActivity { host ->
                val sheet=host.supportFragmentManager.findFragmentByTag("checkout") as CobroBottomSheet
                val input=sheet.requireView().findViewById<TextInputEditText>(R.id.etMontoRecibido)
                input.post {
                    input.requestFocus()
                    androidx.core.view.WindowCompat.getInsetsController(sheet.requireDialog().window!!,input)
                        .show(WindowInsetsCompat.Type.ime())
                }
            }
            var keyboardVisible=false
            for(attempt in 0 until 40) {
                instrumentation.waitForIdleSync()
                scenario.onActivity {host ->
                    val root=(host.supportFragmentManager.findFragmentByTag("checkout") as CobroBottomSheet).requireView()
                    keyboardVisible=ViewCompat.getRootWindowInsets(root)?.isVisible(WindowInsetsCompat.Type.ime())==true
                }
                if(keyboardVisible) break
                android.os.SystemClock.sleep(100)
            }
            assertTrue("El teclado debe abrirse para comprobar los insets",keyboardVisible)
            // Wait for the IME animation, not for a network operation.
            android.os.SystemClock.sleep(350)
            scenario.onActivity {host ->
                val root=(host.supportFragmentManager.findFragmentByTag("checkout") as CobroBottomSheet).requireView()
                val visible=Rect();root.getWindowVisibleDisplayFrame(visible)
                for(id in listOf(R.id.checkoutTitle,R.id.tvTotalFinal,R.id.btnConfirmarVenta)) {
                    val target=root.findViewById<View>(id);val bounds=Rect()
                    assertTrue(target.getGlobalVisibleRect(bounds))
                    assertEquals("Control recortado: $id",target.height,bounds.height())
                    assertTrue("Control bajo el teclado: $id",bounds.bottom<=visible.bottom)
                }
            }
        }
    }

    @Test fun lightAndDarkRenderedPaymentControlsHaveReadableSymbolsAndLabels() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        for(night in listOf(false,true)) {
            ActivityScenario.launch(RestorationHostActivity::class.java).use {scenario ->
                scenario.onActivity {host ->
                    val config=Configuration(host.resources.configuration).apply {
                        uiMode=(uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                            if(night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                    }
                    val context=ContextThemeWrapper(host.createConfigurationContext(config),R.style.Theme_DAJHO)
                    val root=LayoutInflater.from(context).inflate(R.layout.bottom_sheet_cobro,null,false)
                    host.setContentView(root)
                    ViewCompat.setOnApplyWindowInsetsListener(root) {view,insets ->
                        val bars=insets.getInsets(WindowInsetsCompat.Type.systemBars())
                        view.setPadding(bars.left,bars.top,bars.right,bars.bottom)
                        insets
                    }
                    ViewCompat.requestApplyInsets(root)
                    CheckoutPaymentUi(root).show("Efectivo")
                    root.findViewById<TextView>(R.id.tvTotalOriginal).text="$20.00"
                    root.findViewById<TextView>(R.id.tvTotalFinal).text="$20.00"
                    for(id in listOf(R.id.btnEfectivo,R.id.btnTransferencia,R.id.btnFiado,R.id.btnPagoCombinado)) {
                        val button=root.findViewById<MaterialButton>(id)
                        val background=requireNotNull(button.backgroundTintList).getColorForState(button.drawableState,0)
                        assertTrue(ColorUtils.calculateContrast(button.currentTextColor,background)>=4.5)
                    }
                    val cart=LayoutInflater.from(context).inflate(R.layout.item_carrito,null,false)
                    for(id in listOf(R.id.btnMas,R.id.btnMenos)) {
                        val button=cart.findViewById<MaterialButton>(id)
                        val background=requireNotNull(button.backgroundTintList).getColorForState(button.drawableState,0)
                        assertTrue(ColorUtils.calculateContrast(button.currentTextColor,background)>=4.5)
                    }
                }
                instrumentation.waitForIdleSync()
                val bitmap=instrumentation.uiAutomation.takeScreenshot()
                assertNotNull(bitmap)
                val file=File(instrumentation.targetContext.getExternalFilesDir(null),
                    if(night) "checkout-dark.png" else "checkout-light.png")
                FileOutputStream(file).use {requireNotNull(bitmap).compress(Bitmap.CompressFormat.PNG,100,it)}
                bitmap?.recycle()
            }
        }
    }
}
