package ru.rikko.music

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class HsvColor(val hue: Float, val saturation: Float, val value: Float)

/** Local color conversion for the freeform picker; no Android framework dependency. */
object HsvColorPicker {
    fun fromHex(hex: String): HsvColor? {
        val normalized = CustomColorPalette.normalize(hex) ?: return null
        val red = normalized.substring(1, 3).toInt(16) / 255f
        val green = normalized.substring(3, 5).toInt(16) / 255f
        val blue = normalized.substring(5, 7).toInt(16) / 255f
        val high = max(red, max(green, blue))
        val low = min(red, min(green, blue))
        val delta = high - low
        val hue = when {
            delta == 0f -> 0f
            high == red -> 60f * (((green - blue) / delta) % 6f)
            high == green -> 60f * ((blue - red) / delta + 2f)
            else -> 60f * ((red - green) / delta + 4f)
        }
        return HsvColor((hue + 360f) % 360f, if (high == 0f) 0f else delta / high, high)
    }

    fun toHex(hue: Float, saturation: Float, value: Float): String {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val chroma = v * s
        val x = chroma * (1f - abs((h / 60f) % 2f - 1f))
        val m = v - chroma
        val (r, g, b) = when {
            h < 60f -> Triple(chroma, x, 0f)
            h < 120f -> Triple(x, chroma, 0f)
            h < 180f -> Triple(0f, chroma, x)
            h < 240f -> Triple(0f, x, chroma)
            h < 300f -> Triple(x, 0f, chroma)
            else -> Triple(chroma, 0f, x)
        }
        return "#%02X%02X%02X".format(
            ((r + m) * 255f).roundToInt().coerceIn(0, 255),
            ((g + m) * 255f).roundToInt().coerceIn(0, 255),
            ((b + m) * 255f).roundToInt().coerceIn(0, 255))
    }
}
