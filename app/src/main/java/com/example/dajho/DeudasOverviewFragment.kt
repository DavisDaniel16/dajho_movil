package com.example.dajho

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.FrameLayout
import androidx.fragment.app.Fragment

class DeudasOverviewFragment:Fragment() {
    private var tab=0
    private var choices:LinearLayout?=null
    override fun onCreate(state:Bundle?) {super.onCreate(state);tab=state?.getInt("debt_tab") ?: if(arguments?.getBoolean("payables")==true) 1 else 0}
    override fun onSaveInstanceState(out:Bundle) {super.onSaveInstanceState(out);out.putInt("debt_tab",tab)}
    override fun onCreateView(inflater:LayoutInflater,container:ViewGroup?,state:Bundle?):View {
        val root=LinearLayout(requireContext()).apply {orientation=LinearLayout.VERTICAL;setBackgroundResource(R.color.bg_app)}
        val choices=LinearLayout(requireContext()).apply {orientation=LinearLayout.HORIZONTAL;setPadding(12.retailDp,4.retailDp,12.retailDp,0)}
        choices.addView(retailButton("Por cobrar") {tab=0;showTab()},LinearLayout.LayoutParams(0,-2,1f))
        choices.addView(retailButton("Por pagar") {tab=1;showTab()},LinearLayout.LayoutParams(0,-2,1f));root.addView(choices);this.choices=choices;renderSelection()
        root.addView(FrameLayout(requireContext()).apply {id=R.id.retailDebtContent},LinearLayout.LayoutParams(-1,0,1f));return root
    }
    override fun onViewCreated(view:View,state:Bundle?) {
        parentFragmentManager.setFragmentResultListener(HomeActivity.RESULTADO_CONEXION,viewLifecycleOwner) {_,data ->childFragmentManager.setFragmentResult(HomeActivity.RESULTADO_CONEXION,data)}
        parentFragmentManager.setFragmentResultListener(HomeActivity.RESULTADO_ROL,viewLifecycleOwner) {_,data ->childFragmentManager.setFragmentResult(HomeActivity.RESULTADO_ROL,data)}
        if(childFragmentManager.findFragmentById(R.id.retailDebtContent)==null) showTab()
    }
    private fun renderSelection() {choices?.let {row ->for(index in 0 until row.childCount) (row.getChildAt(index) as com.google.android.material.button.MaterialButton).apply {isCheckable=true;isChecked=index==tab;setTextColor(androidx.core.content.ContextCompat.getColor(context,if(index==tab) R.color.sale_action_foreground else R.color.text_primary));backgroundTintList=android.content.res.ColorStateList.valueOf(if(index==tab) androidx.core.content.ContextCompat.getColor(context,R.color.sale_action_background) else android.graphics.Color.TRANSPARENT)}}}
    private fun showTab() {
        renderSelection()
        val tag=if(tab==0) "receivables" else "payables"
        val transaction=childFragmentManager.beginTransaction()
        childFragmentManager.fragments.forEach {transaction.hide(it)}
        val current=childFragmentManager.findFragmentByTag(tag)
        if(current!=null) transaction.show(current)
        else transaction.add(R.id.retailDebtContent,if(tab==0) DeudasFragment() else PayablesFragment(),tag)
        transaction.commit()
    }
}
