package ru.rikko.music

import androidx.annotation.DrawableRes
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource

/** One local Material Symbols Rounded vocabulary for Compose and Android views. */
internal enum class VakoIcon(@DrawableRes val drawable: Int) {
    MUSIC(R.drawable.msr_library_music), VIDEO(R.drawable.msr_video_library),
    SETTINGS(R.drawable.msr_settings), PLAY(R.drawable.msr_play_arrow), PAUSE(R.drawable.msr_pause),
    PREVIOUS(R.drawable.msr_skip_previous), NEXT(R.drawable.msr_skip_next),
    QUEUE(R.drawable.msr_queue_music), REORDER(R.drawable.msr_drag_handle),
    SORT(R.drawable.msr_sort), LIST(R.drawable.msr_view_list), GRID(R.drawable.msr_grid_view),
    SEARCH(R.drawable.msr_search), ADD(R.drawable.msr_add), REFRESH(R.drawable.msr_refresh),
    MORE(R.drawable.msr_more_vert), DOWNLOAD(R.drawable.msr_download), CLOSE(R.drawable.msr_close),
    STOP(R.drawable.msr_stop), LOCK(R.drawable.msr_lock), UNLOCK(R.drawable.msr_lock_open),
    SHUFFLE(R.drawable.msr_shuffle), REPEAT(R.drawable.msr_repeat), REPEAT_ONE(R.drawable.msr_repeat_one),
    TIMER(R.drawable.msr_timer), SOUND(R.drawable.msr_equalizer), BACK(R.drawable.msr_arrow_back),
    NAV_COLLAPSE(R.drawable.msr_keyboard_arrow_down), NAV_EXPAND(R.drawable.msr_keyboard_arrow_up),
    FOLDER(R.drawable.msr_folder), FAVORITE(R.drawable.msr_favorite),
    PIP(R.drawable.msr_picture_in_picture_alt), CHEVRON(R.drawable.msr_chevron_right),
    FORWARD(R.drawable.msr_arrow_forward), NOTE(R.drawable.msr_music_note), CHECK(R.drawable.msr_check),
    ROTATE(R.drawable.msr_screen_rotation);
}

@Composable
internal fun VakoVector(icon: VakoIcon, description: String?, modifier: Modifier = Modifier,
                        tint: Color = Color.Unspecified) {
    val resolvedTint = if (tint == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else tint
    Icon(painter = painterResource(icon.drawable), contentDescription = description,
        modifier = modifier, tint = resolvedTint)
}
