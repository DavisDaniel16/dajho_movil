package com.example.dajho

import kotlin.math.min

data class QrDetection(
    val rawValue: String,
    val bounds: QrRect,
    val corners: List<QrPoint>
)

data class QrPoint(val x: Float, val y: Float)

data class QrRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

data class QrOverlayFrame(
    val bounds: QrRect,
    val center: QrPoint,
    val connector: QrPoint
)

object QrOverlayGeometry {
    fun fromDetection(
        bounds: QrRect,
        corners: List<QrPoint>,
        viewportWidth: Float,
        viewportHeight: Float
    ): QrOverlayFrame? {
        if (viewportWidth <= 0f || viewportHeight <= 0f) return null
        if (!bounds.isFinite() || bounds.width <= 0f || bounds.height <= 0f) return null
        if (bounds.right <= 0f || bounds.bottom <= 0f ||
            bounds.left >= viewportWidth || bounds.top >= viewportHeight
        ) {
            return null
        }

        val visibleBounds = if (corners.size >= 4 && corners.all { it.isFinite() }) {
            QrRect(
                left = corners.minOf { it.x },
                top = corners.minOf { it.y },
                right = corners.maxOf { it.x },
                bottom = corners.maxOf { it.y }
            )
        } else {
            bounds
        }
        if (visibleBounds.width <= 0f || visibleBounds.height <= 0f) return null

        val center = QrPoint(
            (visibleBounds.left + visibleBounds.right) / 2f,
            (visibleBounds.top + visibleBounds.bottom) / 2f
        )
        return QrOverlayFrame(
            bounds = visibleBounds,
            center = center,
            connector = QrPoint(
                x = min(viewportWidth - 8f, center.x + 48f),
                y = min(viewportHeight - 8f, center.y + 48f)
            )
        )
    }

    private fun QrRect.isFinite(): Boolean =
        listOf(left, top, right, bottom).all(Float::isFinite)

    private fun QrPoint.isFinite(): Boolean =
        x.isFinite() && y.isFinite()
}

class QrOverlayTracker(
    private val missingFrameTolerance: Int = 3,
    private val smoothingFactor: Float = 0.35f
) {
    init {
        require(missingFrameTolerance > 0)
        require(smoothingFactor in 0f..1f)
    }

    private var missingFrames = 0
    private var current: QrOverlayFrame? = null

    fun update(next: QrOverlayFrame?): QrOverlayFrame? {
        if (next == null) {
            missingFrames++
            if (missingFrames >= missingFrameTolerance) current = null
            return current
        }

        missingFrames = 0
        current = current?.let { previous ->
            QrOverlayFrame(
                bounds = previous.bounds.lerp(next.bounds, smoothingFactor),
                center = previous.center.lerp(next.center, smoothingFactor),
                connector = previous.connector.lerp(next.connector, smoothingFactor)
            )
        } ?: next
        return current
    }

    fun currentFrame(): QrOverlayFrame? = current

    fun clear() {
        current = null
        missingFrames = 0
    }

    private fun QrRect.lerp(other: QrRect, amount: Float) = QrRect(
        left = left.lerp(other.left, amount),
        top = top.lerp(other.top, amount),
        right = right.lerp(other.right, amount),
        bottom = bottom.lerp(other.bottom, amount)
    )

    private fun QrPoint.lerp(other: QrPoint, amount: Float) = QrPoint(
        x = x.lerp(other.x, amount),
        y = y.lerp(other.y, amount)
    )

    private fun Float.lerp(target: Float, amount: Float): Float =
        this + (target - this) * amount
}
