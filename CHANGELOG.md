# Changelog

All notable changes to ZenKit Flashlight will be documented in this file.

The format is based on Keep a Changelog.

## [Unreleased]

### Added

- Repository scaffold for Android-native ZenKit Flashlight (Kotlin 2.4.21, Compose, Material 3, AGP 9.4.1, Gradle 9.8.2).
- Pure Kotlin domain: `ThemeMode`, `SosSpeed` / `SosPattern` (international Morse SOS `··· --- ···` timing), `FlashlightSettings` and `SavedTorchState`.
- Unit tests for SOS step structure, cycle duration, speed scaling and default settings.
- Data layer: `FlashlightStore` / `PreferencesFlashlightStore` with versioned, corruption-tolerant `FlashlightStateCodec` for settings and torch snapshot persistence, plus unit tests.
- Hardware layer: `AndroidTorchController` using `CameraManager.setTorchMode` (no CAMERA permission) and Android 13+ `turnOnTorchWithStrengthLevel` when multiple strength levels are advertised; gracefully degrades to default brightness or reports failure.
