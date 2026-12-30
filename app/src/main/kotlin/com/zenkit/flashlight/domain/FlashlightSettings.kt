package com.zenkit.flashlight.domain

/** 持久化设置；默认跟随系统外观、标准 SOS 速度、离开应用不自动关闭。 */
data class FlashlightSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val sosSpeed: SosSpeed = SosSpeed.STANDARD,
    val autoOffOnExit: Boolean = false,
    val strobeMode: StrobeMode = StrobeMode.STROBE,
    val strobeFrequencyTenths: Int = StrobePattern.STROBE_DEFAULT_TENTHS,
    /** 是否手动优先使用屏幕补光；无闪光灯设备始终使用屏幕补光，单级闪光灯默认自动降级。 */
    val screenFillEnabled: Boolean = false,
    /** 屏幕补光的颜色预设。 */
    val screenLightPreset: ScreenLightPreset = ScreenLightPreset.WARM,
    /** 常亮期间是否保留前台通知并提供亮度 / 定时 / 关闭快捷动作。 */
    val steadyNotification: Boolean = false,
)

/**
 * 手电筒运行态快照，用于 Activity 重建或进程重启后的状态恢复。
 * [active] 表示应恢复照明；[sos] / [strobe] 为 true 时按 SOS 或爆闪 / 信标模式恢复（二者互斥）。
 * 定时关闭通过截止时间戳 [timerEndsAtMillis] 记录，重启后可换算剩余秒数。
 * [screenFillPercent] 是屏幕补光模式下的亮度百分比（0..100），在设备不支持多级闪光灯调光、
 * 无闪光灯或用户手动选择屏幕补光时生效。
 * [strobeMode] / [strobeFrequencyTenths] 记录爆闪或信标的模式与频率（0.1Hz），仅在 [strobe] 激活时写入快照。
 * [screenFill] 记录当前激活的照明是否使用屏幕补光。
 */
data class SavedTorchState(
    val active: Boolean = false,
    val sos: Boolean = false,
    val brightnessLevel: Int = 1,
    val timerTotalSeconds: Int = 0,
    val timerEndsAtMillis: Long = 0L,
    val screenFillPercent: Int = 100,
    val strobe: Boolean = false,
    val strobeMode: StrobeMode = StrobeMode.STROBE,
    val strobeFrequencyTenths: Int = StrobePattern.STROBE_DEFAULT_TENTHS,
    val screenFill: Boolean = false,
)
