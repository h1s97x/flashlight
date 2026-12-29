package com.zenkit.flashlight.ui

import com.zenkit.flashlight.domain.FlashlightSettings
import com.zenkit.flashlight.hardware.TorchCapabilities

/** 需要以底部提示告知用户的一次性事件。 */
enum class FlashlightMessage {
    NO_FLASH,
    TURN_ON_FAILED,
    TURN_OFF_FAILED,
    TORCH_UNAVAILABLE,
    BRIGHTNESS_UNSUPPORTED,
    BRIGHTNESS_FAILED,
}

/** 主界面与设置页共享的单一状态源。 */
data class FlashlightUiState(
    val capabilities: TorchCapabilities,
    val settings: FlashlightSettings,
    val isOn: Boolean = false,
    val isSos: Boolean = false,
    /** 当前瞬间 LED 是否点亮：常亮为 true，SOS 随节奏交替。 */
    val isLit: Boolean = false,
    /** SOS 最近执行的节奏步索引（0..17），未在 SOS 时为 -1，用于界面展示节奏进度。 */
    val sosStep: Int = -1,
    /** 闪光灯是否可用；被相机占用或系统标记不可用时为 false，恢复后回到 true。 */
    val torchAvailable: Boolean = true,
    val brightnessLevel: Int = 1,
    /** 定时关闭选中的总秒数；0 表示未启用定时。 */
    val timerTotalSeconds: Int = 0,
    /** 定时关闭剩余秒数；到 0 时自动关闭当前照明。 */
    val timerRemainingSeconds: Int = 0,
    /** 定时关闭截止时刻（毫秒时间戳），用于进程重启后恢复剩余时长；未启用时为 0。 */
    val timerEndsAtMillis: Long = 0L,
    val message: FlashlightMessage? = null,
    /** 每次新提示自增，Compose 以此作为 LaunchedEffect key，重复同类提示也能再次展示。 */
    val messageId: Long = 0L,
) {
    val hasFlash: Boolean get() = capabilities.hasFlash
    val supportsBrightness: Boolean get() = capabilities.hasFlash && capabilities.supportsBrightness
    val canUseTorch: Boolean get() = hasFlash && torchAvailable
    /** 定时关闭是否正在倒计时。 */
    val hasActiveTimer: Boolean get() = isOn && timerRemainingSeconds > 0
}
