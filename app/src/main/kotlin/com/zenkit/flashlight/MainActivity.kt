package com.zenkit.flashlight

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.zenkit.flashlight.ui.FlashlightApp
import com.zenkit.flashlight.ui.FlashlightViewModel

class MainActivity : ComponentActivity() {
    private val container get() = (application as FlashlightApplication).container

    private val viewModel: FlashlightViewModel by viewModels {
        FlashlightViewModel.factory(container.torchController, container.flashlightStore)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            FlashlightApp(viewModel = viewModel)
        }
    }

    override fun onStop() {
        super.onStop()
        // 旋转 / 深色模式切换等配置变更不算离开应用，避免误关手电筒。
        if (!isChangingConfigurations) {
            viewModel.onAppBackgrounded()
        }
    }
}
