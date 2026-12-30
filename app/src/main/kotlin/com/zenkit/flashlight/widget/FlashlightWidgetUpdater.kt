package com.zenkit.flashlight.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.zenkit.flashlight.FlashlightApplication
import com.zenkit.flashlight.R
import com.zenkit.flashlight.domain.QuickActionParser
import com.zenkit.flashlight.domain.WidgetLayout
import com.zenkit.flashlight.domain.WidgetState
import com.zenkit.flashlight.domain.WidgetStateMapper
import com.zenkit.flashlight.quick.QuickActionReceiver

/** 桌面小组件渲染与刷新：将共享 ViewModel 的状态映射为 RemoteViews。 */
object FlashlightWidgetUpdater {
    private const val REQUEST_TOGGLE = 100
    private const val REQUEST_SOS = 101

    fun updateAll(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext) ?: return
        val component = ComponentName(appContext, FlashlightWidgetProvider::class.java)
        val ids = manager.getAppWidgetIds(component)
        if (ids.isEmpty()) return
        val state = (appContext as? FlashlightApplication)
            ?.container
            ?.flashlightViewModel
            ?.uiState
            ?.value
        val widgetState = if (state == null) {
            WidgetState.OFF
        } else {
            WidgetStateMapper.stateFor(
                hasFlash = state.hasFlash,
                torchAvailable = state.torchAvailable,
                isOn = state.isOn,
                isSos = state.isSos,
                isStrobe = state.isStrobe,
                strobeMode = state.strobeMode,
                screenOnly = state.usesScreenOnly,
            )
        }
        ids.forEach { id ->
            val minWidth = manager.getAppWidgetOptions(id)
                .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val layout = WidgetStateMapper.layoutFor(minWidth)
            manager.updateAppWidget(
                id,
                buildViews(appContext, id, layout, widgetState),
            )
        }
    }

    private fun buildViews(
        context: Context,
        widgetId: Int,
        layout: WidgetLayout,
        state: WidgetState,
    ): RemoteViews {
        val wide = layout == WidgetLayout.WIDE
        val views = RemoteViews(
            context.packageName,
            if (wide) R.layout.widget_flashlight_wide else R.layout.widget_flashlight_small,
        )
        val toggleIntent = QuickActionParser.ACTION_WIDGET_TOGGLE
        val toggleClick = actionPendingIntent(context, widgetId * 10 + REQUEST_TOGGLE, toggleIntent)
        val active = state == WidgetState.ON ||
            state == WidgetState.SOS ||
            state == WidgetState.STROBE ||
            state == WidgetState.BEACON
        views.setInt(
            R.id.widget_root,
            "setBackgroundResource",
            if (active) R.drawable.widget_bg_active else R.drawable.widget_bg,
        )
        views.setImageViewResource(R.id.widget_icon, R.drawable.ic_tile_flashlight)
        views.setTextViewText(R.id.widget_state, context.getString(state.labelRes()))
        views.setTextColor(R.id.widget_state, context.getColor(state.textColorRes()))
        if (wide) {
            views.setOnClickPendingIntent(R.id.widget_toggle, toggleClick)
            val sosClick = actionPendingIntent(
                context,
                widgetId * 10 + REQUEST_SOS,
                QuickActionParser.ACTION_WIDGET_SOS,
            )
            views.setOnClickPendingIntent(R.id.widget_sos, sosClick)
        } else {
            views.setOnClickPendingIntent(R.id.widget_root, toggleClick)
        }
        return views
    }

    private fun actionPendingIntent(context: Context, requestCode: Int, action: String): PendingIntent {
        val intent = Intent(context, QuickActionReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun WidgetState.labelRes(): Int = when (this) {
        WidgetState.OFF -> R.string.widget_state_off
        WidgetState.ON -> R.string.widget_state_on
        WidgetState.SOS -> R.string.widget_state_sos
        WidgetState.STROBE -> R.string.widget_state_strobe
        WidgetState.BEACON -> R.string.widget_state_beacon
        WidgetState.UNAVAILABLE -> R.string.widget_state_unavailable
    }

    private fun WidgetState.textColorRes(): Int = when (this) {
        WidgetState.OFF -> R.color.widget_text
        WidgetState.ON -> R.color.widget_text_active
        WidgetState.SOS -> R.color.widget_text_sos
        WidgetState.STROBE -> R.color.widget_text_strobe
        WidgetState.BEACON -> R.color.widget_text_beacon
        WidgetState.UNAVAILABLE -> R.color.widget_text_unavailable
    }
}
