package com.example.dajho

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import androidx.core.content.ContextCompat
import com.google.android.material.textfield.TextInputEditText

/** One accessible editor supports full paste; segments grow with the actual code, up to ten digits. */
class OtpCodeEditText @JvmOverloads constructor(context:Context,attrs:AttributeSet?=null):
    TextInputEditText(context,attrs) {
    private val segmentPaint=Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(canvas:Canvas) {
        super.onDraw(canvas)
        val count=text?.length ?: 0
        if(count==0) return
        val step=paint.measureText("0")+textSize*letterSpacing
        val start=width/2f-count*step/2
        segmentPaint.color=ContextCompat.getColor(context,if(isFocused) R.color.text_primary else R.color.outline_variant)
        segmentPaint.strokeWidth=resources.displayMetrics.density*2
        for(index in 0 until count) canvas.drawLine(start+index*step+2,height-8f,
            start+(index+1)*step-2,height-8f,segmentPaint)
    }
}
