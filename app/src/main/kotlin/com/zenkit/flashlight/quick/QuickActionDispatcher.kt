package com.zenkit.flashlight.quick

import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.zenkit.flashlight.FlashlightApplication
import com.zenkit.flashlight.domain.QuickAction
import com.zenkit.flashlight.domain.QuickActionParser
import com.zenkit.flashlight.service.FlashlightSessionService
import com.zenkit.flashlight.ui.FlashlightUiState
import com.zenkit.flashlight.widget.FlashlightWidgetUpdater

/**
 * 外部快捷入口的统一分发：解析 Intent、驱动共享 ViewModel、同步前台会话并刷新小组件。
 * 透明快捷 Activity 与桌面组件广播接收器都走这里，保证行为一致。
 */
object QuickActionDispatcher {
    fun dispatch(context: Context, intent: Intent?): FlashlightUiState? {
        val action = parseIntent(intent) ?: return null
        return dispatch(context, action)
    }

    fun dispatch(context: Context, action: QuickAction): FlashlightUiState {
        val appContext = context.applicationContext
        val viewModel = (appContext as FlashlightApplication).container.flashlightViewModel
        viewModel.executeQuickAction(action)
        val state = viewModel.uiState.value
        FlashlightSessionService.sync(appContext, state)
        FlashlightWidgetUpdater.updateAll(appContext)
        return state
    }

    fun parseIntent(intent: Intent?): QuickAction? {
        intent ?: return null
        val extras = intent.extras
        return QuickActionParser.parse(
            action = intent.action,
            command = extras.stringOrNull(QuickActionParser.EXTRA_COMMAND),
            timerMinutes = extras.intOrNull(QuickActionParser.EXTRA_TIMER_MINUTES),
            brightnessPercent = extras.intOrNull(QuickActionParser.EXTRA_BRIGHTNESS_PERCENT),
        )
    }

    private fun Bundle?.stringOrNull(key: String): String? = this?.get(key) as? String

    private fun Bundle?.intOrNull(key: String): Int? {
        val value = this?.get(key) ?: return null
        return when (value) {
            is Int -> value
            is Long -> if (value in Int.MIN_VALUE..Int.MAX_VALUE) value.toInt() else null
            is String -> value.trim().toIntOrNull()
            else -> null
        }
    }
}
