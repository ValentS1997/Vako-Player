package ru.rikko.music

import org.junit.Assert.*
import org.junit.Test

class HsvColorPickerTest {
    @Test fun primaryColorsAndNeutralAnchors() {
        assertEquals("#FF0000", HsvColorPicker.toHex(0f, 1f, 1f))
        assertEquals("#00FF00", HsvColorPicker.toHex(120f, 1f, 1f))
        assertEquals("#0000FF", HsvColorPicker.toHex(240f, 1f, 1f))
        assertEquals("#FFFFFF", HsvColorPicker.toHex(164f, 0f, 1f))
        assertEquals("#000000", HsvColorPicker.toHex(164f, 1f, 0f))
    }

    @Test fun hexRoundTripAndInvalidInput() {
        listOf("#526E66", "#101314", "#F07872", "#8FCF52", "#FFFFFF", "#000000")
            .forEach { hex ->
                val hsv = HsvColorPicker.fromHex(hex)!!
                assertEquals(hex, HsvColorPicker.toHex(hsv.hue, hsv.saturation, hsv.value))
            }
        assertNull(HsvColorPicker.fromHex("#12GG00"))
    }
}
