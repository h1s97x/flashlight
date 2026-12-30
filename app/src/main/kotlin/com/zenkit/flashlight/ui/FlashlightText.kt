package com.zenkit.flashlight.ui

import com.zenkit.flashlight.R
import com.zenkit.flashlight.domain.AutoOffTimer
import com.zenkit.flashlight.domain.BrightnessPresetKind
import com.zenkit.flashlight.domain.ScreenLightPreset
import com.zenkit.flashlight.domain.SosSpeed
import com.zenkit.flashlight.domain.ThemeMode

/** 领域枚举 / 提示事件到中文文案资源的映射，UI 与提示条共用。 */
fun BrightnessPresetKind.labelRes(): Int = when (this) {
    BrightnessPresetKind.LOW -> R.string.brightness_low
    BrightnessPresetKind.MEDIUM -> R.string.brightness_medium
    BrightnessPresetKind.HIGH -> R.string.brightness_high
}
fun ScreenLightPreset.labelRes(): Int = when (this) {
    ScreenLightPreset.WHITE -> R.string.screen_color_white
    ScreenLightPreset.WARM -> R.string.screen_color_warm
    ScreenLightPreset.COOL -> R.string.screen_color_cool
    ScreenLightPreset.RED -> R.string.screen_color_red
    ScreenLightPreset.GREEN -> R.string.screen_color_green
    ScreenLightPreset.BLUE -> R.string.screen_color_blue
    ScreenLightPreset.AMBER -> R.string.screen_color_amber
}

fun SosSpeed.labelRes(): Int = when (this) {
    SosSpeed.SLOW -> R.string.sos_speed_slow
    SosSpeed.STANDARD -> R.string.sos_speed_standard
    SosSpeed.FAST -> R.string.sos_speed_fast
}

fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

fun AutoOffTimer.labelRes(): Int = when (this) {
    AutoOffTimer.OFF -> R.string.timer_off
    AutoOffTimer.FIVE -> R.string.timer_5_min
    AutoOffTimer.FIFTEEN -> R.string.timer_15_min
    AutoOffTimer.THIRTY -> R.string.timer_30_min
}

fun FlashlightMessage.textRes(): Int = when (this) {
    FlashlightMessage.NO_FLASH -> R.string.msg_no_flash
    FlashlightMessage.TURN_ON_FAILED -> R.string.msg_turn_on_failed
    FlashlightMessage.TURN_OFF_FAILED -> R.string.msg_turn_off_failed
    FlashlightMessage.TORCH_UNAVAILABLE -> R.string.msg_torch_unavailable
    FlashlightMessage.BRIGHTNESS_UNSUPPORTED -> R.string.msg_brightness_unsupported
    FlashlightMessage.BRIGHTNESS_FAILED -> R.string.msg_brightness_failed
    FlashlightMessage.BRIGHTNESS_FALLBACK -> R.string.msg_brightness_fallback
}
