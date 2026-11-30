# Bugreport #41 — code fixes before device test

Base: `codex/ui-consistency-icons-2-2` at `d9c895796a0ee68390eafcea49915ad867adacfa` (PR #40).

| Item | Change | Build/source review | Device test |
| --- | --- | --- | --- |
| BR-03 PiP close | Pause and save video when a PiP session reaches `onStop`; ordinary visible PiP keeps playing. | PASS | NOT RUN |
| BR-02 media card | Put Stop in compact notification actions and use Stop on notification dismissal. Full-player Stop remains available. | PASS | NOT RUN |
| BR-04 hidden tabs | Remove the hidden navigation's 48 dp footer and mini-player handle. Restore via an upward bottom-edge swipe or Appearance setting. | PASS | NOT RUN |
| BR-01 track tap | Preserve configured Play / Queue / Next behavior. Show track-specific queue feedback and explain the setting. | PASS (code review) | NOT RUN |

Verification: Debug and Release builds, `lintDebug`, unit tests, and `git diff --check` passed locally. No APK from this branch has been installed or tested on a device yet. Pending manual checks: PiP close and return, media notification in compact/expanded forms, navigation with and without mini-player, local/Yandex tap modes, OEM/system × behavior, widths 320/360/390 dp, font scales 1.0/1.5, and TalkBack. A missing system × is an OEM behavior, not an app UI guarantee.

Do not publish private screencasts, screenshots, media names, or account data. Revert this PR to roll back; no data migration is involved.
