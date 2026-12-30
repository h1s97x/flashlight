package com.zenkit.flashlight

import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.zenkit.flashlight.domain.BrightnessScale
import com.zenkit.flashlight.ui.FlashlightApp
import com.zenkit.flashlight.ui.FlashlightViewModel

class MainActivity : ComponentActivity() {
    private val container get() = (application as FlashlightApplication).container

    private val viewModel: FlashlightViewModel get() = container.flashlightViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            FlashlightApp(viewModel = viewModel)
        }
    }

    /**
     * 在 Activity 层拦截音量键，用作出界面的亮度微调：
     * 每次按下（含长按连发）增减 [BrightnessScale.VOLUME_STEP_PERCENT]%，并消费按下 / 抬起事件，
     * 避免同时触发系统音量调节。无闪光灯设备仍可通过屏幕补光调节亮度。
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val isVolumeKey = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        val state = viewModel.uiState.value
        if (isVolumeKey && (state.hasFlash || state.usesScreenOnly)) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                val delta = if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                    BrightnessScale.VOLUME_STEP_PERCENT
                } else {
                    -BrightnessScale.VOLUME_STEP_PERCENT
                }
                viewModel.adjustBrightnessBy(delta)
                runCatching {
                    window.decorView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            }
            if (event.action == KeyEvent.ACTION_DOWN || event.action == KeyEvent.ACTION_UP) {
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStop() {
        super.onStop()
        // 旋转 / 深色模式切换等配置变更不算离开应用，避免误关手电筒。
        if (!isChangingConfigurations) {
            viewModel.onAppBackgrounded()
        }
    }
}
