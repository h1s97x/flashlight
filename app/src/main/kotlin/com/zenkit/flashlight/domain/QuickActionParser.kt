package com.zenkit.flashlight.domain

import java.util.Locale

/**
 * 外部快捷入口的纯解析逻辑：把 Intent action、通用 QUICK 指令或附加参数
 * 统一转换为 [QuickAction]。未知动作、越界参数一律返回 null，由调用方忽略。
 */
object QuickActionParser {
    const val ACTION_TOGGLE = "com.zenkit.flashlight.action.TOGGLE"
    const val ACTION_ON = "com.zenkit.flashlight.action.ON"
    const val ACTION_OFF = "com.zenkit.flashlight.action.OFF"
    const val ACTION_SOS = "com.zenkit.flashlight.action.SOS"
    const val ACTION_STROBE = "com.zenkit.flashlight.action.STROBE"
    const val ACTION_TIMER = "com.zenkit.flashlight.action.TIMER"
    const val ACTION_BRIGHTNESS = "com.zenkit.flashlight.action.BRIGHTNESS"
    const val ACTION_QUICK = "com.zenkit.flashlight.action.QUICK"
    const val ACTION_WIDGET_TOGGLE = "com.zenkit.flashlight.action.WIDGET_TOGGLE"
    const val ACTION_WIDGET_SOS = "com.zenkit.flashlight.action.WIDGET_SOS"

    const val EXTRA_COMMAND = "com.zenkit.flashlight.extra.COMMAND"
    const val EXTRA_TIMER_MINUTES = "com.zenkit.flashlight.extra.TIMER_MINUTES"
    const val EXTRA_BRIGHTNESS_PERCENT = "com.zenkit.flashlight.extra.BRIGHTNESS_PERCENT"

    const val MAX_TIMER_MINUTES = 30

    fun parse(
        action: String?,
        command: String? = null,
        timerMinutes: Int? = null,
        brightnessPercent: Int? = null,
    ): QuickAction? = when (action) {
        ACTION_TOGGLE, ACTION_WIDGET_TOGGLE -> QuickAction.Toggle
        ACTION_ON -> QuickAction.TurnOn
        ACTION_OFF -> QuickAction.TurnOff
        ACTION_SOS, ACTION_WIDGET_SOS -> QuickAction.ToggleSos
        ACTION_STROBE -> QuickAction.ToggleStrobe
        ACTION_TIMER -> timerAction(timerMinutes)
        ACTION_BRIGHTNESS -> brightnessAction(brightnessPercent)
        ACTION_QUICK -> when (command?.trim()?.lowercase(Locale.ROOT)) {
            "toggle" -> QuickAction.Toggle
            "on" -> QuickAction.TurnOn
            "off" -> QuickAction.TurnOff
            "sos" -> QuickAction.ToggleSos
            "strobe" -> QuickAction.ToggleStrobe
            "timer" -> timerAction(timerMinutes)
            "brightness" -> brightnessAction(brightnessPercent)
            else -> null
        }

        else -> null
    }

    private fun timerAction(minutes: Int?): QuickAction? =
        if (minutes != null && minutes in 0..MAX_TIMER_MINUTES) {
            QuickAction.SetTimer(minutes)
        } else {
            null
        }

    private fun brightnessAction(percent: Int?): QuickAction? =
        if (percent != null && percent in BrightnessScale.MIN_PERCENT..BrightnessScale.MAX_PERCENT) {
            QuickAction.SetBrightnessPercent(percent)
        } else {
            null
        }
}
