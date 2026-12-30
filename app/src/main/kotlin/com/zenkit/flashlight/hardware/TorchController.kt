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

/** 打开手电筒的结果：成功、降级为默认亮度或失败。 */
enum class TorchTurnOnResult {
    SUCCESS,

    /** 机型声明支持多档调光但系统接口不可用，已回退并以默认亮度点亮。 */
    FALLBACK,

    /** 被相机占用、权限受限或其他硬件错误导致未点亮。 */
    FAILURE,
    ;

    val isSuccess: Boolean get() = this != FAILURE
}

/** 手电筒硬件抽象：不申请相机权限，仅使用 CameraManager 的闪光灯控制接口。 */
interface TorchController {
    val capabilities: TorchCapabilities

    /** 注册系统手电筒状态回调；回调可能发生在主线程。 */
    fun bind(listener: (TorchEvent) -> Unit)

    fun unbind()

    /** 打开手电筒并请求亮度档位；降级成功返回 FALLBACK，失败（被占用、权限受限）返回 FAILURE。 */
    fun turnOn(level: Int): TorchTurnOnResult

    /** 关闭手电筒，成功返回 true。 */
    fun turnOff(): Boolean
}
