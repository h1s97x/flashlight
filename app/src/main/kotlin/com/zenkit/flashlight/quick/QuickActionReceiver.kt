package com.zenkit.flashlight.quick

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.zenkit.flashlight.FlashlightApplication
import com.zenkit.flashlight.ui.textRes

/** 桌面小组件点击的显式广播接收器（未导出）：执行切换 / SOS 并反馈失败提示。 */
class QuickActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val state = QuickActionDispatcher.dispatch(context, intent) ?: return
        val message = state.message ?: return
        Toast.makeText(context, message.textRes(), Toast.LENGTH_SHORT).show()
        val viewModel = (context.applicationContext as FlashlightApplication).container.flashlightViewModel
        viewModel.dismissMessage(state.messageId)
    }
}
