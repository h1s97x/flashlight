package com.zenkit.flashlight.domain

/** 桌面小组件展示的照明状态。 */
enum class WidgetState {
    OFF,
    ON,
    SOS,
    STROBE,
    BEACON,
    UNAVAILABLE,
}

/** 桌面小组件布局形态：窄版仅切换，宽版额外提供 SOS 快捷按钮。 */
enum class WidgetLayout {
    SMALL,
    WIDE,
}

/** 小组件状态与布局选择的纯逻辑映射，便于 JVM 单测覆盖。 */
object WidgetStateMapper {
    /** 宽度达到约两格时使用宽版布局。 */
    const val WIDE_MIN_WIDTH_DP = 180

    /** [screenOnly] 为 true 表示仅由屏幕补光照明，不依赖硬件闪光灯可用性。 */
    fun stateFor(
        hasFlash: Boolean,
        torchAvailable: Boolean,
        isOn: Boolean,
        isSos: Boolean,
        isStrobe: Boolean = false,
        strobeMode: StrobeMode = StrobeMode.STROBE,
        screenOnly: Boolean = false,
    ): WidgetState = when {
        !screenOnly && (!hasFlash || !torchAvailable) -> WidgetState.UNAVAILABLE
        isSos && isOn -> WidgetState.SOS
        isStrobe && isOn -> if (strobeMode == StrobeMode.BEACON) WidgetState.BEACON else WidgetState.STROBE
        isOn -> WidgetState.ON
        else -> WidgetState.OFF
    }

    fun layoutFor(minWidthDp: Int): WidgetLayout =
        if (minWidthDp >= WIDE_MIN_WIDTH_DP) WidgetLayout.WIDE else WidgetLayout.SMALL
}
