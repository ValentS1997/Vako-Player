package ru.rikko.music

/** Android PiP accepts a limited range of aspect ratios; use the actual frame when possible. */
internal object VideoPipAspect {
    data class Size(val width: Int, val height: Int)

    private val fallback = Size(16, 9)

    fun choose(width: Int, height: Int, pixelRatio: Float = 1f): Size {
        if (width <= 0 || height <= 0 || !pixelRatio.isFinite() || pixelRatio <= 0f) return fallback
        val ratio = width.toDouble() * pixelRatio / height
        if (ratio !in (1.0 / 2.39)..2.39) return fallback
        val adjustedWidth = (width * pixelRatio).toInt().coerceAtLeast(1)
        return Size(adjustedWidth, height)
    }
}
