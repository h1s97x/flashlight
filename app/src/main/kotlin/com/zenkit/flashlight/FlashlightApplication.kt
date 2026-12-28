package com.zenkit.flashlight

import android.app.Application

class FlashlightApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
