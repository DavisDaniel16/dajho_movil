package com.example.dajho

import android.content.res.Configuration
import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeInflationTest {
    @Test fun screensInflateInDarkMode() = assertScreensInflate(Configuration.UI_MODE_NIGHT_YES)
    @Test fun screensInflateInLightMode() = assertScreensInflate(Configuration.UI_MODE_NIGHT_NO)

    @Test fun lightThemeUsesOfficialTreintaCorePalette() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val colors = mapOf(
            R.color.treinta_blue to "#0050BD",
            R.color.treinta_yellow to "#FECB18",
            R.color.treinta_yellow_soft to "#FFF6D6",
            R.color.treinta_ink to "#454D54",
            R.color.treinta_navy to "#1A2732",
            R.color.treinta_bg to "#F5F7FA",
            R.color.treinta_line to "#E4EBF3",
            R.color.treinta_muted to "#67737E",
            R.color.treinta_green to "#159D80",
            R.color.ui_header_bg to "#FECB18",
            R.color.ui_header_text to "#1A2732",
            R.color.ui_control_outline to "#E4EBF3",
            R.color.sale_action to "#1A2732",
        )

        colors.forEach { (resourceId, expected) ->
            val actual = String.format("#%06X", 0xFFFFFF and context.getColor(resourceId))
            check(actual == expected) { "Expected $expected for $resourceId, found $actual" }
        }
    }

    private fun assertScreensInflate(nightMode: Int) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val context = instrumentation.targetContext
            val configuration = Configuration(context.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or nightMode
            }
            val themedContext = ContextThemeWrapper(
                context.createConfigurationContext(configuration), R.style.Theme_DAJHO
            )
            val layouts = R.layout::class.java.fields.filter {
                it.name.startsWith("activity_") || it.name.startsWith("fragment_") ||
                    it.name.startsWith("bottom_sheet_") || it.name.startsWith("item_")
            }
            check(layouts.isNotEmpty())
            layouts.forEach { layout ->
                try {
                    LayoutInflater.from(themedContext).inflate(
                        layout.getInt(null), FrameLayout(themedContext), false
                    )
                } catch (error: Exception) {
                    throw AssertionError("Unable to inflate ${layout.name} in nightMode=$nightMode", error)
                }
            }
        }
    }
}
