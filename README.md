# 手电筒

面向 Android 的本地手电筒应用。全中文界面，无需打开相机，不联网、无广告、无统计。

## 主要功能

- 主开关：基于 `CameraManager` 控制闪光灯，不需要申请相机权限，也不声明网络权限。
- SOS 闪烁：按国际摩斯码 `··· --- ···` 循环闪烁，支持慢速 / 标准 / 快速三档节奏。
- 亮度档位：Android 13 及以上且闪光灯硬件支持多档强度时显示滑杆并实时生效；不支持时在界面中说明。
- 状态恢复：重新打开应用时恢复上次的常亮或 SOS 状态，恢复失败则回退为关闭并提示。
- 异常提示：设备没有闪光灯，或闪光灯被相机等其他应用占用时给出提示。
- 设置：主题（跟随系统 / 浅色 / 深色）、离开应用时自动关闭、SOS 速度、关于与隐私说明。
- 深浅色界面跟随系统切换。

## 系统要求

- Android 8.0（API 26）及以上，targetSdk 36。
- 设备需具备闪光灯；可调亮度需要 Android 13 及以上且硬件支持多档强度。

## 安装与构建

需要 JDK 17 及以上与 Android SDK（compileSdk 36）。项目依赖本地共享库 zenkit-common，构建前需先将其发布到本地 Maven 仓库，或按项目配置通过 `-PzenkitCommonPath` 传入其路径。

```bash
./gradlew :app:assembleDebug -PzenkitCommonPath=<zenkit-common 路径>
```

Debug APK 输出到 `app/build/outputs/apk/debug/app-debug.apk`。

## 权限与隐私

- 不申请任何运行时权限，不申请相机、网络、存储权限；仅声明 `android.hardware.camera.flash`（非必需）用于应用商店设备过滤。
- 设置与手电筒状态只保存在本机，不会上传。
- 不含广告、统计、账号或联网代码。

## 已知限制

- SOS 由界面层驱动，没有使用前台服务，退到后台或息屏后会停止闪烁。
- 亮度档位仅在 Android 13 及以上且硬件支持多档强度时可用，其余设备使用系统默认亮度。

## 许可证

本项目采用 Apache License 2.0，详见 [LICENSE](LICENSE)。

Copyright 2026 H1S97X
