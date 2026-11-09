package com.example.dajho

import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SpatialThemeTest {
    @Test fun newScreensUseDajhoColorsInLightMode() = verify(Configuration.UI_MODE_NIGHT_NO)
    @Test fun newScreensUseDajhoColorsInDarkMode() = verify(Configuration.UI_MODE_NIGHT_YES)

    private fun verify(night: Int) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val base = instrumentation.targetContext
            val config = Configuration(base.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
            }
            val context = ContextThemeWrapper(base.createConfigurationContext(config), R.style.Theme_DAJHO)
            val inflater = LayoutInflater.from(context)
            listOf(R.layout.fragment_provider_map, R.layout.fragment_shelves, R.layout.fragment_shelf_ar).forEach { layout ->
                val screen = inflater.inflate(layout, FrameLayout(context), false)
                assertEquals(ContextCompat.getColor(context, R.color.bg_app), (screen.background as ColorDrawable).color)
                assertEquals(ContextCompat.getColor(context, R.color.text_primary),
                    screen.findViewById<TextView>(R.id.spatialHeaderTitle).currentTextColor)
            }
            val map = inflater.inflate(R.layout.fragment_provider_map, FrameLayout(context), false)
            val button = map.findViewById<MaterialButton>(R.id.btnMapSave)
            button.isEnabled = true
            assertEquals(ContextCompat.getColor(context, R.color.sale_action),
                button.backgroundTintList!!.getColorForState(button.drawableState, 0))
            button.isEnabled = false
            assertEquals(ContextCompat.getColor(context, R.color.divider_color),
                button.backgroundTintList!!.getColorForState(button.drawableState, 0))
            val shelf = inflater.inflate(R.layout.item_shelf, FrameLayout(context), false) as MaterialCardView
            assertEquals(ContextCompat.getColor(context, R.color.card_bg), shelf.cardBackgroundColor.defaultColor)
        }
    }
}
