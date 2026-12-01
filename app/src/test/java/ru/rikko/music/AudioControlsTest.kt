package ru.rikko.music

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioControlsTest {
    @Test fun balanceKeepsOppositeChannelAndHonorsDucking() {
        assertEquals(1f to 1f, AudioControls.channelVolumes(0f, false))
        assertEquals(1f to 0f, AudioControls.channelVolumes(-1f, false))
        assertEquals(0f to 1f, AudioControls.channelVolumes(1f, false))
        assertEquals(0.1f to 0.2f, AudioControls.channelVolumes(0.5f, true))
    }
}
