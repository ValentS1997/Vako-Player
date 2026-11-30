# Vako Player — icon contract 2.2

Source: [Google Material Symbols Rounded](https://github.com/google/material-design-icons/tree/10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7/symbols/web), pinned commit `10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7`, retrieved 2026-11-30. The 24 px SVG paths are converted without redrawing by [`tools/import_material_symbols.py`](tools/import_material_symbols.py) into 24 dp Android vector XML in `app/src/main/res/drawable/msr_*.xml`. Tint comes from MaterialTheme in Compose and VideoChrome in Android View. Full [Apache-2.0 license](licenses/material-design-icons-APACHE-2.0.txt) and [notices](THIRD_PARTY_NOTICES.md) are included.

`VakoIcon` is the single action-to-resource registry. `ActionIcon` and `VideoAction` use a 48 dp hit area and 24 dp graphic; video toolbar and playlist controls use the same 48 dp minimum. State is conveyed in the content description or selected semantics, as well as color. The visible `Я` is a documented Yandex brand exception pending a separate trademark decision.

| Purpose | Screens / action | Material resource | Spoken label |
| --- | --- | --- | --- |
| Music module | bottom navigation | `msr_library_music` | Медиатека |
| Video module | bottom navigation | `msr_video_library` | Видео |
| Settings module | bottom navigation | `msr_settings` | Настройки |
| Yandex module | bottom navigation | **`Я` exception** | Яндекс |
| Play, Pause | mini, square, full audio; queue, media item | `msr_play_arrow`, `msr_pause` | Играть / Пауза |
| Previous, Next | mini, square, full audio, video, system media state | `msr_skip_previous`, `msr_skip_next` | Предыдущий / следующий трек или видео |
| Stop, close | full audio and notification/MediaSession action | `msr_stop` in app; `msr_close` in MediaSession custom action | Остановить воспроизведение / Закрыть плеер |
| Queue, reorder | full audio / queue drag handle | `msr_queue_music`, `msr_drag_handle` | Очередь / Перетащить трек |
| Sort, list, grid | library/video view controls | `msr_sort`, `msr_view_list`, `msr_grid_view` | Сортировка / Список / Сетка |
| Search, add, refresh | library/Yandex/video | `msr_search`, `msr_add`, `msr_refresh` | Object-specific search / add / refresh |
| More, download, close | track, playlist, folder, queue and search controls | `msr_more_vert`, `msr_download`, `msr_close` | Действия с… / Скачать… / Закрыть или удалить… |
| Back, forward, chevron | inner pages, link open, list disclosure | `msr_arrow_back`, `msr_arrow_forward`, `msr_chevron_right` | Назад / Открыть ссылку / item title |
| Hide/show modules | bottom navigation handle | `msr_keyboard_arrow_down`, `msr_keyboard_arrow_up` | Скрыть / Показать разделы |
| Folder, favorite, note | library and liked rows; decorative status | `msr_folder`, `msr_favorite`, `msr_music_note` | Item title carries meaning; icon itself decorative |
| Shuffle, repeat, repeat one | full audio player | `msr_shuffle`, `msr_repeat`, `msr_repeat_one` | Перемешать / Повтор выключен, всех, одного |
| Sleep timer, sound | full audio player | `msr_timer`, `msr_equalizer` | Таймер сна / Настройки звука |
| Video lock/unlock, PiP, orientation | video toolbar | `msr_lock`, `msr_lock_open`, `msr_picture_in_picture_alt`, `msr_screen_rotation` | Заблокировать / Разблокировать управление; Картинка в картинке; Режим ориентации видео |
| Check | selected state (where shown) | `msr_check` | State spoken by parent |

Distinctions: `queue_music` opens the playback queue, `drag_handle` reorders within it, `sort` changes ordering, and `view_list` changes presentation. `play_arrow` starts media; `video_library` opens the video module. No emoji font is needed for actionable controls. Android may render its own notification icons and lock-screen controls; they are platform-owned surfaces.
