package ru.rikko.music

/** Stereo balance and the volume reduction required by transient audio-focus ducking. */
internal object AudioControls {
    fun channelVolumes(balance: Float, duck: Boolean): Pair<Float, Float> {
        val position = balance.coerceIn(-1f, 1f)
        val factor = if (duck) 0.2f else 1f
        val left = if (position > 0f) 1f - position else 1f
        val right = if (position < 0f) 1f + position else 1f
        return left * factor to right * factor
    }
}
