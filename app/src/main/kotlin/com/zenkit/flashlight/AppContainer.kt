package com.zenkit.flashlight

import android.content.Context
import com.zenkit.flashlight.data.FlashlightStore
import com.zenkit.flashlight.data.PreferencesFlashlightStore
import com.zenkit.flashlight.hardware.AndroidTorchController
import com.zenkit.flashlight.hardware.TorchController

/** 手动依赖注入容器，沿用 ZenKit 现有应用的轻量做法。 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val flashlightStore: FlashlightStore by lazy {
        PreferencesFlashlightStore.create(appContext)
    }

    val torchController: TorchController by lazy {
        AndroidTorchController(appContext)
    }
}
