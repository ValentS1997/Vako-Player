package ru.rikko.music

import org.junit.Assert.*
import org.junit.Test

class CustomColorPaletteTest {
    private val initial = ThemeHexValues("#101314", "#1C2021", "#F0F3F1", "#8FCF52")

    @Test fun swatchChangesExactlyOneRole() {
        val changed = initial.with(ThemeColorRole.ACCENT, CustomColorPalette.normalize("#f07872")!!)
        assertEquals("#F07872", changed.accent)
        assertEquals(initial.background, changed.background)
        assertEquals(initial.surface, changed.surface)
        assertEquals(initial.text, changed.text)
        assertNull(CustomColorPalette.normalize("#zz0000"))
    }

    @Test fun recentColorsAreUniqueBoundedAndVersioned() {
        val history = (0..10).fold(emptyList<String>()) { colors, index ->
            CustomColorPalette.rememberApplied(colors, "#0000%02X".format(index))
        }
        assertEquals(8, history.size)
        assertEquals("#00000A", history.first())
        val reused = CustomColorPalette.rememberApplied(history, "000005")
        assertEquals("#000005", reused.first())
        assertEquals(8, reused.distinct().size)
        assertEquals(reused, CustomColorPalette.recent(CustomColorPalette.serialize(reused)))
        assertTrue(CustomColorPalette.recent("v2:#FFFFFF").isEmpty())
    }

    @Test fun lowContrastDraftStillUsesResolvedScheme() {
        val draft = initial.with(ThemeColorRole.TEXT, "#101314")
        val effective = ThemePalette.resolve(2, 0, true,
            draft.background, draft.surface, draft.text, draft.accent)
        assertNotNull(effective.warning)
        assertTrue(ThemePalette.contrast(effective.text, effective.background) >= 4.5f)
    }
}
