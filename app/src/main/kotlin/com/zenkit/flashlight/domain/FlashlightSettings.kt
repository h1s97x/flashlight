package com.zenkit.flashlight.domain

/** 持久化设置；默认跟随系统外观、标准 SOS 速度、离开应用不自动关闭。 */
data class FlashlightSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val sosSpeed: SosSpeed = SosSpeed.STANDARD,
    val autoOffOnExit: Boolean = false,
    val strobeMode: StrobeMode = StrobeMode.STROBE,
    val strobeFrequencyTenths: Int = StrobePattern.STROBE_DEFAULT_TENTHS,
)

/**
 * 手电筒运行态快照，用于 Activity 重建或进程重启后的状态恢复。
 * [active] 表示应恢复照明；[sos] / [strobe] 为 true 时按 SOS 或爆闪 / 信标模式恢复（二者互斥）。
 * 定时关闭通过截止时间戳 [timerEndsAtMillis] 记录，重启后可换算剩余秒数。
 * [screenFillPercent] 是屏幕补光降级模式下的亮度百分比（0..100），仅在设备不支持多级闪光灯调光时生效。
 * [strobeMode] / [strobeFrequencyTenths] 记录爆闪或信标的模式与频率（0.1Hz），仅在 [strobe] 激活时写入快照。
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
)
