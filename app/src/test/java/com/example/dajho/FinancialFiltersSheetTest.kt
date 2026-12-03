package com.example.dajho

import android.app.Application
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=Application::class,qualifiers="w360dp-h800dp")
class FinancialFiltersSheetTest {
    private fun host(block:(AppCompatActivity)->Unit) {
        val c=Robolectric.buildActivity(AppCompatActivity::class.java)
        c.get().setTheme(R.style.Theme_DAJHO)
        val activity=c.setup().visible().get()
        try {block(activity)} finally {c.pause().stop().destroy()}
    }
    private fun inputs(view:View):List<EditText> =
        (if(view is EditText) listOf(view) else emptyList())+
            if(view is ViewGroup) (0 until view.childCount).flatMap {inputs(view.getChildAt(it))} else emptyList()
    @Test fun applyReturnsSelectedDebtStateAndClearRemovesIt()=host {activity ->
        var result:Bundle?=null
        activity.supportFragmentManager.setFragmentResultListener("debt",activity) {_,data ->result=data}
        val sheet=FinancialFiltersSheet.debt("Cuentas por pagar","debt",2)
        sheet.showNow(activity.supportFragmentManager,"filter");shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Vencen en 7 días",inputs(sheet.requireView()).single().text.toString())
        sheet.requireView().findViewById<View>(R.id.filterSheetApply).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("2",result!!.getString("aging"))
        val next=FinancialFiltersSheet.debt("Cuentas por pagar","debt",2)
        next.showNow(activity.supportFragmentManager,"next");shadowOf(Looper.getMainLooper()).idle()
        next.requireView().findViewById<View>(R.id.filterSheetClear).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(result!!.isEmpty)
    }
    @Test fun invalidPeriodKeepsDraftOpenAndExplainsError()=host {activity ->
        var emitted=false
        activity.supportFragmentManager.setFragmentResultListener("balance",activity) {_,_ ->emitted=true}
        val sheet=FinancialFiltersSheet.create("Balance","balance",Bundle(),emptyList(),true)
        sheet.showNow(activity.supportFragmentManager,"filter");shadowOf(Looper.getMainLooper()).idle()
        inputs(sheet.requireView())[0].setText("2026-11-30")
        inputs(sheet.requireView())[1].setText("2026-11-29")
        sheet.requireView().findViewById<View>(R.id.filterSheetApply).performClick()
        assertFalse(emitted)
        assertEquals(View.VISIBLE,sheet.requireView().findViewById<TextView>(R.id.filterSheetError).visibility)
    }
    @Test fun draftSurvivesRecreationAndActionsRemainVisibleInShortWindow()=host {activity ->
        val initial=Bundle().apply {putString("method","qr")}
        val spec=listOf(FinancialFiltersSheet.field("method","Método",listOf("" to "Todos","qr" to "QR")))
        val sheet=FinancialFiltersSheet.create("Balance","balance",initial,spec,true)
        sheet.showNow(activity.supportFragmentManager,"filter");shadowOf(Looper.getMainLooper()).idle()
        inputs(sheet.requireView())[0].setText("2026-11-01")
        val saved=activity.supportFragmentManager.saveFragmentInstanceState(sheet)
        sheet.dismissNow()
        val restored=FinancialFiltersSheet.create("Balance","balance",initial,spec,true).apply {setInitialSavedState(saved)}
        restored.showNow(activity.supportFragmentManager,"restored");shadowOf(Looper.getMainLooper()).idle()
        val root=restored.requireView()
        assertEquals("2026-11-01",inputs(root)[0].text.toString())
        assertEquals("QR",inputs(root).last().text.toString())
        root.measure(View.MeasureSpec.makeMeasureSpec(360.retailDp,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(400.retailDp,View.MeasureSpec.EXACTLY))
        root.layout(0,0,root.measuredWidth,root.measuredHeight)
        val button=root.findViewById<View>(R.id.filterSheetApply)
        assertTrue(button.height>=48.retailDp)
        val pos=IntArray(2);val base=IntArray(2);button.getLocationOnScreen(pos);root.getLocationOnScreen(base)
        assertTrue(pos[1]+button.height<=base[1]+root.height)
    }
}
