package com.zenkit.flashlight.domain

/**
 * 会话通知栏的快捷动作：统一由 ViewModel 分发，通知、磁贴与其他入口共用同一套状态机路径。
 * [intentAction] 同时用作 PendingIntent 的 action 字符串与服务端解析依据。
 */
enum class SessionAction(val intentAction: String) {
    BRIGHTNESS_DOWN("com.zenkit.flashlight.action.SESSION_BRIGHTNESS_DOWN"),
    BRIGHTNESS_UP("com.zenkit.flashlight.action.SESSION_BRIGHTNESS_UP"),
    CYCLE_TIMER("com.zenkit.flashlight.action.SESSION_CYCLE_TIMER"),
    STOP("com.zenkit.flashlight.action.STOP_SESSION"),
    ;

    companion object {
        fun fromIntentAction(action: String?): SessionAction? =
            entries.firstOrNull { it.intentAction == action }
    }
}

/** 通知栏快捷动作的纯逻辑规则。 */
object SessionControl {
    /**
     * 通知栏“定时”按钮的循环档位（分钟）：未定时 → 5 → 15 → 30 → 取消。
     * 遇到非预设的残留时长直接回到取消态，避免停在无法识别的中间值。
     */
    fun nextTimerMinutes(currentTotalSeconds: Int): Int = when (currentTotalSeconds) {
        0 -> 5
        5 * 60 -> 15
        15 * 60 -> 30
        else -> 0
    }
}
