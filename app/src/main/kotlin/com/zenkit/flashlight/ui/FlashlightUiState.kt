package com.zenkit.flashlight.ui

import com.zenkit.flashlight.domain.BrightnessPresetTarget
import com.zenkit.flashlight.domain.BrightnessPresets
import com.zenkit.flashlight.domain.BrightnessScale
import com.zenkit.flashlight.domain.FlashlightSettings
import com.zenkit.flashlight.domain.LightSource
import com.zenkit.flashlight.domain.ScreenLightPreset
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
    BRIGHTNESS_FALLBACK,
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
    /** 硬件多档调光接口不可用，当前以默认亮度点亮且亮度不受档位控制。 */
    val brightnessFallback: Boolean = false,
    val brightnessLevel: Int = 1,
    /** 屏幕补光模式下的亮度百分比（0..100）。 */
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

    /** 当前是否使用屏幕补光：无闪光灯、手动开启补光，或单级闪光灯自动降级。 */
    val usesScreenFill: Boolean
        get() = !hasFlash || settings.screenFillEnabled || (hasFlash && !capabilities.supportsBrightness)

    /**
     * 是否只驱动屏幕补光而不触碰硬件闪光灯：无闪光灯或用户手动选择屏幕补光时为 true；
     * 单级闪光灯未手动选择时仍沿用旧降级逻辑（同时打开闪光灯与补光面）。
     */
    val usesScreenOnly: Boolean
        get() = !hasFlash || (hasFlash && settings.screenFillEnabled)

    /** 当前灯光来源；单级闪光灯自动降级仍按屏幕补光面展示。 */
    val lightSource: LightSource
        get() = if (usesScreenFill) LightSource.SCREEN else LightSource.FLASH

    /** 屏幕补光颜色预设。 */
    val screenLightPreset: ScreenLightPreset get() = settings.screenLightPreset

    /** 是否支持调光：使用屏幕补光时按 0..100 补光百分比调光，否则需硬件多级能力。 */
    val supportsBrightness: Boolean
        get() = hasFlash && !usesScreenFill && capabilities.supportsBrightness

    /** 当前来源是否可用：仅屏幕补光时始终可用，使用闪光灯时需存在且未被占用。 */
    val canUseTorch: Boolean get() = usesScreenOnly || (hasFlash && torchAvailable)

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

    /** 常亮（非闪烁）期间是否保持前台常驻通知与快捷动作。 */
    val keepsSteadyNotification: Boolean
        get() = isOn && !isBlinking && settings.steadyNotification

    /** 是否需要前台会话服务持续驱动（SOS / 爆闪闪烁、定时关闭倒计时或常亮常驻通知）。 */
    val needsSession: Boolean get() = isBlinking || hasActiveTimer || keepsSteadyNotification
}
