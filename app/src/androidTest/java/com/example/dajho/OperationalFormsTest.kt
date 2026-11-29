package com.example.dajho

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OperationalFormsTest {
    private fun capture(name:String,scenario:ActivityScenario<RestorationHostActivity>,tag:String) {
        val instrumentation=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        scenario.onActivity {activity ->
            val view=activity.supportFragmentManager.findFragmentByTag(tag)!!.requireView()
            assertTrue(view.width>0 && view.height>0)
            val bitmap=android.graphics.Bitmap.createBitmap(view.width,view.height,android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            val file=java.io.File(instrumentation.targetContext.getExternalFilesDir(null),"flow-previews/$name.png")
            file.parentFile?.mkdirs();file.outputStream().use {bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
        }
    }
    private fun views(view:View):List<View> = listOf(view)+if(view is ViewGroup) (0 until view.childCount).flatMap {views(view.getChildAt(it))} else emptyList()
    @Test fun expenseRestoresIdentityReferenceAndInputs() {
        var request=""
        ActivityScenario.launch(RestorationHostActivity::class.java).use {scenario ->
            scenario.onActivity {activity ->
                val sheet=GastoBottomSheet(7);sheet.showNow(activity.supportFragmentManager,"expense")
                sheet.requireView().findViewById<EditText>(R.id.etCategoria).setText("Transporte")
                sheet.requireView().findViewById<EditText>(R.id.etMonto).setText("12.35")
                sheet.requireView().findViewById<EditText>(R.id.etExpenseReference).setText("QR-123")
                val saved=Bundle();sheet.onSaveInstanceState(saved);request=saved.getString("expense_request")!!
            }
            scenario.recreate()
            scenario.onActivity {activity ->
                val sheet=activity.supportFragmentManager.findFragmentByTag("expense") as GastoBottomSheet
                assertEquals("Transporte",sheet.requireView().findViewById<EditText>(R.id.etCategoria).text.toString())
                assertEquals("12.35",sheet.requireView().findViewById<EditText>(R.id.etMonto).text.toString())
                assertEquals("QR-123",sheet.requireView().findViewById<EditText>(R.id.etExpenseReference).text.toString())
                val saved=Bundle();sheet.onSaveInstanceState(saved);assertEquals(request,saved.getString("expense_request"))
            }
            capture("gasto",scenario,"expense")
        }
    }
    @Test fun checkoutRestoresIdentityAndTransferReferenceWithSimplifiedFields() {
        var request=""
        ActivityScenario.launch(RestorationHostActivity::class.java).use {scenario ->
            scenario.onActivity {activity ->
                val sheet=CobroBottomSheet(10.0,listOf(ItemCarritoDto(VarianteDto(id=1,precio_venta=10.0,stock_actual=2))))
                sheet.showNow(activity.supportFragmentManager,"checkout")
                sheet.requireView().findViewById<View>(R.id.btnTransferencia).performClick()
                sheet.requireView().findViewById<EditText>(R.id.etReferencia).setText("QR-HISTORICO-123")
                assertNull(sheet.requireView().findViewById<View>(R.id.etNotaFisica))
                val saved=Bundle();sheet.onSaveInstanceState(saved);request=saved.getString("sale_request")!!
            }
            scenario.recreate()
            scenario.onActivity {activity ->
                val sheet=activity.supportFragmentManager.findFragmentByTag("checkout") as CobroBottomSheet
                val saved=Bundle();sheet.onSaveInstanceState(saved)
                assertEquals(request,saved.getString("sale_request"));assertEquals("Transferencia",saved.getString("metodo"))
                assertEquals("QR-HISTORICO-123",sheet.requireView().findViewById<EditText>(R.id.etReferencia).text.toString())
                assertNull(sheet.requireView().findViewById<View>(R.id.etNotaFisica))
                assertEquals(View.VISIBLE,sheet.requireView().findViewById<View>(R.id.layoutReferencia).visibility)
                assertFalse(views(sheet.requireView()).filterIsInstance<com.google.android.material.button.MaterialButton>().any {it.text.toString()=="QR"})
                val qr=sheet.requireView().findViewById<com.google.android.material.button.MaterialButton>(R.id.btnTransferencia)
                assertTrue("El método seleccionado debe mantener contraste legible",androidx.core.graphics.ColorUtils.calculateContrast(qr.currentTextColor,qr.backgroundTintList!!.defaultColor)>=4.5)
            }
            capture("cobro-transferencia",scenario,"checkout")
        }
    }
    @Test fun freeCheckoutDisplaysAmountWithoutInventoryAndDebtSheetOpensSafely() {
        ActivityScenario.launch(RestorationHostActivity::class.java).use {scenario ->
            scenario.onActivity {activity ->
                val sheet=CobroBottomSheet(12.5,emptyList()).apply {requireArguments().putString("free_concept","Servicio")}
                sheet.showNow(activity.supportFragmentManager,"free")
                assertEquals("$12.50",sheet.requireView().findViewById<TextView>(R.id.tvTotalFinal).text.toString())
                assertFalse(sheet.requireView().findViewById<View>(R.id.etDescuento).isEnabled)
                sheet.dismissNow()
                val debt=DeudasDetalleBottomSheet("Cliente",listOf(DeudaDto(id=1,cliente_id=2,saldo=5.0,monto_original=10.0)))
                debt.showNow(activity.supportFragmentManager,"debt")
                assertEquals("$5.00",debt.requireView().findViewById<TextView>(R.id.tvTotalDeuda).text.toString())
            }
        }
    }
    @Test fun inventoryMinimumFieldsRetainEditsOnRecreation() {
        ActivityScenario.launch(RestorationHostActivity::class.java).use {scenario ->
            scenario.onActivity {activity ->
                val sheet=EditarProductoBottomSheet(VarianteDto(id=9,stock_actual=10,stock_minimo=1,precio_venta=10.0,precio_costo=2.0,precio_minimo=3.0))
                sheet.showNow(activity.supportFragmentManager,"variant")
                sheet.requireView().findViewById<EditText>(R.id.etVariantMinimum).setText("4.25")
                sheet.requireView().findViewById<EditText>(R.id.etVariantStockMinimum).setText("5")
            }
            scenario.recreate()
            scenario.onActivity {activity ->
                val sheet=activity.supportFragmentManager.findFragmentByTag("variant")!!
                assertEquals("4.25",sheet.requireView().findViewById<EditText>(R.id.etVariantMinimum).text.toString())
                assertEquals("5",sheet.requireView().findViewById<EditText>(R.id.etVariantStockMinimum).text.toString())
            }
        }
    }
}
