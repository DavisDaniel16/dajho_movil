package com.example.dajho

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import java.time.LocalDate

class RetailPeriodSheet:BottomSheetDialogFragment() {
    companion object {fun create(from:String?,to:String?)=RetailPeriodSheet().apply {arguments=Bundle().apply {putString("from",from);putString("to",to)}}}
    private var from:String?=null;private var to:String?=null;private lateinit var frame:RetailSheetFrame
    override fun onCreate(state:Bundle?) {super.onCreate(state);from=(state ?: arguments)?.getString("from");to=(state ?: arguments)?.getString("to")}
    override fun onSaveInstanceState(out:Bundle) {super.onSaveInstanceState(out);out.putString("from",from);out.putString("to",to)}
    override fun onCreateView(inflater:LayoutInflater,container:ViewGroup?,state:Bundle?):View {frame=RetailSheetFrame(this,"Período del balance","Aplicar período");return frame.root}
    override fun onViewCreated(view:View,state:Bundle?) {
        fun send() {if(from!=null && to!=null && from!!>to!!) {frame.message("El inicio debe ser anterior al final",true);return};parentFragmentManager.setFragmentResult("retail_balance_period",Bundle().apply {putString("from",from);putString("to",to)});dismiss()}
        val today=RetailDates.today()
        listOf("Hoy" to today,"Últimos 7 días" to today.minusDays(6),"Últimos 30 días" to today.minusDays(29),"Este mes" to today.withDayOfMonth(1)).forEach {(title,date) ->frame.fields.addView(retailButton(title) {from=date.toString();to=today.toString();send()})}
        frame.fields.addView(retailButton("Todo el historial") {from=null;to=null;send()})
        val fromButton=retailButton("Desde: ${from ?: "Sin límite"}") {RetailDateDialog.show(this,"period_from",from ?: today.toString())};frame.fields.addView(fromButton)
        val toButton=retailButton("Hasta: ${to ?: "Sin límite"}") {RetailDateDialog.show(this,"period_to",to ?: today.toString())};frame.fields.addView(toButton)
        childFragmentManager.setFragmentResultListener("period_from",viewLifecycleOwner) {_,data ->from=data.getString("date");fromButton.text="Desde: $from"}
        childFragmentManager.setFragmentResultListener("period_to",viewLifecycleOwner) {_,data ->to=data.getString("date");toButton.text="Hasta: $to"}
        frame.save.setOnClickListener {send()}
    }
    override fun onCreateDialog(state:Bundle?):Dialog=(super.onCreateDialog(state) as BottomSheetDialog).also {expandRetailDialog(it)}
}
