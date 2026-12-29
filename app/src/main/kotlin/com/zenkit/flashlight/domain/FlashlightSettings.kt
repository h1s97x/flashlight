package com.zenkit.flashlight.domain

/** 持久化设置；默认跟随系统外观、标准 SOS 速度、离开应用不自动关闭。 */
data class FlashlightSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val sosSpeed: SosSpeed = SosSpeed.STANDARD,
    val autoOffOnExit: Boolean = false,
)

/**
 * 手电筒运行态快照，用于 Activity 重建或进程重启后的状态恢复。
 * [active] 表示应恢复照明；[sos] 为 true 时按 SOS 模式恢复。
 * 定时关闭通过截止时间戳 [timerEndsAtMillis] 记录，重启后可换算剩余秒数。
 */
data class SavedTorchState(
    val active: Boolean = false,
    val sos: Boolean = false,
    val brightnessLevel: Int = 1,
    val timerTotalSeconds: Int = 0,
    val timerEndsAtMillis: Long = 0L,
)
