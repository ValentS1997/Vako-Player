package ru.rikko.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueueNavigatorTest {
    private val entries = (0..2).map { SavedQueueStore.Entry(localUri = "content://song/$it") }

    @Test fun repeatAndEndOfQueueMatchBackgroundControls() {
        val end = SavedQueueStore.Snapshot(entries, index = 2)
        assertNull(QueueNavigator.next(end, automatic = true))
        assertEquals(0, QueueNavigator.next(end.copy(repeatMode = 1), automatic = true)?.index)
        assertEquals(2, QueueNavigator.next(end.copy(repeatMode = 2), automatic = true)?.index)
        assertNull(QueueNavigator.next(end.copy(repeatMode = 2), automatic = false))
        assertEquals(2, QueueNavigator.previous(end.copy(index = 0, repeatMode = 1))?.index)
    }

    @Test fun shuffleHistorySurvivesSerializationAndPrevious() {
        val original = SavedQueueStore.Snapshot(entries, repeatMode = 1, shuffle = true,
            remaining = listOf(1, 2))
        val next = QueueNavigator.next(original, automatic = false) { 1 }!!
        assertEquals(2, next.index)
        assertEquals(listOf(1), next.remaining)
        val restored = SavedQueueStore.Codec.decode(SavedQueueStore.Codec.encode(next))!!
        assertEquals(next, restored)
        val previous = QueueNavigator.previous(restored)!!
        assertEquals(0, previous.index)
        assertEquals(listOf(2, 1), previous.remaining)
    }
}
