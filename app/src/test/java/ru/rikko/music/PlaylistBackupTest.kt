package ru.rikko.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PlaylistBackupTest {
    @Test fun audioAndVideoReferencesRoundTripWithoutAccountData() {
        val source = PlaylistBackup.Data(
            listOf(PlaylistBackup.Playlist("Музыка", listOf("content://audio/1"))),
            listOf(PlaylistBackup.Playlist("Фильмы", listOf("content://video/2")))
        )
        val text = PlaylistBackup.encode(source)
        assertEquals(source, PlaylistBackup.decode(text))
        assertEquals(false, text.contains("access_token"))
    }

    @Test fun collisionsGetNewNamesAndUnknownFormatIsRejected() {
        assertEquals("Музыка (импорт 3)", PlaylistBackup.importedName("Музыка",
            setOf("Музыка", "Музыка (импорт 2)")))
        assertThrows(IllegalArgumentException::class.java) {
            PlaylistBackup.decode("""{"format":"other","version":1}""")
        }
    }
}
