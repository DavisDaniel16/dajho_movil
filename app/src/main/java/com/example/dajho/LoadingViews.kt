package com.example.dajho

import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat

internal fun LinearLayout.initialSkeleton(shape: SkeletonLoadingView.Shape): SkeletonLoadingView =
    SkeletonLoadingView(context).also {
        it.shape=shape
        it.layoutParams=LinearLayout.LayoutParams(-1,(360*resources.displayMetrics.density).toInt())
        addView(it)
    }
internal fun LinearLayout.loadingStatus(message: String) {
    if(message.isBlank()) return
    addView(TextView(context).apply {
        text=message;textSize=13f;setTextColor(ContextCompat.getColor(context,R.color.text_secondary))
        val padding=(8*resources.displayMetrics.density).toInt()
        setPadding(padding,padding,padding,padding)
        importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES
    },0)
}
