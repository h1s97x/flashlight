# ZenKit 手电筒（ZenKit Flashlight）

面向国内使用习惯的 Android 原生手电筒应用，全简体中文界面，无 GMS、无广告、无联网、无统计，是 ZenKit 中文化工具套件的一员。

当前版本：`0.1.0`（MVP）。

## 功能

- 基于 `CameraManager` 的手电筒开关：无需打开相机、不申请 `CAMERA` 权限，也不声明网络权限
- 232dp 主开关大按钮：按压缩放动画、点亮光晕，SOS 时按节奏呼吸（不做整屏高频闪烁）
- 开关状态恢复：常亮恢复为常亮，保存的 SOS 状态重新进入 SOS 节奏；恢复失败时回退为关闭并提示
- SOS 闪烁模式：标准摩斯电码 `··· --- ···`（18 步 / 34 个时长单位），支持慢 / 标准 / 快三档速度
- 亮度档位：Android 13（API 33）及以上且硬件提供多档强度时显示滑杆并实时生效；不支持时在界面明确说明
- 无闪光灯设备提示与“手电筒暂不可用”提示
- 设置页：主题（跟随系统 / 浅色 / 深色）、离开应用时自动关闭、SOS 节奏速度、关于与隐私说明
- 深色模式：沿用 ZenKit Clock 的配色、圆角与渐变背景风格
- 自定义 Canvas 图标，不依赖扩展图标库

## 技术栈

- Kotlin 2.4.21，AGP 9.4.1（内置 Kotlin），Gradle 9.8.2，JVM 17
- Jetpack Compose + Material 3，Activity Compose，Lifecycle ViewModel / StateFlow
- `minSdk 26`，`compileSdk / targetSdk 36`
- 共享 `com.zenkit:common`（通过 `-PzenkitCommonPath=...` 的 `includeBuild` 接入，本仓库未修改 `zenkit-common`）
- 纯同步 ViewModel 状态机 + 手动依赖注入（`AppContainer`），持久化使用 `SharedPreferences` + 版本化文本编解码

## 工程结构

```
app/src/main/kotlin/com/zenkit/flashlight/
├── AppContainer.kt / FlashlightApplication.kt / MainActivity.kt
├── domain/      ThemeMode、SosSpeed / SosPattern、FlashlightSettings、SavedTorchState
├── data/        KeyValueStore、SharedPreferencesStore、FlashlightStateCodec、FlashlightStore
├── hardware/    TorchController 接口与 AndroidTorchController（CameraManager）
└── ui/          FlashlightApp、FlashlightViewModel、FlashlightUiState、界面文案映射
    ├── theme/   FlashlightTheme（Light / Dark 调色板、圆角、排版）
    ├── components/ PowerButton、FlashlightCard / SegmentedControl / ToggleRow 等、Canvas 图标
    └── screen/  HomeScreen、SettingsScreen
app/src/test/java/com/zenkit/flashlight/
├── domain/      SosPatternTest
├── data/        FlashlightStateCodecTest、PreferencesFlashlightStoreTest
└── ui/          FlashlightViewModelTest（Fake 控制器 / 存储驱动全部状态迁移）
```

## 构建与测试

需要 JDK 17 与 Android SDK 36，并准备好同级的 `zenkit-common` 仓库：

```bash
./gradlew :app:testDebugUnitTest -PzenkitCommonPath=F:/code/h1s97x/zenkit-common --offline
./gradlew :app:assembleDebug -PzenkitCommonPath=F:/code/h1s97x/zenkit-common --offline
```

Debug APK 输出在 `app/build/outputs/apk/debug/app-debug.apk`。版本号由根目录 `gradle.properties` 的 `VERSION_NAME` / `VERSION_CODE` 管理。

## 权限与隐私

- 不申请 `CAMERA`、网络或存储权限，仅声明 `android.hardware.camera.flash`（`required=false`）用于应用商店设备过滤
- 所有设置与手电筒快照只保存在本机 `SharedPreferences`（`flashlight_prefs`）中
- 不包含广告、统计、账号或联网代码

## 已知限制

详见 [TODO.md](TODO.md)。要点：

- 应用图标为占位自适应图标（现有图标包中没有 `flashlight`）
- SOS 由界面层协程驱动，未使用前台服务：退到后台或息屏会停止 SOS
- 亮度档位仅在 Android 13+ 且硬件支持多档强度时可用

## 许可证

本项目采用 [Apache License 2.0](LICENSE)。

Copyright 2026 H1S97X
