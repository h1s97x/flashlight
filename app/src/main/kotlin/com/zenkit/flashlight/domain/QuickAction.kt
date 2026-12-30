package com.zenkit.flashlight.domain

/** 外部快捷入口（桌面快捷方式、小组件、Intent）可执行的手电筒动作。 */
sealed interface QuickAction {
    /** 切换常亮 / 关闭；SOS 或爆闪运行中会整体关闭。 */
    data object Toggle : QuickAction

    /** 立即开启常亮照明（从 SOS / 爆闪切换为常亮）。 */
    data object TurnOn : QuickAction

    /** 关闭当前照明并清理定时。 */
    data object TurnOff : QuickAction

    /** 切换 SOS 求救闪烁。 */
    data object ToggleSos : QuickAction

    /** 切换爆闪 / 信标闪烁（沿用当前模式与频率）。 */
    data object ToggleStrobe : QuickAction

    /** 设置自动关闭定时（分钟），0 表示取消定时。 */
    data class SetTimer(val minutes: Int) : QuickAction

    /** 按百分比设置亮度（多级调光映射到硬件档位，不支持时切换为屏幕补光）。 */
    data class SetBrightnessPercent(val percent: Int) : QuickAction
}
