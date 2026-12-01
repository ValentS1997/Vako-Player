package ru.rikko.music

import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoGestureOptionsTest {
    @Test fun shortSystemVolumeSwipesAccumulateAcrossEvents() {
        var level = 4f
        repeat(3) { level = VideoGestureOptions.accumulatedVolume(level, 4f, 100f, 10) }
        assertEquals(6.4f, level, 0.001f)
        assertEquals(10f, VideoGestureOptions.accumulatedVolume(level, 100f, 100f, 10), 0f)
    }

    @Test fun documentNameIdentifiesVttWithoutFileExtensionInUri() {
        assertEquals(MimeTypes.TEXT_VTT, VideoGestureOptions.subtitleMime("captions.VTT", "text/plain"))
        assertEquals(MimeTypes.APPLICATION_SUBRIP, VideoGestureOptions.subtitleMime("movie.srt", null))
    }
}
