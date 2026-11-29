package ru.rikko.music

/** Presentation decisions with no Android dependencies, so stale-art and transport cases are testable. */
internal object MediaSessionPolicy {
    enum class Mode { STOPPED, BUFFERING, PLAYING, PAUSED }

    fun mode(hasTitle: Boolean, prepared: Boolean, playWhenPrepared: Boolean, isPlaying: Boolean): Mode = when {
        !hasTitle -> Mode.STOPPED
        !prepared && playWhenPrepared -> Mode.BUFFERING
        isPlaying -> Mode.PLAYING
        else -> Mode.PAUSED
    }

    fun acceptArtwork(requestGeneration: Int, currentGeneration: Int, hasTitle: Boolean): Boolean =
        requestGeneration == currentGeneration && hasTitle

    fun showPrevious(canSkipPrevious: Boolean, prepared: Boolean): Boolean = canSkipPrevious || prepared
}
