package com.zenkit.flashlight.quick

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import com.zenkit.flashlight.FlashlightApplication
import com.zenkit.flashlight.ui.FlashlightUiState
import com.zenkit.flashlight.ui.textRes

/**
 * 透明快捷入口 Activity：不显示界面，接收桌面快捷方式与外部 Intent 的快捷动作，
 * 执行后立即结束并回收一次性的失败提示（Toast）。
 */
class QuickActionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val state = QuickActionDispatcher.dispatch(this, intent)
        state?.let(::showMessage)
        finish()
    }

    private fun showMessage(state: FlashlightUiState) {
        val message = state.message ?: return
        Toast.makeText(this, message.textRes(), Toast.LENGTH_SHORT).show()
        val viewModel = (application as FlashlightApplication).container.flashlightViewModel
        viewModel.dismissMessage(state.messageId)
    }
}
