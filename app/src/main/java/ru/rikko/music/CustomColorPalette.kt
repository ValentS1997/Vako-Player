package ru.rikko.music

enum class ThemeColorRole(val label: String, val preferenceKey: String) {
    BACKGROUND("Фон", "theme_background"),
    SURFACE("Панели", "theme_surface"),
    TEXT("Текст", "theme_text"),
    ACCENT("Акцент", "theme_accent_hex"),
}

data class ThemeHexValues(
    val background: String,
    val surface: String,
    val text: String,
    val accent: String,
) {
    fun get(role: ThemeColorRole): String = when (role) {
        ThemeColorRole.BACKGROUND -> background
        ThemeColorRole.SURFACE -> surface
        ThemeColorRole.TEXT -> text
        ThemeColorRole.ACCENT -> accent
    }

    fun with(role: ThemeColorRole, value: String): ThemeHexValues = when (role) {
        ThemeColorRole.BACKGROUND -> copy(background = value)
        ThemeColorRole.SURFACE -> copy(surface = value)
        ThemeColorRole.TEXT -> copy(text = value)
        ThemeColorRole.ACCENT -> copy(accent = value)
    }
}

data class ColorSample(val name: String, val hex: String)

object CustomColorPalette {
    const val RECENT_KEY = "recent_theme_colors_v1"
    private const val VERSION = "v1:"

    val samples = listOf(
        ColorSample("Белый", "#FFFFFF"), ColorSample("Молочный", "#F4F1E8"),
        ColorSample("Светло-серый", "#D3D7D5"), ColorSample("Серый", "#8B9490"),
        ColorSample("Графитовый", "#303638"), ColorSample("Тёмный", "#1C2021"),
        ColorSample("Почти чёрный", "#101314"), ColorSample("Чёрный", "#000000"),
        ColorSample("Ледяной", "#DFF4F3"), ColorSample("Голубой", "#76C9F5"),
        ColorSample("Бирюзовый", "#63D5C2"), ColorSample("Океанский", "#087C70"),
        ColorSample("Синий", "#3157B7"), ColorSample("Индиго", "#39458C"),
        ColorSample("Лавандовый", "#C5A1F6"), ColorSample("Фиолетовый", "#7140AD"),
        ColorSample("Кремовый", "#FFF0CC"), ColorSample("Жёлтый", "#F5D76E"),
        ColorSample("Оранжевый", "#FFB65D"), ColorSample("Янтарный", "#A6570B"),
        ColorSample("Розовый", "#F28DBA"), ColorSample("Малиновый", "#A92B68"),
        ColorSample("Красный", "#F07872"), ColorSample("Бордовый", "#8E292D"),
        ColorSample("Лаймовый", "#B5E66C"), ColorSample("Зелёный", "#8FCF52"),
        ColorSample("Травяной", "#357A29"), ColorSample("Тёмно-зелёный", "#1C3021"),
        ColorSample("Мятный", "#A8DFC3"), ColorSample("Оливковый", "#657C3C"),
        ColorSample("Хвойный", "#245846"), ColorSample("Изумрудный", "#147D56"),
    )

    fun normalize(hex: String): String? {
        if (ThemePalette.parseHex(hex) == null) return null
        return "#" + hex.trim().removePrefix("#").uppercase()
    }

    fun recent(serialized: String): List<String> = if (serialized.startsWith(VERSION))
        serialized.removePrefix(VERSION).split(',').mapNotNull(::normalize).distinct().take(8)
    else emptyList()

    fun rememberApplied(current: List<String>, hex: String): List<String> {
        val normalized = normalize(hex) ?: return current
        return (listOf(normalized) + current.mapNotNull(::normalize)).distinct().take(8)
    }

    fun serialize(colors: List<String>): String = VERSION + colors.mapNotNull(::normalize).distinct().take(8).joinToString(",")
}
