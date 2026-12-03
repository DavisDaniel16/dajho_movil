package com.example.dajho

import android.app.Application
import android.content.res.Configuration
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.google.android.material.card.MaterialCardView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class)
class HomeAccessCardTest {
    private val ids=listOf(R.id.cardCatalog,R.id.cardClients,R.id.cardProviders,R.id.cardCash,R.id.cardExpenses,R.id.cardDebts)
    private fun context(night:Boolean):android.content.Context {
        val app=RuntimeEnvironment.getApplication()
        val config=Configuration(app.resources.configuration).apply {
            uiMode=(uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if(night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
        return ContextThemeWrapper(app.createConfigurationContext(config),R.style.Theme_DAJHO)
    }

    @Test fun managementCardsUseTheSameNeutralSurfaceInBothThemes() {
        for(night in listOf(false,true)) {
            val context=context(night)
            val root=LayoutInflater.from(context).inflate(R.layout.fragment_home,null,false)
            val surface=ContextCompat.getColor(context,R.color.surface)
            val outline=ContextCompat.getColor(context,R.color.outline_variant)
            for(id in ids) {
                val card=root.findViewById<MaterialCardView>(id)
                assertEquals("Neutral background for $id",surface,card.cardBackgroundColor.defaultColor)
                assertEquals("Neutral outline for $id",outline,card.strokeColorStateList!!.defaultColor)
                assertFalse(card.isSelected)
                assertFalse(card.isActivated)
                assertFalse(card.isCheckable)
                assertFalse(card.isChecked)
                assertTrue("Keyboard access for $id",card.isFocusable)
                assertTrue("Click target for $id",card.isClickable)
                val content=card.getChildAt(0) as ViewGroup
                val icon=content.getChildAt(0) as ImageView
                assertNotNull(icon.drawable)
                val title=content.getChildAt(1) as TextView
                assertTrue(ColorUtils.calculateContrast(title.currentTextColor,surface)>=4.5)
            }
        }
    }

    @Test fun interactionColorsDoNotTreatSelectedOrActivatedAsPersistentSelection() {
        for(night in listOf(false,true)) {
            val context=context(night)
            val root=LayoutInflater.from(context).inflate(R.layout.fragment_home,null,false)
            val surface=ContextCompat.getColor(context,R.color.surface)
            val primary=ContextCompat.getColor(context,R.color.primary)
            val focus=ContextCompat.getColor(context,R.color.on_surface)
            val outline=ContextCompat.getColor(context,R.color.outline_variant)
            for(id in ids) {
                val card=root.findViewById<MaterialCardView>(id)
                val selected=intArrayOf(android.R.attr.state_enabled,android.R.attr.state_selected,android.R.attr.state_activated)
                assertEquals(surface,card.cardBackgroundColor.getColorForState(selected,0))
                assertEquals(outline,card.strokeColorStateList!!.getColorForState(selected,0))
                val focused=intArrayOf(android.R.attr.state_enabled,android.R.attr.state_focused)
                val pressed=intArrayOf(android.R.attr.state_enabled,android.R.attr.state_pressed)
                assertEquals(focus,card.strokeColorStateList!!.getColorForState(focused,0))
                assertTrue(ColorUtils.calculateContrast(focus,surface)>=3.0)
                assertEquals(primary,card.strokeColorStateList!!.getColorForState(pressed,0))
                assertNotNull(card.rippleColor)
            }
        }
    }
}
