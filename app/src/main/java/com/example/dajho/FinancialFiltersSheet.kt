package com.example.dajho

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

/** The same XML surface hosts balance and debt filters; selections are drafts until Apply. */
class FinancialFiltersSheet:BottomSheetDialogFragment() {
    private val choices=linkedMapOf<String,String>()
    private val dates=linkedMapOf<String,TextInputEditText>()
    private var restored:Bundle?=null
    override fun onCreate(state:Bundle?) {super.onCreate(state);restored=state?.getBundle("draft")}
    override fun onCreateView(inflater:LayoutInflater,container:ViewGroup?,state:Bundle?):View =
        inflater.inflate(R.layout.sheet_financial_filters,container,false)
    override fun onViewCreated(view:View,state:Bundle?) {
        val args=requireArguments()
        view.findViewById<TextView>(R.id.filterSheetTitle).apply {text=args.getString("title");ViewCompat.setAccessibilityHeading(this,true)}
        view.findViewById<MaterialButton>(R.id.filterSheetClose).setOnClickListener {dismiss()}
        val fields=view.findViewById<LinearLayout>(R.id.filterSheetFields)
        val initial=restored ?: args.getBundle("initial") ?: Bundle()
        if(args.getBoolean("period")) for((key,label) in listOf("from" to "Fecha inicial (AAAA-MM-DD)","to" to "Fecha final (AAAA-MM-DD)")) {
            val box=TextInputLayout(requireContext()).apply {hint=label;helperText="Opcional · Fechas inclusivas"}
            val input=TextInputEditText(box.context).apply {
                inputType=android.text.InputType.TYPE_CLASS_DATETIME or android.text.InputType.TYPE_DATETIME_VARIATION_DATE
                setSingleLine();setText(initial.getString(key).orEmpty())
            }
            box.addView(input);addField(fields,box);dates[key]=input
        }
        for(spec in args.getParcelableArrayList<Bundle>("fields").orEmpty()) {
            val key=spec.getString("key")!!
            val values=spec.getStringArrayList("values")!!
            val labels=spec.getStringArrayList("labels")!!
            val selection=initial.getString(key).orEmpty()
            if(selection.isNotBlank() && selection !in values) {values.add(selection);labels.add("Selección guardada · $selection")}
            choices[key]=selection
            val box=TextInputLayout(requireContext(),null,com.google.android.material.R.attr.textInputStyle).apply {
                hint=spec.getString("label")
                endIconMode=TextInputLayout.END_ICON_DROPDOWN_MENU
            }
            val input=MaterialAutoCompleteTextView(box.context).apply {
                inputType=android.text.InputType.TYPE_NULL
                setAdapter(ArrayAdapter(context,android.R.layout.simple_dropdown_item_1line,labels))
                setText(labels[values.indexOf(selection).takeIf {it>=0} ?: 0],false)
                setOnItemClickListener {_,_,index,_ ->choices[key]=values[index]}
                setDropDownBackgroundResource(R.color.surface)
            }
            box.addView(input);addField(fields,box)
        }
        view.findViewById<MaterialButton>(R.id.filterSheetApply).setOnClickListener {
            val result=draft()
            val error=runCatching {OperationalFilters.validatePeriod(result.getString("from"),result.getString("to"))}.exceptionOrNull()
            if(error!=null) view.findViewById<TextView>(R.id.filterSheetError).apply {
                setText(R.string.filter_dates_error);visibility=View.VISIBLE;requestFocus()
            } else {parentFragmentManager.setFragmentResult(args.getString("result")!!,result);dismiss()}
        }
        view.findViewById<MaterialButton>(R.id.filterSheetClear).setOnClickListener {
            parentFragmentManager.setFragmentResult(args.getString("result")!!,Bundle());dismiss()
        }
        ViewCompat.setOnApplyWindowInsetsListener(view.findViewById(R.id.filterSheetFooter)) {footer,insets ->
            val bottom=maxOf(insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom,insets.getInsets(WindowInsetsCompat.Type.ime()).bottom)
            footer.setPadding(20.retailDp,12.retailDp,20.retailDp,20.retailDp+bottom);insets
        }
    }
    private fun addField(parent:LinearLayout,field:View) {
        parent.addView(field,LinearLayout.LayoutParams(-1,-2).apply {topMargin=16.retailDp})
    }
    private fun draft()=Bundle().apply {
        choices.forEach {(key,value) ->if(value.isNotBlank()) putString(key,value)}
        dates.forEach {(key,input) ->input.text.toString().trim().takeIf {it.isNotBlank()}?.let {putString(key,it)}}
    }
    override fun onSaveInstanceState(out:Bundle) {super.onSaveInstanceState(out);out.putBundle("draft",draft())}
    override fun onCreateDialog(state:Bundle?):Dialog=(super.onCreateDialog(state) as BottomSheetDialog).also {dialog ->
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.let {sheet ->
                sheet.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                com.google.android.material.bottomsheet.BottomSheetBehavior.from(sheet).apply {
                    this.state=com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
                    skipCollapsed=true
                }
            }
        }
    }
    companion object {
        fun field(key:String,label:String,options:List<Pair<String,String>>)=Bundle().apply {
            putString("key",key);putString("label",label)
            putStringArrayList("values",ArrayList(options.map {it.first}))
            putStringArrayList("labels",ArrayList(options.map {it.second}))
        }
        fun create(title:String,result:String,initial:Bundle,fields:List<Bundle>,period:Boolean=false)=FinancialFiltersSheet().apply {
            arguments=Bundle().apply {
                putString("title",title);putString("result",result);putBundle("initial",initial)
                putParcelableArrayList("fields",ArrayList(fields));putBoolean("period",period)
            }
        }
        fun debt(title:String,result:String,selected:Int)=create(title,result,
            Bundle().apply {if(selected!=0) putString("aging",selected.toString())},
            listOf(field("aging","Estado y vencimiento",OperationalFilters.debtLabels.mapIndexed {i,label ->(if(i==0) "" else i.toString()) to label})))
    }
}
