package ru.rikko.music

/** Small, platform-independent rules shared by the compact footer and its tests. */
object CompactPlayerState {
    fun progress(positionMs: Int, durationMs: Int): Float =
        if (durationMs <= 0) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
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
