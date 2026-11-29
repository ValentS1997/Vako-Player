package ru.rikko.music

/** Existing glyph vocabulary for visually similar navigation, queue, list and drag actions. */
internal object UiGlyphs {
    const val MUSIC = "♫"
    const val YANDEX = "Я"
    const val VIDEO = "▷"
    const val SETTINGS = "⚙"
    const val QUEUE = "☷"
    const val REORDER = "≡"
    const val SOUND = "EQ"
    const val SORT = "⇅"
    const val SEARCH = "⌕"
    const val REFRESH = "⟳"
    const val MENU = "⋮"

    val distinctActions = listOf(MUSIC, YANDEX, VIDEO, SETTINGS, QUEUE, REORDER,
        SOUND, SORT, SEARCH, REFRESH, MENU)
}
