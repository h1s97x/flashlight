# Changelog

All notable changes to Flashlight will be documented in this file.

The format is based on Keep a Changelog.

## [Unreleased]

## [0.0.6] - 2027-01-01

### Added

- CI 流水线与覆盖率门禁：`.cnb.yml` 的 `main.pull_request` 新增 `pull-request-check`，PR 创建、重新打开或源分支推送时运行 `:app:testDebugUnitTest`、`:app:assembleDebug`、`:app:ktlintCheck`、`:app:koverXmlReportDebug`、`:app:koverVerifyDebug`，不引用密钥、不同步 GitHub；`main.push` 的 `build-and-test` 同步补齐 Kover 报告与门槛校验任务，`sync-to-github` 仍只在 `main.push` 执行。
- Kover 行覆盖率门槛：`app/build.gradle.kts` 为 debug 变体配置验证规则 `minBound(24)`，行覆盖率不得低于 24%（当前基线 28.76%，1041 / 3620 行），低于门槛时 `koverVerifyDebug` 失败。

### Changed

- README 新增「CI 与覆盖率」章节，同步更新 `docs/ENGINEERING.md` 的 CI 命令、覆盖率门槛、基线数据（12 个测试类 / 113 项单测）与分包覆盖情况，并在 TODO 记录工程化项与 CNB 服务端待验证项；不改变业务功能，不新增运行时依赖。
- Release version `0.0.6` (`VERSION_NAME=0.0.6`, `VERSION_CODE=6`).

## [0.0.5] - 2026-12-31

### Added

- Steady-on foreground notification and quick actions: new opt-in "常亮时显示常驻通知" setting (off by default, persisted in settings codec v3 with backwards-compatible v1 / v2 decoding); while enabled the session service stays alive during steady light and shows the current brightness or screen-fill percent plus remaining timer in the notification, with brightness −5% / +5%, timer cycle (off → 5 → 15 → 30 minutes) and stop actions handled directly by the service via `startService` intents; leaving the app with auto-off enabled ends both light and notification, and widgets refresh after every action.
- Perceptual brightness mapping: hardware levels and 0–100% slider percent now convert through a gamma 2.2 curve (5 levels map to 0 / 53 / 73 / 88 / 100); reverse mapping picks the nearest perceptual level with ties going to the higher level, preserving round trips and volume-key one-level stepping on 2–10 level hardware; screen-fill snapping stays at 5% steps.
- Brightness fallback hardening: `TorchController.turnOn` now returns `TorchTurnOnResult` (`SUCCESS` / `FALLBACK` / `FAILURE`); when `turnOnTorchWithStrengthLevel` throws `UnsupportedOperationException` or `IllegalArgumentException` the controller falls back to `setTorchMode(true)` and reports `FALLBACK`, while other errors report `FAILURE`. The UI tracks `brightnessFallback`, shows a persistent stage notice plus a one-shot Snackbar on entering fallback, and clears it on turn-off, source switch or successful recovery; restore marks fallback without a startup Snackbar.

### Changed

- Release version `0.0.5` (`VERSION_NAME=0.0.5`, `VERSION_CODE=5`).
- Foreground service special-use subtype, home stage, settings and strings document the steady notification controls, brightness fallback notice and new string resources.
- README / TODO document steady notification actions, perceptual dimming, fallback behavior, updated limitations and pending device verification.

### Tests

- Added unit tests for persisted steady notification policy, session action routing (hardware / screen-fill brightness, timer cycle, stop, failure), gamma perceptual mapping / snapping / round trips, preset targets, fallback state and one-shot prompt behavior, restore without Snackbar, source-switch cleanup and blinking fallback paths; 113 JVM tests total, `assembleDebug` and `ktlintCheck` pass.

### Limitations

- No emulator or physical-device verification this round: steady notification permission request / denial, lock-screen and collapsed notification action visibility, Android 14+ dismiss behavior, background foreground-service restrictions, vendor battery / force-stop behavior, notification action timing and widget refresh on device; real gamma curve calibration across devices, thermal throttling / actual strength readback and the OEM fallback exception path remain unverified on device. Previous 0.0.3 / 0.0.4 device-only items remain pending.

## [0.0.4] - 2026-12-31

### Added

- Independent screen fill source: multi-level devices can freely switch between hardware flashlight and screen fill from the home stage or settings; devices without a flashlight use screen fill automatically; screen-only operation drives steady light, SOS, strobe and beacon through the fill surface without touching the flashlight hardware and ignores hardware callbacks.
- Screen light color presets: 7 ARGB presets (white / warm / cool / red / green / blue / amber) with base-to-highlight blending across the 0–100% brightness range, selectable from a horizontally scrollable accessibility-labelled swatch row on both the home stage and settings; the selected preset is persisted in settings.
- Screen SOS and strobe: the state machine and foreground session service drive screen on / off rhythm when screen-only or when no flashlight exists; widget, Quick Settings tile, volume key brightness and main stage visuals reflect the screen source.
- Codec v2 for settings (screen fill source and preset) and torch snapshots (screen fill source) with full v1 decoding compatibility and safe defaults for malformed records.

### Changed

- Source switching while lit turns off the old hardware before switching; failed hardware turn-off / turn-on keeps the previous source and state and reports an error; switching during blinking resets the rhythm for the next step.
- No-flash devices no longer dead-end with a "no flash" error: they get a working screen fill stage, SOS, strobe, quick actions and snapshot restore; hardware-unavailable messages remain for occupied flashlights.
- Home stage always shows the controls and fill surface with preset-derived colors; fallback notices now distinguish missing flashlight, manual screen mode and unsupported hardware dimming; settings adds a light source section and color row, and the about section mentions screen fill.
- Release version `0.0.4` (`VERSION_NAME=0.0.4`, `VERSION_CODE=4`).
- README / TODO document screen fill source switching, color presets, screen SOS / strobe, updated limitations and pending device verification.

### Tests

- Added unit tests for screen light presets / ARGB blending, v2 codec encode-decode and v1 legacy compatibility, manual screen source switching (including steady / blinking / failure paths and hardware event isolation), no-flash steady / SOS / strobe / restore flows, color preset persistence, screen-only widget states and updated quick-action no-flash behavior; 103 JVM tests total, `assembleDebug` and `ktlintCheck` pass.

### Limitations

- No emulator or physical-device verification this round: real preset colors and brightness, full-screen brightness heat / glare / burn-in risk, window brightness restore after leaving screen fill, source switching on real hardware, screen SOS / strobe timing and background / lock-screen visibility, no-flash devices and upgrade from 0.0.3 snapshots remain unverified on device.

## [0.0.3] - 2026-12-31

### Added

- Quick brightness presets: low / medium / high pill chips derived from the device capabilities (hardware levels for multi-level dimming, 25% / 50% / 100% for screen-fill fallback), applied and persisted on tap; pure `BrightnessPresets` logic with unit tests.
- App Shortcuts (`shortcuts.xml`): four static shortcuts for toggle / on / off / SOS, targeting the transparent `QuickActionActivity`.
- Home screen widgets: 1x1 small layout (tap to toggle) and 2x1 wide layout (with an SOS button), state mapper and updater covering off / on / SOS / strobe / beacon / unavailable, driven by an internal non-exported receiver.
- External Intent quick entry: transparent exported `QuickActionActivity` handling `TOGGLE`, `ON`, `OFF`, `SOS`, `STROBE`, `TIMER`, `BRIGHTNESS` and generic `QUICK` actions with validated extras (`TIMER_MINUTES` 0–30, `BRIGHTNESS_PERCENT` 0–100, `COMMAND`), sharing the ViewModel state machine with the UI.
- Strobe and beacon modes: adjustable-frequency strobe (1.0–10.0Hz, step 1.0Hz, 25% duty) and beacon (0.5–2.0Hz, step 0.5Hz, 70% duty); main screen mode toggle, mode switch, frequency steppers and strong-light safety warning; foreground service drives both modes with a phase-preserving clock that skips missed beats.
- Strobe / beacon mode and frequency are persisted in settings and active torch snapshots with backward-compatible codec fields; main UI, widget, Quick Settings tile, notification and external `STROBE` / `QUICK strobe` entry all reflect strobe / beacon state; strobe works with the auto-off timer and the "turn off on leaving" setting.

### Changed

- Brightness arc dragging now only previews hardware level or screen-fill percent and commits / persists once on release, cancel or accessibility `setProgress`; failed previews stay silent while failed commits keep the previous level and report an error.
- Timer expiry now stops SOS, strobe or beacon as well as steady light; background behavior, notification text and the auto-off setting description cover strobe / beacon.
- Release version `0.0.3` (`VERSION_NAME=0.0.3`, `VERSION_CODE=3`).
- README / TODO document quick presets, shortcuts, widgets, external Intent contract, strobe / beacon behavior, permissions and unverified device-only items.

### Tests

- Added unit tests for brightness preset targets, drag-preview commit / failure paths, quick action parsing and state machine, widget state / layout mapping, strobe pattern / clock math, strobe codec backwards compatibility and ViewModel strobe / beacon state flows; 94 JVM tests total, `assembleDebug` and `ktlintCheck` pass.

### Limitations

- No emulator or physical-device verification this round: launcher shortcuts, widget rendering / resizing / taps, exported Intent dispatch, real strobe / beacon timing, thermal throttling, hardware brightness levels and notification / tile visuals remain unverified on device.

## [0.0.2] - 2026-12-30

### Added

- v2 frontend foundation: `FlashlightMotion` motion tokens (durations, easings, press / bounce springs, stagger steps) and `FlashlightInteractions` (press-bounce modifier, lightweight haptics, staggered entrance modifier).
- Extended `FlashlightPalette` with background glow, soft accent, scrim and explicit Material 3 surface roles for both light and dark themes.
- Home screen SOS rhythm indicator: `FlashlightUiState.sosStep` tracks the current step (0..17) and expands a 9-symbol Morse progress row while SOS is running.
- Quick brightness presets: pure Kotlin `BrightnessPresets` derives low / medium / high levels from the hardware maximum, shown as pill chips with 48dp touch targets, plus 3 unit tests.
- `FlashEmptyState` card for devices without a flashlight; the torch-unavailable notice now expands / collapses with animation.
- Dedicated light and night window background resources for a dark-mode-correct cold start.
- ZenKit icon pack v2.1 `flashlight` adaptive icon (legacy mipmap bitmaps at all densities plus 432px background / foreground), replacing the placeholder vector drawables.
- Auto-off timer: `AutoOffTimer` presets (off / 5 / 15 / 30 minutes), home screen countdown card with `mm:ss` remaining time, expiry turns off steady light or SOS and clears the timer; the deadline is persisted in `SavedTorchState` so an app restart resumes the remaining countdown; 6 new unit tests (4 timer flow + timer snapshot codec + deadline restore).
- Foreground session service (`FlashlightSessionService`, `specialUse`) with a persistent notification that keeps SOS blinking and the auto-off timer running in the background / on the lock screen, with a notification stop action; app and service share one `FlashlightViewModel` in `AppContainer`.
- Quick Settings tile (`FlashlightTileService`) showing on / off / SOS / unavailable state and toggling the torch on tap.
- Launch screen resources (centered icon layer-list for API 26-30, Android 12+ `windowSplashScreenBackground` / `windowSplashScreenAnimatedIcon` themes for light and night) and an adaptive-icon `<monochrome>` layer.
- ColorOS-style main stage: centered state title (`手电筒开` / `手电筒关`), blurred dark scene background, nearly full-screen deep-gray rounded card, bottom-centered glowing flashlight icon as power switch, SOS / timer pills and `mm:ss` timer countdown with dropdown presets.
- Custom Canvas arc brightness slider: follows the finger in real time, snaps to hardware levels (or 5% steps in screen-fill fallback) on release, tick dots as scale hint, spring / haptic feedback, beam and halo that expand with brightness, chromatic dispersion edges at high brightness, long-press for max and double-tap for default.
- Percent-based brightness control (`BrightnessScale`, `BrightnessArc`): maps the 0–100 slider to Android 13+ multi-level torch strength and adds the screen-fill fallback for single-level / pre-Android 13 devices (`screenBrightness = 1f`, warm-white / white fill stage and explicit notice; no `WRITE_SETTINGS`), plus volume-key ±5% fine adjustment in the activity.
- Persist brightness percent / screen-fill percent in torch snapshots; add pure unit tests for brightness mapping / clamping / snapping, arc angle and touch-point conversion, geometry monotonicity, fallback persistence / restore, volume-key hardware stepping, timer suspend / expired-restart paths, notification stop-failure persistence, expired SOS restart and codec write normalization (61 JVM tests total).

### Changed

- Release version `0.0.2` (`VERSION_NAME=0.0.2`, `VERSION_CODE=2`), packaging the ColorOS stage UI, percentage dimming, foreground session service, quick Settings tile, auto-off timer and robustness fixes above.
- Background behaviour: SOS and auto-off timer now continue via the foreground service; only the "turn off when leaving the app" setting stops SOS on background, and the setting description / README / TODO were updated accordingly.
- Permissions: declared `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_SPECIAL_USE`; Android 13+ requests `POST_NOTIFICATIONS` when a session starts (denial still lets the service run).
- CHANGELOG opening line now says "Flashlight" instead of "ZenKit Flashlight"; historical entries are unchanged.
- Unified project license to Apache-2.0 (Copyright 2026 H1S97X).
- Visual refresh: 26dp card / 30dp large / 16dp small radii, power button press-to-0.92 spring with lit halo and two expanding rings, spring-sliding segmented control indicator, fully tappable toggle rows, 48dp touch targets and tabular numerals.
- Motion refresh: staggered section entrance on home and settings, animated state title / subtitle / brightness value transitions, slide + fade navigation between home and settings, layered background glow that breathes with torch and SOS state.
- Dark-mode adaptation: deeper glow / accent / scrim palette and layered surfaces so no default Material colors leak into controls.
- Updated README features / limitations and TODO upgrade notes.
- Main screen now uses the fixed dark ColorOS stage independent of theme (settings keeps light / dark theming); status / navigation bar icons stay light on the main screen.
- Torch off continues to use the public `CameraManager.setTorchMode(id, false)` because Android SDK does not expose `CameraManager.turnOffTorch()`.
- README / TODO document the new stage UI, arc slider gestures, screen-fill fallback, volume-key control and pending real-device verification items.

### Fixed

- Keep the screen on (`FLAG_KEEP_SCREEN_ON`) while the torch or SOS is active, so screen timeout no longer interrupts SOS blinking mid-cycle.
- Volume keys now always move at least one hardware brightness level when multi-level dimming is supported, so repeated presses no longer appear stuck on devices where a 5% step maps back to the same level; zero deltas are ignored.
- Auto-off timer catches up from the persisted deadline after the main thread is suspended / the device sleeps, and never grows when the wall clock moves backwards; a timer that expired while the app process was dead is now respected on restart (torch stays off and the stale snapshot is cleared instead of turning back on).
- Stopping SOS now keeps the SOS state and reports a failure when the torch cannot be turned off, matching steady-light behavior instead of showing "off" while the LED may still be lit.
- The timer pill is disabled when the torch is off and no timer is active, and the arc brightness slider exposes an accessibility `setProgress` action that reuses snap and commit behavior.
- The notification "stop" action now keeps the foreground session and notification alive when extinguishing fails (while SOS or the timer is still active), instead of stopping the service and leaving SOS blinking or the countdown without a driver; the user can retry from the notification.
- Home stage SOS / timer pills and the header settings button now expose full 48dp touch targets while keeping the compact 38dp pill visuals.
- Settings segmented controls now keep every segment's clickable height at the full 48dp while retaining the 4dp inset selection pill.

## [0.0.1] - 2026-12-29

### 变更

- 套件统一发布：版本号统一为 `0.0.1`（`VERSION_NAME=0.0.1`，`VERSION_CODE=1`），与 ZenKit 其余 App 对齐。
- 包名 / `applicationId` 未改动，功能与代码逻辑无变更。

## [0.1.0] - 2026-12-28

### Added

- Repository scaffold for Android-native ZenKit Flashlight (Kotlin 2.4.21, Compose, Material 3, AGP 9.4.1, Gradle 9.8.2).
- Pure Kotlin domain: `ThemeMode`, `SosSpeed` / `SosPattern` (international Morse SOS `··· --- ···` timing), `FlashlightSettings` and `SavedTorchState`.
- Unit tests for SOS step structure, cycle duration, speed scaling and default settings.
- Data layer: `FlashlightStore` / `PreferencesFlashlightStore` with versioned, corruption-tolerant `FlashlightStateCodec` for settings and torch snapshot persistence, plus unit tests.
- Hardware layer: `AndroidTorchController` using `CameraManager.setTorchMode` (no CAMERA permission) and Android 13+ `turnOnTorchWithStrengthLevel` when multiple strength levels are advertised; gracefully degrades to default brightness or reports failure.
- UI layer: ZenKit-style Compose theme (light/dark palettes, gradient background, rounded cards, Canvas icons), home screen with 232dp power button (press scale + glow), SOS card, brightness slider and notice cards, settings screen (theme, auto-off on leaving, SOS speed, about, privacy), and Chinese string resources.
- `FlashlightViewModel` state machine (steady toggle, SOS step scheduling, brightness clamping and immediate/deferred application, external torch callbacks, unavailable handling, background auto-off, saved state restoration) with 20 unit tests using fake controller/store.
- Finalized README features/build/permissions/limitations and TODO limitation notes.
- Added LICENSE.
