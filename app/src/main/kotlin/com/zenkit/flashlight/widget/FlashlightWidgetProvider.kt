package com.zenkit.flashlight.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

/** 桌面小组件入口：系统刷新时按共享 ViewModel 状态重绘所有实例。 */
class FlashlightWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        FlashlightWidgetUpdater.updateAll(context)
    }
}
