# Bugreport #41 — code fixes before device test

Base: `codex/ui-consistency-icons-2-2` at `d9c895796a0ee68390eafcea49915ad867adacfa` (PR #40).

| Item | Change | Build/source review | Device test |
| --- | --- | --- | --- |
| BR-03 PiP close | Pause and save video when a PiP session reaches `onStop`; ordinary visible PiP keeps playing. | PASS | PASS: video kept playing in PiP; system × closed it, Activity became STOPPED, app audio tracks became inactive. |
| BR-02 media card | Put Stop in compact notification actions and use Stop on notification dismissal. Full-player Stop remains available. | PASS | PASS for internal Stop: MediaSession STOPPED/inactive and notification removed. OEM card did not show a × or Stop button. Notification dismissal path NOT RUN. |
| BR-04 hidden tabs | Remove the hidden navigation's 48 dp footer and mini-player handle. Restore via an upward bottom-edge swipe or Appearance setting. | PASS | PASS with mini-player and without: no extra footer; swipe restored tabs. |
| BR-01 track tap | Preserve configured Play / Queue / Next behavior. Show track-specific queue feedback and explain the setting. | PASS | PASS on local tracks for Play and Next; Next kept the current item and showed a readable themed snackbar. Queue mode and Yandex tracks NOT RUN. |

Verification: Debug and Release builds, `lintDebug`, unit tests, and `git diff --check` passed locally. Debug APK installed with `adb install -r` on RMX5303, Android API 36, preserving app data. Manual checks above were performed on the phone at its existing 720 px width / 272 dpi override and font scale 1.0. Pending: notification dismissal, Queue tap mode and Yandex tracks, repeated PiP return/orientation/lock, widths 320/360/390 dp, font scale 1.5, and TalkBack. This realme firmware shows a media card without a × or Stop button despite the notification carrying a Stop action; the full-player Stop is the verified fallback.

Do not publish private screencasts, screenshots, media names, or account data. Revert this PR to roll back; no data migration is involved.
