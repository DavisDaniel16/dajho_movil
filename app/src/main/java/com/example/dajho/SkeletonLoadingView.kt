package com.example.dajho

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.findViewTreeLifecycleOwner

/** XML loading surface. It never covers data: callers show it only before the first snapshot. */
class SkeletonLoadingView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs), DefaultLifecycleObserver {
    enum class Shape { PRODUCT_LIST, PRODUCT_GRID, DASHBOARD, MOVEMENTS, CONTACTS, DEBTS, REPORT, DOCUMENTS }
    var shape: Shape = Shape.PRODUCT_LIST
        set(value) { field = value; invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    private var animation: ValueAnimator? = null
    private var owner: LifecycleOwner? = null
    internal val animating: Boolean get() = animation?.isRunning == true
    init {
        contentDescription = context.getString(R.string.ui_loading_content)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        isFocusable = false
    }
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        owner = findViewTreeLifecycleOwner().also { it?.lifecycle?.addObserver(this) }
        updateAnimation()
    }
    override fun onDetachedFromWindow() {
        stopAnimation()
        owner?.lifecycle?.removeObserver(this)
        owner = null
        super.onDetachedFromWindow()
    }
    override fun onStart(owner: LifecycleOwner) = updateAnimation()
    override fun onStop(owner: LifecycleOwner) = stopAnimation()
    override fun onDestroy(owner: LifecycleOwner) = stopAnimation()
    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        post { updateAnimation() }
    }
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateAnimation()
    }
    private fun updateAnimation() {
        val started = owner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) == true
        if (!isAttachedToWindow || !isShown || windowVisibility != VISIBLE || !started || !ValueAnimator.areAnimatorsEnabled()) {
            stopAnimation(); return
        }
        if (animating) return
        animation = ValueAnimator.ofFloat(-1f, 2f).apply {
            duration = 1500
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { phase = it.animatedValue as Float; invalidate() }
            start()
        }
    }
    private fun stopAnimation() {
        animation?.cancel()
        animation?.removeAllUpdateListeners()
        animation = null
        phase = 0f
    }
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(resolveSize(dp(320f).toInt(), widthMeasureSpec), resolveSize(dp(360f).toInt(), heightMeasureSpec))
    }
    private fun dp(value: Float) = value * resources.displayMetrics.density
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val base = ContextCompat.getColor(context, R.color.outline_variant)
        val highlight = ContextCompat.getColor(context, R.color.surface)
        val w = width.toFloat()
        val offset = phase * w
        paint.shader = if (animating && w > 0) LinearGradient(offset - w * .45f, 0f, offset + w * .45f, 0f,
            intArrayOf(base, highlight, base), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP) else null
        paint.color = base
        fun block(x: Float, y: Float, bw: Float, bh: Float, radius: Float = 6f) {
            if (bw > 0) canvas.drawRoundRect(x, y, x + bw, y + dp(bh), dp(radius), dp(radius), paint)
        }
        val inset = dp(16f)
        val gap = dp(12f)
        val available = w - inset * 2
        when (shape) {
            Shape.PRODUCT_GRID -> {
                val column = (available - gap) / 2
                repeat(4) { i ->
                    val x = inset + (i % 2) * (column + gap)
                    val y = inset + (i / 2) * dp(194f)
                    block(x, y, column, 112f, 12f)
                    block(x, y + dp(124f), column * .85f, 14f)
                    block(x, y + dp(148f), column * .55f, 12f)
                    block(x, y + dp(170f), column * .38f, 14f)
                }
            }
            Shape.DASHBOARD -> {
                block(inset,dp(16f),available*.35f,12f)
                block(inset,dp(42f),available*.6f,32f)
                val column=(available-gap)/2
                repeat(2) { i ->
                    val x=inset+i*(column+gap)
                    block(x,dp(104f),column*.65f,12f)
                    block(x,dp(132f),column*.8f,24f)
                }
            }
            Shape.REPORT -> {
                val column = (available - gap) / 2
                repeat(4) { i ->
                    val x = inset + (i % 2) * (column + gap)
                    val y = inset + (i / 2) * dp(94f)
                    block(x, y, column, 80f, 12f)
                }
                block(inset, dp(220f), available * .55f, 16f)
                repeat(4) { i -> block(inset, dp(254f + 32f * i), available * (if (i % 2 == 0) .95f else .72f), 14f) }
            }
            Shape.MOVEMENTS, Shape.DEBTS, Shape.DOCUMENTS -> {
                val rowHeight=if(shape==Shape.DOCUMENTS) 108f else 84f
                repeat(5) { i ->
                    val y=inset+dp(i*rowHeight)
                    block(inset,y,available*.52f,15f)
                    block(inset+available*.72f,y,available*.28f,18f)
                    block(inset,y+dp(28f),available*.4f,11f)
                    if(shape==Shape.DEBTS) block(inset,y+dp(48f),available*.3f,16f,8f)
                    if(shape==Shape.DOCUMENTS) {
                        block(inset,y+dp(50f),available*.65f,12f)
                        block(inset,y+dp(74f),available*.25f,14f,7f)
                    }
                }
            }
            else -> {
                val photo = shape == Shape.PRODUCT_LIST
                val contact = shape == Shape.CONTACTS
                val rowHeight = if (photo) 100f else 80f
                repeat(5) { i ->
                    val y = inset + dp(i * rowHeight)
                    var x = inset
                    if (photo || contact) {
                        val size = if (photo) 64f else 40f
                        block(x, y, dp(size), size, if (contact) 20f else 10f)
                        x += dp(size + 12f)
                    }
                    val contentWidth = w - inset - x
                    block(x, y + dp(4f), contentWidth * .72f, 14f)
                    block(x, y + dp(28f), contentWidth * .52f, 11f)
                    block(x, y + dp(50f), contentWidth * .32f, 13f)
                }
            }
        }
    }
}
