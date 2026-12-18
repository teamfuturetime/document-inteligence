# Android theme preference — Issue187

The **Giao diện** control above the connection panel offers **Theo hệ thống**,
**Sáng**, and **Tối** before and after login. Radio selection and text identify
the choice. System is the default; explicit Light/Dark override OS night mode.
App-owned Material content changes without a manual Activity restart or navigation
reset. System picker/DocumentsUI windows remain OS-owned.
Status icons follow the app surface. System navigation keeps the OS appearance
selected by `enableEdgeToEdge`, avoiding an app light flag/OS contrast-scrim mismatch.

## State and storage

`ThemeViewModel` owns the one root state. `MainActivity` resolves it with
`isSystemInDarkTheme()` and supplies the existing Material palettes/typography to
the entire shell. Selection/session/upload/review ViewModels are unchanged.

`FileThemePreferenceStorage` uses platform `AtomicFile` at app-private
`files/theme-preference/mode`. Only stable UTF8 values `system`, `light`, `dark`
are written, on an IO dispatcher; no ordinal, session, URI, draft or document is
stored. Reads are bounded. No new dependency or permission is needed. Missing
values resolve to System. Invalid values/read failures resolve to System with an
explanatory notice where appropriate. Failed writes select safe System for this
runtime and display **Chưa lưu được**: an older persisted choice can return on
restart. Success requires a synced write and readback. Unrelated data is untouched.

## Verification and attribution

Use pinned commands in [Android README](../../android/README.md). Instrumentation
compilation is not native execution. Focused classes:

- `ThemePreferenceNativeTest`: actual OS-mode changes, root Material scheme,
  recreation, invalid storage and real app-private write failure.
- `ThemeControlComposeTest`: controlled OS-state colors, selected semantics,
  accessible labels and busy/error states.
- `ThemeLayoutSmokeTest`: actual font/orientation, reachable controls and images
  in both palettes. Arguments: `theme_mode=light|dark`,
  `orientation=portrait|landscape`, safe unique `capture_label`.
- `ThemeWorkflowNativeTest`: authenticated HTTP/SQLite/Tesseract with a controlled
  synthetic provider URI. Draft/owner/context/prediction preservation, explicit
  null, confirm/export eligibility, logout and fixture-expired sessions. History
  observations guard against implicit document writes.

Use `expected_api=24` or `36` with the existing runner only on an owned disposable
emulator. Default API36 guard is unchanged. Use isolated backend/DB state and
verify port ownership. API24's test-only night helper uses Android7's
`IUiModeManager.setNightMode` Binder command; API36 uses `cmd uimode night`.
Service acknowledgement precedes configuration/recreation: wait for delivery
and UI idle before launching the next test Activity.

Test APIs separately. Layout covers portrait/landscape, font1.0/1.3 and both
palettes. Restart evidence includes real host force-stop and a new PID;
recreation alone is insufficient. Record raw night/font/rotation, restore
effective settings then absent overrides, and verify independently. Keep failed
attempts, wrapper failures and repairs.

Activity-window PixelCopy excludes separate dialog windows on newer APIs. Keep
that image and add a system screenshot of the visible dialog for visual review.
Do not mistake a background Activity image for dialog evidence.

Local packet: `runtime/issue187-android-theme-preference/`, with per-run source,
commands, XML/logs, screenshots, restart/cleanup receipts and hashes. Raw files
remain outside Git and need an authorized restricted handoff. Historical evidence
is not fresh execution. Layout configurations and restart probes are not added
to unique JUnit totals. No real-device, TalkBack, whole-app WCAG, OCR-quality or
production-release acceptance is asserted. Independent review and Leader
acceptance remain separate gates.
