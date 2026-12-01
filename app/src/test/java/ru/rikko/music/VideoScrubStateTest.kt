package ru.rikko.music

import org.junit.Assert.*
import org.junit.Test

class VideoScrubStateTest {
    @Test fun playingIntentSurvivesBufferingAndRapidScrubs() {
        val state = VideoScrubState()
        var position = 30_000L
        repeat(6) {
            val session = state.begin(1, position, wantsPlayback = true)
            state.preview(session.id, position + 3_000)
            val result = state.finish(session.id, 1, commit = true)!!
            assertTrue(result.wantsPlayback)
            position = result.targetMs
        }
        assertEquals(48_000L, position)
        assertNull(state.session)
    }

    @Test fun pausedIntentStaysPausedAndExternalPauseOverridesPlaying() {
        val state = VideoScrubState()
        val paused = state.begin(1, 10_000, wantsPlayback = false)
        state.preview(paused.id, 13_000)
        assertFalse(state.finish(paused.id, 1, commit = true)!!.wantsPlayback)
        val playing = state.begin(1, 20_000, wantsPlayback = true)
        state.setPlaybackIntent(playing.id, false)
        assertFalse(state.finish(playing.id, 1, commit = true)!!.wantsPlayback)
    }

    @Test fun cancelRollsBackAndStaleCallbacksCannotChangeNextGesture() {
        val state = VideoScrubState()
        val first = state.begin(2, 20_000, wantsPlayback = true)
        state.preview(first.id, 35_000)
        assertEquals(20_000, state.finish(first.id, 2, commit = false)!!.targetMs)
        assertNull(state.finish(first.id, 2, commit = true))
        val second = state.begin(2, 40_000, wantsPlayback = false)
        assertNull(state.preview(first.id, 90_000))
        assertEquals(40_000, state.finish(second.id, 2, commit = true)!!.targetMs)
    }

    @Test fun itemReplacementInvalidatesSeek() {
        val state = VideoScrubState()
        val first = state.begin(3, 10_000, wantsPlayback = true)
        state.preview(first.id, 60_000)
        assertNull(state.finish(first.id, 4, commit = true))
        assertNull(state.session)
    }
}
