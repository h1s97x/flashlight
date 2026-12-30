package com.zenkit.flashlight.ui

import com.zenkit.flashlight.domain.BrightnessPresetTarget
import com.zenkit.flashlight.domain.BrightnessPresets
import com.zenkit.flashlight.domain.BrightnessScale
import com.zenkit.flashlight.domain.FlashlightSettings
import com.zenkit.flashlight.domain.StrobeMode
import com.zenkit.flashlight.domain.StrobePattern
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
    /** 是否处于爆闪 / 信标闪烁模式（与 SOS 互斥）。 */
    val isStrobe: Boolean = false,
    /** 爆闪或信标的当前模式与频率（0.1Hz）。 */
    val strobeMode: StrobeMode = StrobeMode.STROBE,
    val strobeFrequencyTenths: Int = StrobePattern.STROBE_DEFAULT_TENTHS,
    /** 当前瞬间 LED 是否点亮：常亮为 true，SOS / 爆闪随节奏交替。 */
    val isLit: Boolean = false,
    /** SOS 最近执行的节奏步索引（0..17），未在 SOS 时为 -1，用于界面展示节奏进度。 */
    val sosStep: Int = -1,
    /** 闪光灯是否可用；被相机占用或系统标记不可用时为 false，恢复后回到 true。 */
    val torchAvailable: Boolean = true,
    val brightnessLevel: Int = 1,
    /** 屏幕补光降级模式下的亮度百分比（0..100），仅在设备不支持多级闪光灯调光时生效。 */
    val screenFillPercent: Int = 100,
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

    /** 有闪光灯但硬件不支持多级调光时，改用屏幕补光降级模式。 */
    val usesScreenFill: Boolean get() = hasFlash && !capabilities.supportsBrightness

    /** 当前亮度百分比（0..100）：多级调光按硬件档位换算，降级模式使用屏幕补光百分比。 */
    val brightnessPercent: Int
        get() = if (supportsBrightness) {
            BrightnessScale.percentForHardwareLevel(brightnessLevel, capabilities.maxBrightnessLevel)
        } else {
            BrightnessScale.clampPercent(screenFillPercent)
        }

    /** 双击滑杆回到的默认亮度百分比：多级调光取硬件默认档位，屏幕补光为 100%。 */
    val defaultBrightnessPercent: Int
        get() = if (supportsBrightness) {
            BrightnessScale.percentForHardwareLevel(
                capabilities.defaultBrightnessLevel,
                capabilities.maxBrightnessLevel,
            )
        } else {
            BrightnessScale.MAX_PERCENT
        }

    /** 当前设备能力下的快捷亮度档位（低 / 中 / 高）。 */
    val brightnessPresets: List<BrightnessPresetTarget>
        get() = BrightnessPresets.targetsFor(supportsBrightness, capabilities.maxBrightnessLevel)

    /** 定时关闭是否正在倒计时。 */
    val hasActiveTimer: Boolean get() = isOn && timerRemainingSeconds > 0

    /** 是否有需要持续按节拍驱动硬件的闪烁模式（SOS 或爆闪 / 信标）。 */
    val isBlinking: Boolean get() = isSos || isStrobe

    /** 是否需要前台会话服务持续驱动（SOS / 爆闪闪烁或定时关闭倒计时）。 */
    val needsSession: Boolean get() = isBlinking || hasActiveTimer
}
