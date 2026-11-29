package com.example.dajho

import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SpatialNavigationTest {
    @Test fun ownerCanSelectQrWithoutShowingShelvesOrLosingProviderMap() = verifyMenu(owner=true)
    @Test fun sellerCanSelectQrWithoutShowingShelvesOrOwnerEditingModules() = verifyMenu(owner=false)

    private fun verifyMenu(owner:Boolean) {
        ActivityScenario.launch(RestorationHostActivity::class.java).use { scenario ->
            scenario.onActivity { host ->
                GestionNegocioBottomSheet(owner).showNow(host.supportFragmentManager,"spatial_menu")
            }
            scenario.recreate()
            scenario.onActivity { host ->
                val sheet=host.supportFragmentManager.findFragmentByTag("spatial_menu")!!
                val container=sheet.requireView().findViewById<LinearLayout>(R.id.layoutModulosContainer)
                val cards=(0 until container.childCount).map {container.getChildAt(it)}
                fun title(card:View)=card.findViewById<TextView>(R.id.tvTituloModulo).text.toString()
                assertTrue("El acceso QR debe conservarse",cards.any {title(it)=="Consultar producto"})
                assertEquals(owner,cards.any {title(it)=="Mapa de proveedores"})
                assertEquals(owner,cards.any {title(it)=="Proveedores"})
                var result:String?=null
                host.supportFragmentManager.setFragmentResultListener(GestionNegocioBottomSheet.RESULTADO_MODULO,host) {_,data ->
                    result=data.getString(GestionNegocioBottomSheet.CLAVE_MODULO)
                }
                val shelves=cards.firstOrNull {title(it)=="Estanterías y realidad aumentada"}
                assertNull("Las estanterías están fuera del alcance",shelves)
                val qr=cards.firstOrNull {title(it)=="Consultar producto"}
                assertNotNull("El acceso QR debe conservarse",qr)
                qr!!.findViewById<View>(R.id.cardModulo).performClick()
                assertEquals("producto_qr",result)
            }
        }
    }
}
