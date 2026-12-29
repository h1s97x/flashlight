package com.zenkit.flashlight.hardware

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi

/**
 * 基于 CameraManager 的手电筒控制。
 * API 33+ 且硬件支持多档强度时使用 turnOnTorchWithStrengthLevel 调光；
 * 关闭统一使用系统公开的 setTorchMode(false)，不支持多档强度时开启也退回 setTorchMode(true)。
 * 不持有 CameraDevice，也无需 CAMERA 权限；异常统一转为 false / 不回调，由上层提示。
 */
class AndroidTorchController(context: Context) : TorchController {
    private val cameraManager: CameraManager? =
        context.applicationContext.getSystemService(CameraManager::class.java)
    private val target: TorchTarget? = runCatching {
        cameraManager?.let(::resolveTarget)
    }.getOrNull()

    override val capabilities: TorchCapabilities = TorchCapabilities(
        hasFlash = target != null,
        supportsBrightness = target?.supportsBrightness == true,
        maxBrightnessLevel = target?.maxStrength ?: 1,
        defaultBrightnessLevel = target?.defaultStrength ?: 1,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private var listener: ((TorchEvent) -> Unit)? = null
    private var registered = false

    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == target?.cameraId) {
                listener?.invoke(TorchEvent.ModeChanged(enabled))
            }
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId == target?.cameraId) {
                listener?.invoke(TorchEvent.Unavailable)
            }
        }
    }

    override fun bind(listener: (TorchEvent) -> Unit) {
        this.listener = listener
        val manager = cameraManager ?: return
        if (registered || target == null) return
        registered = runCatching {
            manager.registerTorchCallback(callback, mainHandler)
        }.isSuccess
    }

    override fun unbind() {
        listener = null
        val manager = cameraManager ?: return
        if (!registered) return
        registered = false
        runCatching { manager.unregisterTorchCallback(callback) }
    }

    override fun turnOn(level: Int): Boolean {
        val manager = cameraManager ?: return false
        val activeTarget = target ?: return false
        val clamped = if (activeTarget.supportsBrightness) {
            level.coerceIn(1, activeTarget.maxStrength)
        } else {
            1
        }
        return runCatching {
            if (activeTarget.supportsBrightness) {
                turnOnWithStrength(manager, activeTarget.cameraId, clamped)
            } else {
                manager.setTorchMode(activeTarget.cameraId, true)
            }
        }.isSuccess
    }

    override fun turnOff(): Boolean {
        val manager = cameraManager ?: return false
        val activeTarget = target ?: return false
        // Android 官方 CameraManager 只提供 turnOnTorchWithStrengthLevel 调强度，
        // 没有公开的 turnOffTorch；关闭统一走 setTorchMode(id, false)。
        return runCatching {
            manager.setTorchMode(activeTarget.cameraId, false)
        }.isSuccess
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun turnOnWithStrength(manager: CameraManager, cameraId: String, level: Int) {
        try {
            manager.turnOnTorchWithStrengthLevel(cameraId, level)
        } catch (_: UnsupportedOperationException) {
            // 个别机型声明了强度档位却未实现新接口，退回默认亮度。
            manager.setTorchMode(cameraId, true)
        } catch (_: IllegalArgumentException) {
            manager.setTorchMode(cameraId, true)
        }
    }

    private data class TorchTarget(
        val cameraId: String,
        val preferBack: Boolean,
        val maxStrength: Int,
        val defaultStrength: Int,
    ) {
        val supportsBrightness: Boolean
            get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && maxStrength > 1
    }

    private fun resolveTarget(manager: CameraManager): TorchTarget? {
        val cameraIds = runCatching { manager.cameraIdList }.getOrNull() ?: return null
        val candidates = cameraIds.mapNotNull { id ->
            runCatching {
                val characteristics = manager.getCameraCharacteristics(id)
                if (characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) != true) {
                    return@runCatching null
                }
                val (maxStrength, defaultStrength) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    readStrength(characteristics)
                } else {
                    1 to 1
                }
                TorchTarget(
                    cameraId = id,
                    preferBack = characteristics.get(CameraCharacteristics.LENS_FACING) ==
                        CameraCharacteristics.LENS_FACING_BACK,
                    maxStrength = maxStrength.coerceAtLeast(1),
                    defaultStrength = defaultStrength.coerceIn(1, maxStrength.coerceAtLeast(1)),
                )
            }.getOrNull()
        }
        return candidates.firstOrNull { it.preferBack } ?: candidates.firstOrNull()
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun readStrength(characteristics: CameraCharacteristics): Pair<Int, Int> {
        val max = characteristics.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
        val default = characteristics.get(CameraCharacteristics.FLASH_INFO_STRENGTH_DEFAULT_LEVEL) ?: 1
        return max.coerceAtLeast(1) to default
    }
}
