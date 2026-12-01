# Ultra-compact UI v1.4 — remaining screens

This branch builds on `codex/ultra-compact-ui` (PR #36). It changes Compose layout and action placement; it does not change the media engines, Yandex network calls, stored preferences, or playback state.

## Screen and action map

| Screen | Before | Compact layout | Where the actions remain |
| --- | --- | --- | --- |
| Yandex search | Full-width search button below the field | Search field and 48 dp search action in one row; closer artist/result rows | Search icon, IME search, artist cards, track menus |
| Yandex by link | Heading, field, separate button | Field and 48 dp open action in one row | Open icon; status and track rows remain below |
| Own/liked Yandex playlists | Separate title and download rows; permanent rename form | Count, refresh/download and overflow in header; rename form opens only when requested | Long press or `⋮` in list; `⋮` in selected playlist; stop remains visible during a bulk download |
| Auto collections | Permanent description, rename and four action rows | Count and `＋` on root; selected name, count and date in header | `⋮` for rename, refresh, export and confirmed local deletion |
| Remote multi-select | Two action rows | One horizontally scrolling contextual action row | Select all, clear, enqueue, download and playlist picker |
| Local playlists | Permanent create/rename forms and direct delete | `＋` opens creation; selected playlist `⋮` opens rename/delete | Delete has confirmation; track menus remain |
| Album/artist/genre detail | Count and actions on separate rows | Name/count and primary play action in one header | `⋮` contains shuffle and enqueue |
| Queue | Two action rows and permanent drag instructions | One header and dense rows | Header `⋮` has save/load/clear; row `⋮` has up/down/remove; 48 dp drag handle retains long press reordering |
| Full audio player | Permanent swipe hint and two secondary action rows | Swipe hint in accessibility description; one row of shuffle/repeat/queue/sound/timer | Cover and visualizer swipe, seek and primary controls remain visible |
| Sound | Fixed EQ label and dB widths | EQ labels stack on narrow, enlarged-font screens | Speed, pitch, balance, reset and EQ sliders remain |
| Settings | Repeated root title and tall category cards | Categories begin immediately; 56 dp rows and one-line descriptions | All pages, update check, switches, HEX fields and warnings remain |
| Dialogs | Up to 380 dp list height | Lazy selection lists capped at 280 dp | Confirmation and error text remain in dialogs |
| Video playback | Media3 chrome from PR #36 | Inspected; no duplicate layout change | Existing synchronized hide timer, PiP, controls, subtitles and gestures remain |

`VakoUi.kt` and the media/video browse surfaces were introduced in PR #36 and are intentionally not duplicated here. Primary 48 dp controls and minimum 56–64 dp media rows are retained. The queue drag handle is now 48 dp wide. Narrow EQ layout is selected below 360 dp with font scale at least 1.25.

## Validation

| Check | Result |
| --- | --- |
| SHA256 of supplied v1.4 package | PASS |
| Debug APK build | PASS |
| Release APK build | PASS |
| Android lint | PASS |
| Debug unit tests | PASS |
| `git diff --check` | PASS |
| RMX5303 install over existing app | PASS — ADB install with data preserved after the user connected the phone for this check |
| 320 dp / fontScale 1.5 visual inspection | PASS for library folder, settings root, Yandex search and own playlist, full audio player and queue; a wrapped search label was found and fixed |
| Queue action menu | PASS — save/load/clear actions visible at 320 dp / fontScale 1.5; no action executed |
| Physical playback, Yandex writes, PiP, large library performance and full TalkBack audit | NOT RUN |

The screenshots used for visual inspection remain outside the repository because they show personal media. The phone's original display size and font scale were restored after the narrow-screen check. This representative inspection does not prove visual fit on every screen or runtime behavior. Complete the remaining v1.4 acceptance scenarios before merging or releasing.
