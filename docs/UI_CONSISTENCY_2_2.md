# Vako Player UI consistency 2.2 — implementation evidence

## Baseline and decision

ACK: implementation branch `codex/ui-consistency-icons-2-2` started from PR #38 head `64507af46883366b6c04123f81d422ffd8ec4619`. Dependency chain: PR #36 → #37 → #38 → this PR. `main` and PR #30–#35 were not rebased or merged. The installed APK before replacement had SHA-256 `649b014fe0a1de5bd3558ddcb871ff55ae3a0e469cba7d07e338b76c356220ef`; a binary hash alone cannot establish its source commit. The 2.2 package SHA256SUMS passed for all four supplied files. The user's personal screenshots and test captures remain outside the repository.

The icon assets come from Google Material Symbols **Rounded**, pinned at upstream commit `10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7`. All 36 requested names resolved as official 24px SVGs at that commit. `tools/import_material_symbols.py` converts selected paths into local 24dp Android vector drawables. `VakoIcon` maps actions to resources; Compose and Android View use the same resources with theme or VideoChrome tint. See [ICON_MAP.md](../ICON_MAP.md) and [third-party notices](../THIRD_PARTY_NOTICES.md). The Yandex letter `Я` remains the sole brand exception; the app icon and wordmark were not changed.

## Changes by package

| Package | Result |
| --- | --- |
| UI22-01/02 | Pin #38, inventory icons, replace action glyphs in Compose and custom video toolbar with Material vectors, retain Apache-2.0 license |
| UI22-03 | Mini seek has separate 48dp tap/drag area while media is prepared, preview time, RTL fraction and TalkBack `setProgress`; when not ready it collapses to a 3dp disabled strip |
| UI22-04 | Full-player Stop; notification Stop action and `MediaSession.Callback.onStop`; service clears foreground/notification and deactivates session without clearing saved media data |
| UI22-05 | Yandex track rows use same 56/64dp flat/divider contract as local tracks; tap still plays, download and menu remain, long press selection remains |
| UI22-06 | Wordmark and section adjacent; local playlist view shows playlist count; navigation handle separated from the four module buttons; hide/reveal preserved |
| UI22-07 | Current local/remote track gets a small play marker and semantic description; queue retains position, drag and item menu; header can jump to current |
| UI22-08/09/10 | Video grid title uses one-line ellipsis; folder menu groups navigation/organization/deletion; continue row is lighter; Yandex search uses its field and IME submit; video toolbar lock, unlock, PiP and previous/next use vectors |
| UI22-11/12 | Static and unit checks plus selected device checks below. Full TalkBack, all widths/OS versions and release performance remain open. |

No media engine, Yandex write flow, file operation or stored playlist format was changed. The Stop path ends playback and clears the mini player while leaving the queue snapshot and account data intact.

## Verification matrix

`PASS` below means the named check actually ran; partial checks are not promoted to a full pass.

| Check | Status and evidence |
| --- | --- |
| Debug/Release APK, lint, unit tests | PASS: `JAVA_HOME=/home/vspadmin/.local/share/vako-build/jdk-17.0.21+9 ANDROID_HOME=/home/vspadmin/.local/share/vako-build/sdk ./gradlew :app:assembleDebug :app:assembleRelease :app:lintDebug :app:testDebugUnitTest --offline` exited 0 |
| Diff whitespace | PASS: `git diff --check` exited 0 |
| A01 icon identifiers | PASS: Android resource compilation resolved all 36 vectors |
| A02 same action/resource | PASS by code inspection of `VakoIcon`, `ActionIcon`, `VideoAction` and video toolbar; Android-owned notification icons are a documented platform exception |
| A03 complete TalkBack semantics | NOT RUN: static labels/selected state added, no full accessibility traversal or instrumentation |
| A04 mini seek fraction/zero/disabled | PASS unit tests; on RMX5303 tap moved the position from 0:00 to about 1:41, drag back to about 1:00 in a 3:17 local item |
| A05 Stop dispatch/state | PASS on RMX5303 Android 16/API 36: in-app Stop and `cmd media_session dispatch stop` each produced inactive `STOPPED` session and no active Vako notification. Repeated Stop idempotence not instrumented. |
| A06 repeated/queued commands | NOT RUN |
| A07 local/Yandex row callbacks | Static review only; Yandex writes and destructive actions NOT RUN |
| A08 320dp/fontScale 1.5 | PASS for library root visual inspection only; all-screen layout suite NOT RUN |
| M01–M16 | Partial: local mini Play/tap/drag seek, full Stop, nav hide/reveal, video library opening passed. Square player, Yandex edits, lockscreen, video playback, TalkBack, 500-item queue and file operations NOT RUN. |
| API 29/31/33 coverage | NOT RUN; only RMX5303 Android 16/API 36 available |
| Before/after public screenshots | NOT RUN: device content contains private media; no anonymized fixture exists. Private inspection captures were not committed. |
| Release jank/PSS same-data comparison | NOT RUN: no paired release baseline and controlled fixture; no performance claim is made. |

For the 320dp check, the device's existing density override `272` and font scale `1.0` were recorded, temporarily set to density `360` and font scale `1.5`, then restored to `272` and `1.0` by a shell trap. Restoration was verified. The library root had reachable header actions, track menus, mini controls and four navigation destinations. This does not prove all sections at large text.

## Limits, conflicts and rollback

The 48dp mini seek target increases footer height only while a duration is known. It does not overlap transport buttons. System notification/lockscreen button placement remains OEM-controlled. The existing Media3 `PlayerView` owns its native transport controls; the custom video toolbar now uses Material Symbols. Android notification action icons remain platform drawables, outside Compose's icon family. The UI remains stacked on unmerged PR #36–#38; future merges of #30–#35 may need file-level conflict resolution in `MainActivity.kt`, `VideoModule.kt`, `VakoUi.kt` and `PlaybackService.kt`.

Rollback: revert only the 2.2 PR while keeping #36–#38. Do not clear app data, queues, history, downloaded files or Yandex credentials. After rollback, verify launch, local playback, notification controls, saved queue, folder navigation, video and theme settings. Review/merge/release require the owner's separate acceptance.
