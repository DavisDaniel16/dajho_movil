package com.example.dajho

import android.graphics.Bitmap
import android.graphics.Rect
import android.view.View
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.button.MaterialButton
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class LoadingAndSaleDetailTest {
    private val instrumentation get()=InstrumentationRegistry.getInstrumentation()
    private fun screenshot(name:String) {
        // Wait only for system window/scroll animations before capturing the compositor.
        android.os.SystemClock.sleep(350)
        instrumentation.waitForIdleSync()
        val bitmap=instrumentation.uiAutomation.takeScreenshot() ?: error("No se pudo capturar la pantalla")
        FileOutputStream(File(instrumentation.targetContext.getExternalFilesDir(null),name)).use {
            bitmap.compress(Bitmap.CompressFormat.PNG,100,it)
        }
        bitmap.recycle()
    }
    @Test fun shimmerStopsWhenHiddenDetachedOrLifecycleStops() {
        ActivityScenario.launch(RestorationHostActivity::class.java).use { scenario ->
            lateinit var skeleton:SkeletonLoadingView
            scenario.onActivity { host ->
                skeleton=SkeletonLoadingView(host).apply {shape=SkeletonLoadingView.Shape.PRODUCT_GRID}
                host.setContentView(skeleton)
            }
            instrumentation.waitForIdleSync()
            scenario.onActivity {
                if(android.animation.ValueAnimator.areAnimatorsEnabled()) assertTrue(skeleton.animating)
                skeleton.visibility=View.GONE
            }
            instrumentation.waitForIdleSync()
            scenario.onActivity {assertFalse(skeleton.animating);skeleton.visibility=View.VISIBLE}
            instrumentation.waitForIdleSync()
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.onActivity {assertFalse(skeleton.animating)}
            scenario.moveToState(Lifecycle.State.RESUMED)
            scenario.onActivity {it.setContentView(android.widget.FrameLayout(it));assertFalse(skeleton.animating)}
        }
    }
    @Test fun longSaleDetailScrollsToConsistentActionsAndRestoresItsExactTotal() {
        for(night in listOf(false,true)) {
            val mode=if(night) "dark" else "light"
            val intent=android.content.Intent(instrumentation.targetContext,RestorationHostActivity::class.java).putExtra("preview_night",night)
            ActivityScenario.launch<RestorationHostActivity>(intent).use { scenario ->
                scenario.onActivity { host ->
                    val lines=(1..24).map { DetalleVentaBalanceDto(2,10.0,VarianteSimpleDto(
                        sku="TEST-$it",talla="M",color="NEGRO",producto=ProductoNombreSimpleDto("Producto de prueba número $it con nombre extenso"))) }
                    val data=SaleDetail("Venta #17",17,"2026-11-27T15:00:00Z","completada",
                        customer="Cliente de prueba",seller="Vendedor de prueba",details=lines,subtotal=480.0,discount=2.0,total=478.0,
                        payments=listOf(SalePayment("efectivo",200.0),SalePayment("qr",278.0,"QR-HISTORICO")))
                    DetalleVentaBottomSheet.create(data,null).showNow(host.supportFragmentManager,"sale-detail")
                }
                instrumentation.waitForIdleSync()
                screenshot("sale-detail-$mode-header.png")
                scenario.onActivity { host ->
                    val root=(host.supportFragmentManager.findFragmentByTag("sale-detail") as DetalleVentaBottomSheet).requireView()
                    assertEquals("Venta #17",root.findViewById<TextView>(R.id.tvTituloDetalleVenta).text.toString())
                    assertEquals("$478.00",root.findViewById<TextView>(R.id.saleDetailTotal).text.toString())
                    root.findViewById<androidx.core.widget.NestedScrollView>(R.id.saleDetailScroll).fullScroll(View.FOCUS_DOWN)
                }
                instrumentation.waitForIdleSync()
                scenario.onActivity { host ->
                    val root=(host.supportFragmentManager.findFragmentByTag("sale-detail") as DetalleVentaBottomSheet).requireView()
                    val actions=listOf(R.id.saleDetailPrint,R.id.saleDetailPdf,R.id.saleDetailImage,R.id.saleDetailExcel).map {
                        root.findViewById<MaterialButton>(it)
                    }
                    val widths=actions.map {it.width}.distinct()
                    assertTrue(widths.size<=2) // one pixel rounding is allowed in weighted columns
                    assertEquals(1,actions.map {it.height}.distinct().size)
                    for(action in actions) {
                        val bounds=Rect()
                        assertTrue("Acción accesible por desplazamiento",action.getGlobalVisibleRect(bounds))
                        assertEquals(action.height,bounds.height())
                        assertTrue(action.height>=48*root.resources.displayMetrics.density)
                        val bg=requireNotNull(action.backgroundTintList).getColorForState(action.drawableState,0)
                        assertTrue(ColorUtils.calculateContrast(action.currentTextColor,bg)>=4.5)
                    }
                }
                screenshot("sale-detail-$mode-actions.png")
                scenario.recreate()
                scenario.onActivity { host ->
                    val root=(host.supportFragmentManager.findFragmentByTag("sale-detail") as DetalleVentaBottomSheet).requireView()
                    assertEquals("$478.00",root.findViewById<TextView>(R.id.saleDetailTotal).text.toString())
                }
            }
        }
    }
    @Test fun initialPlaceholdersRenderForListGridAndMetricsWithoutRealData() {
        for(night in listOf(false,true)) {
            val mode=if(night) "dark" else "light"
            val intent=android.content.Intent(instrumentation.targetContext,RestorationHostActivity::class.java).putExtra("preview_night",night)
            ActivityScenario.launch<RestorationHostActivity>(intent).use { scenario ->
                for(shape in listOf(SkeletonLoadingView.Shape.PRODUCT_LIST,SkeletonLoadingView.Shape.PRODUCT_GRID,SkeletonLoadingView.Shape.DASHBOARD)) {
                    scenario.onActivity { host ->
                        host.setContentView(SkeletonLoadingView(host).apply {this.shape=shape
                            setBackgroundColor(ContextCompat.getColor(context,R.color.background))})
                    }
                    instrumentation.waitForIdleSync()
                    screenshot("skeleton-$mode-${shape.name.lowercase()}.png")
                }
            }
        }
    }
}
