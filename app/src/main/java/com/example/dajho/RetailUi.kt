package com.example.dajho

import android.app.DatePickerDialog
import android.app.Dialog
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.time.LocalDate

internal val Int.retailDp:Int get()=(this*android.content.res.Resources.getSystem().displayMetrics.density).toInt()
internal fun Fragment.retailButton(text:String,primary:Boolean=false,action:()->Unit):MaterialButton=MaterialButton(requireContext(),null,if(primary) com.google.android.material.R.attr.materialButtonStyle else com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
    this.text=text;isAllCaps=false;minimumHeight=48.retailDp;maxLines=3;setOnClickListener {action()}
}
internal fun Fragment.retailText(value:String,size:Float=16f):TextView=TextView(requireContext()).apply {
    text=value;textSize=size;setTextColor(androidx.core.content.ContextCompat.getColor(context,R.color.text_primary));setPadding(0,8.retailDp,0,8.retailDp)
}
internal class RetailSheetFrame(val fragment:Fragment,title:String,action:String) {
    val root=LinearLayout(fragment.requireContext()).apply {orientation=LinearLayout.VERTICAL;setBackgroundResource(R.drawable.bg_bottom_sheet);layoutParams=android.view.ViewGroup.LayoutParams(-1,-1)}
    val fields=LinearLayout(fragment.requireContext()).apply {orientation=LinearLayout.VERTICAL;setPadding(20.retailDp,4.retailDp,20.retailDp,20.retailDp)}
    val state=fragment.retailText("",14f).apply {visibility=View.GONE}
    val save=fragment.retailButton(action,true) {}
    init {
        val header=LinearLayout(fragment.requireContext()).apply {orientation=LinearLayout.HORIZONTAL;gravity=android.view.Gravity.CENTER_VERTICAL;setPadding(20.retailDp,12.retailDp,12.retailDp,0)}
        header.addView(fragment.retailText(title,22f).apply {setTypeface(typeface,android.graphics.Typeface.BOLD)},LinearLayout.LayoutParams(0,-2,1f))
        header.addView(fragment.retailButton("Cerrar") {(fragment as? DialogFragment)?.dismiss()}.apply {contentDescription="Cerrar $title"},LinearLayout.LayoutParams(-2,-2))
        root.addView(header)
        root.addView(ScrollView(fragment.requireContext()).apply {isFillViewport=true;addView(fields)},LinearLayout.LayoutParams(-1,0,1f))
        fields.addView(state)
        val footer=LinearLayout(fragment.requireContext()).apply {orientation=LinearLayout.VERTICAL;setPadding(20.retailDp,8.retailDp,20.retailDp,16.retailDp)}
        footer.addView(save,LinearLayout.LayoutParams(-1,-2));root.addView(footer)
        ViewCompat.setOnApplyWindowInsetsListener(footer) {view,insets ->view.setPadding(20.retailDp,8.retailDp,20.retailDp,16.retailDp+insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom);insets}
    }
    fun input(label:String,id:Int,value:String="",numeric:Boolean=false,multiline:Boolean=false):TextInputEditText {
        val box=TextInputLayout(fragment.requireContext()).apply {hint=label;layoutParams=LinearLayout.LayoutParams(-1,-2).apply {topMargin=12.retailDp}}
        val field=TextInputEditText(box.context).apply {
            this.id=id;setText(value);inputType=if(numeric) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL else InputType.TYPE_CLASS_TEXT or if(multiline) InputType.TYPE_TEXT_FLAG_MULTI_LINE else InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            maxLines=if(multiline) 5 else 1;isSingleLine=!multiline
        }
        box.addView(field);fields.addView(box);return field
    }
    fun message(text:String,error:Boolean=false) {state.text=text;state.visibility=if(text.isBlank()) View.GONE else View.VISIBLE;state.setTextColor(androidx.core.content.ContextCompat.getColor(fragment.requireContext(),if(error) R.color.feedback_error_fg else R.color.text_secondary))}
}
internal fun BottomSheetDialogFragment.expandRetailDialog(dialog:BottomSheetDialog) {
    dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    dialog.setOnShowListener {
        dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.let {sheet ->
            sheet.layoutParams=sheet.layoutParams.apply {height=(resources.displayMetrics.heightPixels-64.retailDp).coerceAtLeast(240.retailDp)}
            BottomSheetBehavior.from(sheet).apply {state=BottomSheetBehavior.STATE_EXPANDED;skipCollapsed=true}
        }
    }
}
class RetailDateDialog:DialogFragment() {
    override fun onCreateDialog(state:Bundle?):Dialog {
        val args=requireArguments();val date=LocalDate.parse(args.getString("date"))
        return DatePickerDialog(requireContext(),{_,year,month,day ->
            parentFragmentManager.setFragmentResult(args.getString("result")!!,Bundle().apply {putString("date",LocalDate.of(year,month+1,day).toString())})
        },date.year,date.monthValue-1,date.dayOfMonth).apply {if(!args.getBoolean("future")) datePicker.maxDate=System.currentTimeMillis()}
    }
    companion object {
        fun show(fragment:Fragment,key:String,date:String,allowFuture:Boolean=false) {
            if(fragment.childFragmentManager.findFragmentByTag("date_$key")!=null) return
            RetailDateDialog().apply {arguments=Bundle().apply {putString("result",key);putString("date",date);putBoolean("future",allowFuture)}}.show(fragment.childFragmentManager,"date_$key")
        }
    }
}

/** The scrollable form shrinks above its action when the keyboard is open. */
internal fun fixedRetailFooter(original:View,actionId:Int):View {
    val action=original.findViewById<View>(actionId)
    (action.parent as android.view.ViewGroup).removeView(action)
    return LinearLayout(original.context).apply {
        orientation=LinearLayout.VERTICAL;setBackgroundResource(R.drawable.bg_bottom_sheet)
        addView(original,LinearLayout.LayoutParams(-1,0,1f))
        addView(LinearLayout(context).apply {setPadding(20.retailDp,8.retailDp,20.retailDp,16.retailDp);addView(action,LinearLayout.LayoutParams(-1,-2))})
    }
}
internal fun Fragment.retailBranchRoot(original:View):View=LinearLayout(requireContext()).apply {
    orientation=LinearLayout.VERTICAL
    addView(retailButton("Cargando sucursal…") {}.apply {id=R.id.retailBranchButton})
    addView(original,LinearLayout.LayoutParams(-1,0,1f))
}
internal fun Fragment.bindRetailBranch(root:View,hasDraft:()->Boolean={false},switched:()->Unit) {
    val button=root.findViewById<MaterialButton>(R.id.retailBranchButton)
    fun failed(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;button.text="Sucursal · Reintentar";AppFeedback.makeText(root,e.userMessage(),AppFeedback.LENGTH_LONG,AppFeedback.Kind.ERROR).show()}
    fun load() {viewLifecycleOwner.lifecycleScope.launch {try {
        val business=BusinessSession.requireId(requireContext());val branch=StockBranchRepository.ensureSelected(requireContext(),business);button.text="Sucursal: ${branch.nombre} ▾"
    } catch(e:Exception) {failed(e)}}}
    button.setOnClickListener {viewLifecycleOwner.lifecycleScope.launch {try {
        val business=BusinessSession.requireId(requireContext());val owner=SyncManager.ownerFor(business)
        val options=StockBranchRepository.context(requireContext(),business,owner)
        com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext()).setTitle("Inventario de la sucursal").setSingleChoiceItems(options.sucursales.map {it.nombre}.toTypedArray(),options.sucursales.indexOfFirst {it.id==BusinessSession.branchFor(business)}) {dialog,index ->
            dialog.dismiss();val branch=options.sucursales[index]
            fun select() {try {StockBranchRepository.select(requireContext(),business,owner,branch);button.text="Sucursal: ${branch.nombre} ▾";switched()} catch(e:Exception) {failed(e)}}
            if(branch.id!=BusinessSession.branchFor(business)) {
                if(hasDraft()) com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext()).setTitle("Cambiar de sucursal").setMessage("Se descartará el carrito o conteo actual para cargar el inventario de ${branch.nombre}.").setNegativeButton("Conservar",null).setPositiveButton("Cambiar") {_,_ ->select()}.show() else select()
            }
        }.setNegativeButton("Cerrar",null).show()
    } catch(e:Exception) {failed(e);load()}}};load()
}
