package ru.rikko.music

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VideoPlaybackQueueTest {
    @get:Rule val cache = TemporaryFolder()

    @Test
    fun fullQueueSurvivesDiskReloadAfterAnotherVideoStarts() {
        val videos = (1..1_200).map { "content://media/external/video/media/$it" }
        val originalId = VideoPlaybackQueue.save(cache.root, videos)
        VideoPlaybackQueue.save(cache.root, videos.takeLast(2))

        assertEquals(videos, VideoPlaybackQueue.load(cache.root, originalId))
    }
}
