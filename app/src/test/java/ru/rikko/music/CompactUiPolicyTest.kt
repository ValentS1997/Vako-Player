package ru.rikko.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompactUiPolicyTest {
    @Test fun compactProgressNeverClaimsSeekabilityOrInvalidRange() {
        assertEquals(0f, CompactPlayerState.progress(500, 0))
        assertEquals(0f, CompactPlayerState.progress(-100, 1000))
        assertEquals(.5f, CompactPlayerState.progress(500, 1000))
        assertEquals(1f, CompactPlayerState.progress(2000, 1000))
    }

    @Test fun compactSeekRejectsUnavailableMediaAndClampsTouchPosition() {
        assertNull(CompactPlayerState.seekPosition(.5f, 0, true))
        assertNull(CompactPlayerState.seekPosition(.5f, 1000, false))
        assertNull(CompactPlayerState.seekPosition(Float.NaN, 1000, true))
        assertEquals(0, CompactPlayerState.seekPosition(-1f, 1000, true))
        assertEquals(1000, CompactPlayerState.seekPosition(2f, 1000, true))
        assertEquals(250, CompactPlayerState.seekPosition(.25f, 1000, true))
    }

    @Test fun compactFooterGeometryAndRtlSeek() {
        assertEquals(60, CompactPlayerState.TOTAL_HEIGHT_DP)
        assertEquals(0f, CompactPlayerState.fractionAt(-5f, 100f, 6f, false))
        assertEquals(.5f, CompactPlayerState.fractionAt(50f, 100f, 6f, false))
        assertEquals(1f, CompactPlayerState.fractionAt(105f, 100f, 6f, false))
        assertEquals(1f, CompactPlayerState.fractionAt(-5f, 100f, 6f, true))
        assertEquals(0f, CompactPlayerState.fractionAt(105f, 100f, 6f, true))
    }

    @Test fun navigationDefaultsVisibleAndOnlyDeliberateSwipesChangeIt() {
        assertFalse(NavigationBehavior.shouldAutoHide(false, true, false))
        assertTrue(NavigationBehavior.shouldAutoHide(true, true, false))
        assertFalse(NavigationBehavior.shouldAutoHide(true, true, true))
        assertNull(NavigationBehavior.visibilityAfterSwipe(true, 9f))
        assertNull(NavigationBehavior.visibilityAfterSwipe(false, -9f))
        assertEquals(false, NavigationBehavior.visibilityAfterSwipe(true, 24f))
        assertEquals(true, NavigationBehavior.visibilityAfterSwipe(false, -24f))
    }

    @Test fun sessionModeAndArtworkGenerationFollowCurrentTrack() {
        assertEquals(MediaSessionPolicy.Mode.STOPPED, MediaSessionPolicy.mode(false, false, true, false))
        assertEquals(MediaSessionPolicy.Mode.BUFFERING, MediaSessionPolicy.mode(true, false, true, false))
        assertEquals(MediaSessionPolicy.Mode.PAUSED, MediaSessionPolicy.mode(true, true, false, false))
        assertEquals(MediaSessionPolicy.Mode.PLAYING, MediaSessionPolicy.mode(true, true, true, true))
        assertFalse(MediaSessionPolicy.acceptArtwork(4, 5, true))
        assertFalse(MediaSessionPolicy.acceptArtwork(5, 5, false))
        assertTrue(MediaSessionPolicy.acceptArtwork(5, 5, true))
        assertFalse(MediaSessionPolicy.showPrevious(false, false))
        assertTrue(MediaSessionPolicy.showPrevious(false, true))
    }

    @Test fun navigationQueueDragAndSoundHaveDistinctVisibleGlyphs() {
        assertEquals(VakoIcon.entries.size, VakoIcon.entries.map { it.drawable }.distinct().size)
    }
}
