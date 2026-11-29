package ru.rikko.music

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoPipAspectTest {
    @Test fun usesVideoDimensionsIncludingPortraitAndPixelShape() {
        assertEquals(VideoPipAspect.Size(720, 1280), VideoPipAspect.choose(720, 1280))
        assertEquals(VideoPipAspect.Size(1280, 720), VideoPipAspect.choose(1280, 720))
        assertEquals(VideoPipAspect.Size(1440, 1080), VideoPipAspect.choose(720, 1080, 2f))
    }

    @Test fun fallsBackForUnknownOrUnsupportedDimensions() {
        val fallback = VideoPipAspect.Size(16, 9)
        assertEquals(fallback, VideoPipAspect.choose(0, 720))
        assertEquals(fallback, VideoPipAspect.choose(720, 0))
        assertEquals(fallback, VideoPipAspect.choose(100, 1000))
        assertEquals(fallback, VideoPipAspect.choose(3000, 500))
        assertEquals(fallback, VideoPipAspect.choose(720, 1280, Float.NaN))
    }
}
