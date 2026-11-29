package com.example.dajho

import android.app.Application
import android.content.res.Configuration
import android.view.LayoutInflater
import android.view.View
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.content.ContextCompat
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
class SaleDetailLayoutTest {
    @Test fun exportsFitSmallScreensAndHaveReadableNeutralColorsInBothThemes() {
        for(night in listOf(false,true)) {
            val base=RuntimeEnvironment.getApplication()
            val config=Configuration(base.resources.configuration).apply {
                uiMode=(uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if(night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                fontScale=1.3f
            }
            val context=ContextThemeWrapper(base.createConfigurationContext(config),R.style.Theme_DAJHO)
            val root=LayoutInflater.from(context).inflate(R.layout.bottom_sheet_detalle_venta,null,false)
            val density=root.resources.displayMetrics.density
            val width=(320*density).toInt();val height=(540*density).toInt()
            root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY))
            root.layout(0,0,width,height)
            val actions=listOf(R.id.saleDetailPrint,R.id.saleDetailPdf,R.id.saleDetailImage,R.id.saleDetailExcel).map {
                root.findViewById<MaterialButton>(it)
            }
            assertTrue(actions.all { it.width>0 && it.right<=width && it.icon!=null })
            assertEquals(1,actions.map {it.height}.distinct().size)
            for(button in actions) {
                val background=requireNotNull(button.backgroundTintList).getColorForState(button.drawableState,0)
                assertTrue(ColorUtils.calculateContrast(button.currentTextColor,background)>=4.5)
            }
            assertTrue(ColorUtils.calculateContrast(
                ContextCompat.getColor(context,R.color.text_primary),
                ContextCompat.getColor(context,R.color.surface))>=4.5)
        }
    }
}
