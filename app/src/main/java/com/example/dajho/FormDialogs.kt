package com.example.dajho

import android.content.res.ColorStateList
import android.graphics.Color
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.launch

data class FormField(val label: String, val value: String = "", val numeric: Boolean = false)

private val Int.dp: Int get() = (this * android.content.res.Resources.getSystem().displayMetrics.density).toInt()

/** Keep a failed form open; never report success before the server responds. */
fun Fragment.showForm(
    title: String,
    fields: List<FormField>,
    onSaved: () -> Unit = {},
    save: suspend (List<String>) -> Unit
) {
    val context = requireContext()
    val dialog = BottomSheetDialog(context)

    val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(20.dp, 16.dp, 20.dp, 24.dp)
        setBackgroundResource(R.drawable.bg_bottom_sheet)
    }

    // Asa del BottomSheet
    val handleBar = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(40.dp, 4.dp).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = 16.dp
        }
        setBackgroundColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_outline))
    }
    root.addView(handleBar)

    // Título del formulario
    val tvTitle = TextView(context).apply {
        text = title
        textSize = 20f
        setTypeface(null, android.graphics.Typeface.BOLD)
        setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 16.dp }
    }
    root.addView(tvTitle)

    val formContent = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }

    val inputs = fields.map { field ->
        val til = TextInputLayout(context, null, com.google.android.material.R.attr.textInputStyle).apply {
            hint = field.label
            setBoxCornerRadii(12.dp.toFloat(), 12.dp.toFloat(), 12.dp.toFloat(), 12.dp.toFloat())
            setBoxStrokeColorStateList(ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_outline)))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12.dp }
        }

        val et = TextInputEditText(til.context).apply {
            setText(field.value)
            setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
            textSize = 15f
            isSingleLine = true

            val labelLower = field.label.lowercase()
            when {
                field.numeric -> {
                    inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                }
                labelLower.contains("teléfono") || labelLower.contains("telefono") || labelLower.contains("celular") -> {
                    inputType = InputType.TYPE_CLASS_PHONE
                    keyListener = android.text.method.DigitsKeyListener.getInstance("0123456789")
                    filters = arrayOf(android.text.InputFilter.LengthFilter(10))
                }
                labelLower.contains("cedula") || labelLower.contains("cédula") || labelLower.contains("ruc") || labelLower.contains("identificación") || labelLower.contains("identificacion") -> {
                    inputType = InputType.TYPE_CLASS_NUMBER
                    keyListener = android.text.method.DigitsKeyListener.getInstance("0123456789")
                    filters = arrayOf(android.text.InputFilter.LengthFilter(13))
                }
                labelLower.contains("negocio") -> {
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
                    filters = arrayOf(android.text.InputFilter.LengthFilter(60))
                }
                labelLower.contains("nombre") -> {
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
                    filters = arrayOf(InputSanitizer.LettersOnlyInputFilter(40))
                }
                else -> {
                    filters = arrayOf(android.text.InputFilter.LengthFilter(100))
                }
            }
        }

        if(field.label.contains("AAAA-MM-DD",true)) {
            et.isFocusable=false;et.isClickable=true;et.contentDescription=field.label+". Elegir fecha"
            et.setOnClickListener {
                val current=runCatching {java.time.LocalDate.parse(et.text.toString())}.getOrDefault(RetailDates.today())
                android.app.DatePickerDialog(context,{_,year,month,day ->et.setText(java.time.LocalDate.of(year,month+1,day).toString())},current.year,current.monthValue-1,current.dayOfMonth).show()
            }
            til.endIconMode=TextInputLayout.END_ICON_CLEAR_TEXT
        }
        til.addView(et)
        formContent.addView(til)
        et
    }

    val scrollView = ScrollView(context).apply {
        isFillViewport = true
        addView(formContent)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
    }
    root.addView(scrollView,LinearLayout.LayoutParams(-1,0,1f))

    // Botón Guardar
    val btnSave = MaterialButton(context).apply {
        text = getString(R.string.ui_save)
        minimumHeight = 56.dp
        textSize = 15f
        setTypeface(null, android.graphics.Typeface.BOLD)
        backgroundTintList = ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_action))
        setTextColor(Color.WHITE)
        cornerRadius = 12.dp
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 16.dp }
    }
    root.addView(btnSave)

    // Botón Cancelar
    val btnCancel = MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
        text = getString(R.string.ui_cancel)
        minimumHeight = 48.dp
        textSize = 14f
        setTypeface(null, android.graphics.Typeface.BOLD)
        setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary))
        strokeColor = ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.sale_outline))
        cornerRadius = 12.dp
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 8.dp }
        setOnClickListener { dialog.dismiss() }
    }
    root.addView(btnCancel)

    btnSave.setOnClickListener {
        btnSave.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                save(inputs.map { it.text.toString().trim() })
                dialog.dismiss()
                onSaved()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                logTechnicalFailure("FormDialogs","save_form",e)
                val message=if(e is CashOperationException) e.displayMessage else e.userMessage("guardar los datos del formulario")
                AppFeedback.makeText(root, message, AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
            } finally {
                btnSave.isEnabled = true
            }
        }
    }

    dialog.setContentView(root)
    dialog.setOnShowListener { dialogInterface ->
        val bottomSheetDialog = dialogInterface as BottomSheetDialog
        val bottomSheet = bottomSheetDialog.findViewById<View>(
            com.google.android.material.R.id.design_bottom_sheet
        )
        bottomSheet?.let { sheet ->
            sheet.layoutParams=sheet.layoutParams.apply {height=(resources.displayMetrics.heightPixels-64.dp).coerceAtLeast(240.dp)}
            sheet.setBackgroundResource(android.R.color.transparent)
            val behavior = BottomSheetBehavior.from(sheet)
            behavior.state = BottomSheetBehavior.STATE_EXPANDED
            behavior.skipCollapsed = true
        }
    }
    dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    viewLifecycleOwner.lifecycle.addObserver(object:androidx.lifecycle.DefaultLifecycleObserver {override fun onDestroy(owner:androidx.lifecycle.LifecycleOwner) {dialog.dismiss()}})
    dialog.show()
}
