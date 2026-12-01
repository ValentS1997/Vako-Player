package ru.rikko.music

/** Small, platform-independent rules shared by the compact footer and its tests. */
object CompactPlayerState {
    const val ROW_HEIGHT_DP = 48
    const val SEEK_HEIGHT_DP = 12
    const val TOTAL_HEIGHT_DP = ROW_HEIGHT_DP + SEEK_HEIGHT_DP

    fun progress(positionMs: Int, durationMs: Int): Float =
        if (durationMs <= 0) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

    fun fractionAt(x: Float, width: Float, edge: Float, rtl: Boolean): Float {
        val usable = (width - edge * 2f).coerceAtLeast(1f)
        val fraction = ((x - edge) / usable).coerceIn(0f, 1f)
        return if (rtl) 1f - fraction else fraction
    }

    fun seekPosition(fraction: Float, durationMs: Int, enabled: Boolean): Int? =
        if (!enabled || durationMs <= 0 || !fraction.isFinite()) null
        else (fraction.coerceIn(0f, 1f) * durationMs).toInt()
}

object NavigationBehavior {
    fun shouldAutoHide(enabled: Boolean, visible: Boolean, fullPlayer: Boolean): Boolean =
        enabled && visible && !fullPlayer

    /** Returns the new visibility only after a deliberate vertical gesture. */
    fun visibilityAfterSwipe(currentlyVisible: Boolean, distanceDp: Float): Boolean? = when {
        currentlyVisible && distanceDp >= 20f -> false
        !currentlyVisible && distanceDp <= -20f -> true
        else -> null
    }
}
