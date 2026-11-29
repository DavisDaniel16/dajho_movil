package com.example.dajho

import android.app.DatePickerDialog
import android.app.Dialog
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.time.LocalDate

internal val Int.retailDp: Int
    get() = (this * android.content.res.Resources.getSystem().displayMetrics.density).toInt()

internal fun Fragment.retailText(
    label: String,
    sizeSp: Float = 14f,
    bold: Boolean = false
): TextView = TextView(requireContext()).apply {
    text = label
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    if (bold) setTypeface(null, android.graphics.Typeface.BOLD)
    setTextColor(ContextCompat.getColor(requireContext(), R.color.on_surface))
}

internal fun Fragment.retailButton(text: String, primary: Boolean = false, action: () -> Unit): MaterialButton =
    MaterialButton(requireContext(), null, if (primary) com.google.android.material.R.attr.materialButtonStyle else com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
        this.text = text
        isAllCaps = false
        minHeight = 48.retailDp
        maxLines = 3
        setOnClickListener { action() }
    }

internal class RetailSheetFrame(
    val fragment: Fragment,
    titleText: String,
    saveText: String
) {
    val root = LinearLayout(fragment.requireContext()).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundResource(R.drawable.bg_bottom_sheet)
        layoutParams = ViewGroup.LayoutParams(-1, -1)
    }
    val title = TextView(fragment.requireContext()).apply {
        text = titleText
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        setTypeface(null, android.graphics.Typeface.BOLD)
        setTextColor(ContextCompat.getColor(context, R.color.on_surface))
    }
    val message = TextView(fragment.requireContext()).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        visibility = View.GONE
    }
    val fields = LinearLayout(fragment.requireContext()).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(20.retailDp, 4.retailDp, 20.retailDp, 20.retailDp)
    }
    val save = fragment.retailButton(saveText, true) {}

    init {
        val header = LinearLayout(fragment.requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(20.retailDp, 12.retailDp, 12.retailDp, 0)
        }
        header.addView(fragment.retailText(titleText, 22f).apply { setTypeface(typeface, android.graphics.Typeface.BOLD) }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(fragment.retailButton("Cerrar") { (fragment as? DialogFragment)?.dismiss() }.apply { contentDescription = "Cerrar $titleText" }, LinearLayout.LayoutParams(-2, -2))
        root.addView(header)
        root.addView(ScrollView(fragment.requireContext()).apply { isFillViewport = true; addView(fields) }, LinearLayout.LayoutParams(-1, 0, 1f))
        fields.addView(message)
        val footer = LinearLayout(fragment.requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20.retailDp, 8.retailDp, 20.retailDp, 16.retailDp)
        }
        footer.addView(save, LinearLayout.LayoutParams(-1, -2))
        root.addView(footer)
        ViewCompat.setOnApplyWindowInsetsListener(footer) { view, insets ->
            view.setPadding(20.retailDp, 8.retailDp, 20.retailDp, 16.retailDp + insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom)
            insets
        }
    }

    fun message(textLabel: String, error: Boolean = false) {
        message.text = textLabel
        message.setTextColor(ContextCompat.getColor(fragment.requireContext(), if (error) R.color.error else R.color.on_surface_variant))
        message.visibility = if (textLabel.isBlank()) View.GONE else View.VISIBLE
    }

    fun input(hintLabel: String, inputId: Int, initial: String = "", numeric: Boolean = false, multiline: Boolean = false): TextInputEditText {
        val box = TextInputLayout(fragment.requireContext()).apply {
            hint = hintLabel
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 12.retailDp }
        }
        val field = TextInputEditText(box.context).apply {
            id = inputId
            setText(initial)
            inputType = if (numeric) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL else InputType.TYPE_CLASS_TEXT or if (multiline) InputType.TYPE_TEXT_FLAG_MULTI_LINE else InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            maxLines = if (multiline) 5 else 1
            isSingleLine = !multiline
        }
        box.addView(field)
        fields.addView(box)
        return field
    }
}

internal fun expandRetailDialog(dialog: BottomSheetDialog) {
    dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.let { sheet ->
        BottomSheetBehavior.from(sheet).state = BottomSheetBehavior.STATE_EXPANDED
    }
}

/** The scrollable form shrinks above its action when the keyboard is open. */
internal fun fixedRetailFooter(original: View, actionId: Int): View {
    val action = original.findViewById<View>(actionId)
    (action.parent as ViewGroup).removeView(action)
    return LinearLayout(original.context).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundResource(R.drawable.bg_bottom_sheet)
        addView(original, LinearLayout.LayoutParams(-1, 0, 1f))
        addView(LinearLayout(context).apply {
            setPadding(20.retailDp, 8.retailDp, 20.retailDp, 16.retailDp)
            addView(action, LinearLayout.LayoutParams(-1, -2))
        })
    }
}

internal fun Fragment.retailBranchRoot(original: View): View = LinearLayout(requireContext()).apply {
    orientation = LinearLayout.VERTICAL
    val density = resources.displayMetrics.density

    val card = MaterialCardView(requireContext()).apply {
        id = R.id.retailBranchButton
        radius = 12 * density
        cardElevation = 0f
        strokeWidth = (1 * density).toInt()
        setStrokeColor(android.content.res.ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.outline_variant)))
        setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface))
        isClickable = true
        isFocusable = true

        val layout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((12 * density).toInt(), (8 * density).toInt(), (12 * density).toInt(), (8 * density).toInt())

            addView(ImageView(requireContext()).apply {
                setImageResource(R.drawable.ic_apparel)
                setColorFilter(ContextCompat.getColor(requireContext(), R.color.primary))
                layoutParams = LinearLayout.LayoutParams((20 * density).toInt(), (20 * density).toInt()).apply {
                    marginEnd = (10 * density).toInt()
                }
            })

            val textLayout = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

                addView(TextView(requireContext()).apply {
                    text = "Sucursal actual"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTextColor(ContextCompat.getColor(requireContext(), R.color.on_surface_variant))
                })

                addView(TextView(requireContext()).apply {
                    id = R.id.tvBranchNameTitle
                    text = "Cargando sucursal..."
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(ContextCompat.getColor(requireContext(), R.color.on_surface))
                })
            }
            addView(textLayout)

            addView(TextView(requireContext()).apply {
                text = "▾"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setTextColor(ContextCompat.getColor(requireContext(), R.color.on_surface_variant))
            })
        }
        addView(layout)
    }

    addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
        setMargins(
            (16 * density).toInt(),
            (8 * density).toInt(),
            (16 * density).toInt(),
            (8 * density).toInt()
        )
    })
    addView(original, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
}

internal fun Fragment.bindRetailBranch(root: View, hasDraft: () -> Boolean = { false }, switched: () -> Unit) {
    val cardButton = root.findViewById<View>(R.id.retailBranchButton)
    val tvTitle = root.findViewById<TextView>(R.id.tvBranchNameTitle)

    fun failed(e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        tvTitle?.text = "Sucursal · Reintentar"
        AppFeedback.makeText(root, e.userMessage(), AppFeedback.LENGTH_LONG, AppFeedback.Kind.ERROR).show()
    }

    fun load() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val business = BusinessSession.requireId(requireContext())
                val branch = StockBranchRepository.ensureSelected(requireContext(), business)
                tvTitle?.text = branch.nombre
            } catch (e: Exception) {
                failed(e)
            }
        }
    }

    cardButton?.setOnClickListener {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val business = BusinessSession.requireId(requireContext())
                val owner = SyncManager.ownerFor(business)
                val options = StockBranchRepository.context(requireContext(), business, owner)
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Inventario de la sucursal")
                    .setSingleChoiceItems(options.sucursales.map { it.nombre }.toTypedArray(), options.sucursales.indexOfFirst { it.id == BusinessSession.branchFor(business) }) { dialog, index ->
                        dialog.dismiss()
                        val branch = options.sucursales[index]
                        fun select() {
                            try {
                                StockBranchRepository.select(requireContext(), business, owner, branch)
                                tvTitle?.text = branch.nombre
                                switched()
                            } catch (e: Exception) {
                                failed(e)
                            }
                        }
                        if (branch.id != BusinessSession.branchFor(business)) {
                            if (hasDraft()) {
                                MaterialAlertDialogBuilder(requireContext())
                                    .setTitle("Cambiar de sucursal")
                                    .setMessage("Se descartará el carrito o conteo actual para cargar el inventario de ${branch.nombre}.")
                                    .setNegativeButton("Conservar", null)
                                    .setPositiveButton("Cambiar") { _, _ -> select() }
                                    .show()
                            } else {
                                select()
                            }
                        }
                    }
                    .setNegativeButton("Cerrar", null)
                    .show()
            } catch (e: Exception) {
                failed(e)
                load()
            }
        }
    }
    load()
}

class RetailDateDialog : DialogFragment() {
    override fun onCreateDialog(state: Bundle?): Dialog {
        val args = requireArguments()
        val date = LocalDate.parse(args.getString("date"))
        return DatePickerDialog(requireContext(), { _, year, month, day ->
            parentFragmentManager.setFragmentResult(args.getString("result")!!, Bundle().apply { putString("date", LocalDate.of(year, month + 1, day).toString()) })
        }, date.year, date.monthValue - 1, date.dayOfMonth).apply { if (!args.getBoolean("future")) datePicker.maxDate = System.currentTimeMillis() }
    }
    companion object {
        fun show(fragment: Fragment, key: String, date: String, allowFuture: Boolean = false) {
            if (fragment.childFragmentManager.findFragmentByTag("date_$key") != null) return
            RetailDateDialog().apply { arguments = Bundle().apply { putString("result", key); putString("date", date); putBoolean("future", allowFuture) } }.show(fragment.childFragmentManager, "date_$key")
        }
    }
}
