package com.example.dajho

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat

class ProductQrOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private val tracker = QrOverlayTracker()
    private val strokeWidth = resources.displayMetrics.density * 2f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.sale_accent)
        style = Paint.Style.STROKE
        this.strokeWidth = this@ProductQrOverlayView.strokeWidth
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.sale_accent)
        style = Paint.Style.FILL
    }

    fun update(detection: QrDetection?): QrOverlayFrame? {
        val next = detection?.let {
            QrOverlayGeometry.fromDetection(
                bounds = it.bounds,
                corners = it.corners,
                viewportWidth = width.toFloat(),
                viewportHeight = height.toFloat()
            )
        }
        val frame = tracker.update(next)
        visibility = if (frame == null) INVISIBLE else VISIBLE
        invalidate()
        return frame
    }

    fun reset() {
        tracker.clear()
        visibility = INVISIBLE
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val frame = tracker.currentFrame() ?: return
        val bounds = frame.bounds
        canvas.drawRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom, 14f, 14f, paint)
        canvas.drawLine(frame.center.x, frame.center.y, frame.connector.x, frame.connector.y, paint)
        canvas.drawCircle(frame.connector.x, frame.connector.y, strokeWidth * 2f, dotPaint)
    }
}
