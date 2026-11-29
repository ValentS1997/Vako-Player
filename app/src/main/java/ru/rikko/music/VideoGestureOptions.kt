package ru.rikko.music

import androidx.media3.common.MimeTypes

internal object VideoGestureOptions {
    fun accumulatedVolume(current: Float, distanceY: Float, viewHeight: Float, maximum: Int): Float =
        (current + distanceY / viewHeight.coerceAtLeast(1f) * maximum * 2f)
            .coerceIn(0f, maximum.coerceAtLeast(0).toFloat())

    fun subtitleMime(name: String, reportedMime: String?): String =
        if (reportedMime == MimeTypes.TEXT_VTT || name.endsWith(".vtt", ignoreCase = true))
            MimeTypes.TEXT_VTT else MimeTypes.APPLICATION_SUBRIP
}
