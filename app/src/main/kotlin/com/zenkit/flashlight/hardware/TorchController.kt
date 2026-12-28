package com.zenkit.flashlight.hardware

/** 设备手电筒能力；[supportsBrightness] 仅在 Android 13+ 且硬件给出多档强度时为 true。 */
data class TorchCapabilities(
    val hasFlash: Boolean,
    val supportsBrightness: Boolean,
    val maxBrightnessLevel: Int,
    val defaultBrightnessLevel: Int,
)

/** 系统回调给上层的硬件事件。 */
sealed interface TorchEvent {
    data class ModeChanged(val enabled: Boolean) : TorchEvent
    data object Unavailable : TorchEvent
}

/** 手电筒硬件抽象：不申请相机权限，仅使用 CameraManager 的闪光灯控制接口。 */
interface TorchController {
    val capabilities: TorchCapabilities

    /** 注册系统手电筒状态回调；回调可能发生在主线程。 */
    fun bind(listener: (TorchEvent) -> Unit)

    fun unbind()

    /** 打开手电筒并请求亮度档位，成功返回 true；失败（被占用、权限受限）返回 false。 */
    fun turnOn(level: Int): Boolean

    /** 关闭手电筒，成功返回 true。 */
    fun turnOff(): Boolean
}
