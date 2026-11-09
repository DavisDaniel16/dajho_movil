package com.example.dajho

data class ArScreenPoint(val x: Float, val y: Float)

object ArProjection {
    fun screen(clip: FloatArray, width: Int, height: Int): ArScreenPoint? {
        if (clip.size < 4 || clip.any { !it.isFinite() } || clip[3] <= 0f || width <= 0 || height <= 0) return null
        val x = clip[0] / clip[3]
        val y = clip[1] / clip[3]
        val z = clip[2] / clip[3]
        if (x !in -1f..1f || y !in -1f..1f || z !in -1f..1f) return null
        return ArScreenPoint((x + 1f) * width / 2f, (1f - y) * height / 2f)
    }
}
