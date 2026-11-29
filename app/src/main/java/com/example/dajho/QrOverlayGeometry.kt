package com.example.dajho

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
                x = (center.x + 48f).coerceIn(0f, (viewportWidth - 8f).coerceAtLeast(0f)),
                y = (center.y + 48f).coerceIn(0f, (viewportHeight - 8f).coerceAtLeast(0f))
            )
        )
    }

    fun productPanelPosition(
        frame: QrOverlayFrame,
        viewportWidth: Float,
        viewportHeight: Float,
        panelWidth: Float,
        panelHeight: Float,
        gap: Float
    ): QrPoint? {
        val values = listOf(
            viewportWidth, viewportHeight, panelWidth, panelHeight, gap,
            frame.bounds.left, frame.bounds.top, frame.bounds.right, frame.bounds.bottom,
            frame.center.x, frame.center.y
        )
        if (values.any { !it.isFinite() } || viewportWidth <= 0f || viewportHeight <= 0f ||
            panelWidth <= 0f || panelHeight <= 0f || gap < 0f
        ) {
            return null
        }

        val centeredTop = frame.center.y - panelHeight / 2f
        val centeredLeft = frame.center.x - panelWidth / 2f
        val candidates = listOf(
            QrPoint(frame.bounds.right + gap, centeredTop),
            QrPoint(frame.bounds.left - gap - panelWidth, centeredTop),
            QrPoint(centeredLeft, frame.bounds.bottom + gap),
            QrPoint(centeredLeft, frame.bounds.top - gap - panelHeight)
        )
        fun isInside(point: QrPoint) =
            point.x >= 0f && point.y >= 0f &&
                point.x + panelWidth <= viewportWidth &&
                point.y + panelHeight <= viewportHeight

        fun overflow(point: QrPoint) =
            maxOf(0f, -point.x) + maxOf(0f, point.x + panelWidth - viewportWidth) +
                maxOf(0f, -point.y) + maxOf(0f, point.y + panelHeight - viewportHeight)

        val selected = candidates.firstOrNull(::isInside) ?: candidates.minBy(::overflow)
        return QrPoint(
            selected.x.coerceIn(0f, (viewportWidth - panelWidth).coerceAtLeast(0f)),
            selected.y.coerceIn(0f, (viewportHeight - panelHeight).coerceAtLeast(0f))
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
