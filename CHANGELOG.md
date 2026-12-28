# Changelog

All notable changes to ZenKit Flashlight will be documented in this file.

The format is based on Keep a Changelog.

## [Unreleased]

### Changed

- Unified project license to Apache-2.0 (Copyright 2026 H1S97X).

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
