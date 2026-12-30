package com.zenkit.flashlight.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.zenkit.flashlight.data.FlashlightStore
import com.zenkit.flashlight.domain.BrightnessPresetKind
import com.zenkit.flashlight.domain.BrightnessScale
import com.zenkit.flashlight.domain.FlashlightSettings
import com.zenkit.flashlight.domain.QuickAction
import com.zenkit.flashlight.domain.SavedTorchState
import com.zenkit.flashlight.domain.ScreenLightPreset
import com.zenkit.flashlight.domain.SessionAction
import com.zenkit.flashlight.domain.SessionControl
import com.zenkit.flashlight.domain.SosPattern
import com.zenkit.flashlight.domain.SosSpeed
import com.zenkit.flashlight.domain.StrobeMode
import com.zenkit.flashlight.domain.StrobePattern
import com.zenkit.flashlight.domain.ThemeMode
import com.zenkit.flashlight.hardware.TorchController
import com.zenkit.flashlight.hardware.TorchEvent
import com.zenkit.flashlight.hardware.TorchTurnOnResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 手电筒状态机：纯同步逻辑，不依赖协程与 Android 框架，可在 JVM 单测里逐步驱动。
 * SOS / 爆闪与信标的延时由服务侧按 [performNextSosStep] / [performNextStrobeStep] 返回的时长调度。
 */
class FlashlightViewModel(
    private val controller: TorchController,
    private val store: FlashlightStore,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {
    private val capabilities = controller.capabilities
    private var sosStepIndex = 0
    private var strobeStepIndex = 0
    private var brightnessPreviewPending = false
    private val initialSavedState = store.loadTorchState()
    private val initialClockMillis = clock()

    private val _uiState = MutableStateFlow(buildInitialState(initialSavedState, initialClockMillis))
    val uiState: StateFlow<FlashlightUiState> = _uiState.asStateFlow()

    init {
        val saved = initialSavedState
        if (saved.hasExpiredTimer(initialClockMillis)) {
            // 进程不在期间定时已经到点：尊重自动关闭，不再把照明重新点亮，并清掉过期快照。
            store.saveTorchState(
                SavedTorchState(
                    active = false,
                    sos = false,
                    brightnessLevel = _uiState.value.brightnessLevel,
                    screenFillPercent = _uiState.value.screenFillPercent,
                ),
            )
        } else {
            restore(saved)
        }
        controller.bind(::onTorchEvent)
    }

    private fun buildInitialState(saved: SavedTorchState, now: Long): FlashlightUiState {
        val supports = capabilities.hasFlash && capabilities.supportsBrightness
        val maxLevel = if (supports) capabilities.maxBrightnessLevel.coerceAtLeast(1) else 1
        val initialLevel = if (supports) saved.brightnessLevel.coerceIn(1, maxLevel) else 1
        val initialFillPercent = saved.screenFillPercent.coerceIn(
            BrightnessScale.MIN_PERCENT,
            BrightnessScale.MAX_PERCENT,
        )
        val savedTotal = saved.timerTotalSeconds.coerceIn(1, MAX_TIMER_MINUTES * 60)
        val timerExpired = saved.hasExpiredTimer(now)
        val restoredTimer = saved.active && !timerExpired && saved.timerEndsAtMillis > now
        val remaining = if (restoredTimer) {
            ((saved.timerEndsAtMillis - now + 999L) / 1000L).toInt().coerceIn(1, savedTotal)
        } else {
            0
        }
        val settings = store.loadSettings()
        val restoredStrobe = saved.active && !timerExpired && saved.strobe && !saved.sos
        val strobeMode = if (restoredStrobe) saved.strobeMode else settings.strobeMode
        val strobeFrequency = StrobePattern.snap(
            if (restoredStrobe) saved.strobeFrequencyTenths else settings.strobeFrequencyTenths,
            strobeMode,
        )
        return FlashlightUiState(
            capabilities = capabilities,
            settings = settings,
            strobeMode = strobeMode,
            strobeFrequencyTenths = strobeFrequency,
            torchAvailable = capabilities.hasFlash,
            brightnessLevel = initialLevel,
            screenFillPercent = initialFillPercent,
            timerTotalSeconds = if (remaining > 0) savedTotal else 0,
            timerRemainingSeconds = remaining,
            timerEndsAtMillis = if (remaining > 0) saved.timerEndsAtMillis else 0L,
        )
    }

    private fun SavedTorchState.hasExpiredTimer(now: Long): Boolean =
        active &&
            timerTotalSeconds in 1..MAX_TIMER_MINUTES * 60 &&
            timerEndsAtMillis > 0L &&
            timerEndsAtMillis <= now

    private fun restore(saved: SavedTorchState) {
        if (!saved.active) return
        val level = _uiState.value.brightnessLevel
        if (saved.sos) {
            sosStepIndex = 0
            strobeStepIndex = 0
            _uiState.update {
                it.copy(isOn = true, isSos = true, isStrobe = false, isLit = false, sosStep = -1, brightnessLevel = level)
            }
            persistTorchState()
            return
        }
        if (saved.strobe) {
            val mode = saved.strobeMode
            val frequency = StrobePattern.snap(saved.strobeFrequencyTenths, mode)
            sosStepIndex = 0
            strobeStepIndex = 0
            _uiState.update {
                it.copy(
                    isOn = true,
                    isSos = false,
                    isStrobe = true,
                    isLit = false,
                    sosStep = -1,
                    strobeMode = mode,
                    strobeFrequencyTenths = frequency,
                    brightnessLevel = level,
                )
            }
            persistTorchState()
            return
        }
        if (_uiState.value.usesScreenOnly) {
            sosStepIndex = 0
            strobeStepIndex = 0
            _uiState.update {
                it.copy(
                    isOn = true,
                    isSos = false,
                    isStrobe = false,
                    isLit = true,
                    sosStep = -1,
                    brightnessLevel = level,
                )
            }
            persistTorchState()
            return
        }
        if (turnOnHardware(level, reportFallback = false).isSuccess) {
            sosStepIndex = 0
            strobeStepIndex = 0
            _uiState.update {
                it.copy(
                    isOn = true,
                    isSos = false,
                    isStrobe = false,
                    isLit = true,
                    sosStep = -1,
                    torchAvailable = true,
                )
            }
        } else {
            sosStepIndex = 0
            strobeStepIndex = 0
            _uiState.update {
                it.copy(isOn = false, isSos = false, isStrobe = false, isLit = false, sosStep = -1, brightnessFallback = false)
                    .withTimerCleared()
            }
            showMessage(FlashlightMessage.TURN_ON_FAILED)
        }
        persistTorchState()
    }

    /** 主按钮：在关闭 / 常亮之间切换；SOS 或爆闪运行中点击会整体关闭。 */
    fun onPowerClick() {
        val state = _uiState.value
        if (!state.canUseTorch) {
            showMessage(if (state.hasFlash) FlashlightMessage.TORCH_UNAVAILABLE else FlashlightMessage.NO_FLASH)
            return
        }
        if (state.isBlinking) {
            stopBlinking()
            return
        }
        if (state.isOn) {
            turnOffSteady()
            return
        }
        turnOnSteady()
    }

    private fun turnOnSteady() {
        val state = _uiState.value
        val level = state.brightnessLevel
        if (state.usesScreenOnly) {
            sosStepIndex = 0
            strobeStepIndex = 0
            _uiState.update {
                it.copy(
                    isOn = true,
                    isSos = false,
                    isStrobe = false,
                    isLit = true,
                    sosStep = -1,
                )
            }
            persistTorchState()
            return
        }
        if (turnOnHardware(level).isSuccess) {
            sosStepIndex = 0
            strobeStepIndex = 0
            _uiState.update {
                it.copy(
                    isOn = true,
                    isSos = false,
                    isStrobe = false,
                    isLit = true,
                    sosStep = -1,
                    torchAvailable = true,
                )
            }
            persistTorchState()
        } else {
            sosStepIndex = 0
            strobeStepIndex = 0
            _uiState.update {
                it.copy(isOn = false, isSos = false, isStrobe = false, isLit = false, sosStep = -1, brightnessFallback = false)
            }
            persistTorchState()
            showMessage(FlashlightMessage.TURN_ON_FAILED)
        }
    }

    private fun turnOffSteady() {
        if (_uiState.value.usesScreenOnly || controller.turnOff()) {
            sosStepIndex = 0
            strobeStepIndex = 0
            _uiState.update {
                it.copy(isOn = false, isSos = false, isStrobe = false, isLit = false, sosStep = -1, brightnessFallback = false)
                    .withTimerCleared()
            }
            persistTorchState()
        } else {
            // 无法确认熄灭时保持开启态，让界面与硬件一致。
            showMessage(FlashlightMessage.TURN_OFF_FAILED)
        }
    }

    /** 停止 SOS / 爆闪闪烁并关闭照明；无法确认熄灭时保留原状态并提示。 */
    private fun stopBlinking() {
        if (!_uiState.value.usesScreenOnly && !controller.turnOff()) {
            // 与常亮关闭失败保持一致：不谎报已关闭，保留闪烁状态让下一步继续尝试熄灭并提示。
            showMessage(FlashlightMessage.TURN_OFF_FAILED)
            return
        }
        sosStepIndex = 0
        strobeStepIndex = 0
        _uiState.update {
            it.copy(isOn = false, isSos = false, isStrobe = false, isLit = false, sosStep = -1, brightnessFallback = false)
                .withTimerCleared()
        }
        persistTorchState()
    }

    /** 开关 SOS 模式；开启时立即进入运行态，由 [performNextSosStep] 驱动第一步点亮。 */
    fun setSosEnabled(enabled: Boolean) {
        val state = _uiState.value
        if (!state.canUseTorch) {
            if (enabled) {
                showMessage(if (state.hasFlash) FlashlightMessage.TORCH_UNAVAILABLE else FlashlightMessage.NO_FLASH)
            }
            return
        }
        if (enabled) {
            if (state.isSos) return
            sosStepIndex = 0
            strobeStepIndex = 0
            _uiState.update {
                it.copy(isOn = true, isSos = true, isStrobe = false, isLit = false, sosStep = -1)
            }
            persistTorchState()
        } else {
            if (!state.isSos) return
            stopBlinking()
        }
    }

    /** 开关爆闪 / 信标模式；开启时沿用当前模式与频率，由 [performNextStrobeStep] 驱动节奏。 */
    fun setStrobeEnabled(enabled: Boolean) {
        val state = _uiState.value
        if (!state.canUseTorch) {
            if (enabled) {
                showMessage(if (state.hasFlash) FlashlightMessage.TORCH_UNAVAILABLE else FlashlightMessage.NO_FLASH)
            }
            return
        }
        if (enabled) {
            if (state.isStrobe) return
            sosStepIndex = 0
            strobeStepIndex = 0
            _uiState.update {
                it.copy(isOn = true, isSos = false, isStrobe = true, isLit = false, sosStep = -1)
            }
            persistTorchState()
        } else {
            if (!state.isStrobe) return
            stopBlinking()
        }
    }

    /** 切换爆闪 / 信标模式；频率按新模式范围吸附，运行中立即按新模式重启节奏。 */
    fun setStrobeMode(mode: StrobeMode) {
        val state = _uiState.value
        if (state.strobeMode == mode && state.settings.strobeMode == mode) return
        val frequency = StrobePattern.snap(state.strobeFrequencyTenths, mode)
        strobeStepIndex = 0
        _uiState.update {
            it.copy(
                strobeMode = mode,
                strobeFrequencyTenths = frequency,
                settings = it.settings.copy(strobeMode = mode, strobeFrequencyTenths = frequency),
            )
        }
        store.saveSettings(_uiState.value.settings)
        if (_uiState.value.isStrobe) persistTorchState()
    }

    /** 按当前模式的步进档位调整爆闪 / 信标频率；运行中立即生效并写入快照。 */
    fun adjustStrobeFrequency(deltaSteps: Int) {
        if (deltaSteps == 0) return
        val state = _uiState.value
        val target = StrobePattern.adjust(state.strobeFrequencyTenths, state.strobeMode, deltaSteps)
        val frequencyChanged = target != state.strobeFrequencyTenths
        val settingsChanged = state.settings.strobeMode != state.strobeMode ||
            state.settings.strobeFrequencyTenths != target
        if (!frequencyChanged && !settingsChanged) return
        if (frequencyChanged) strobeStepIndex = 0
        _uiState.update {
            it.copy(
                strobeFrequencyTenths = target,
                settings = it.settings.copy(
                    strobeMode = it.strobeMode,
                    strobeFrequencyTenths = target,
                ),
            )
        }
        store.saveSettings(_uiState.value.settings)
        if (_uiState.value.isStrobe) persistTorchState()
    }

    /**
     * 执行 SOS 节奏的下一步并返回该步应保持的毫秒数；未处于 SOS 或执行失败时返回 0 并终止 SOS。
     */
    fun performNextSosStep(): Long {
        val state = _uiState.value
        if (!state.isSos) return 0L
        val steps = SosPattern.steps(state.settings.sosSpeed)
        val stepIndex = sosStepIndex % steps.size
        val step = steps[stepIndex]
        sosStepIndex = (sosStepIndex + 1) % steps.size

        val success = if (state.usesScreenOnly) {
            true
        } else if (step.lit) {
            turnOnHardware(state.brightnessLevel).isSuccess
        } else {
            controller.turnOff()
        }
        if (!success) {
            sosStepIndex = 0
            strobeStepIndex = 0
            _uiState.update {
                it.copy(isOn = false, isSos = false, isStrobe = false, isLit = false, sosStep = -1, brightnessFallback = false)
                    .withTimerCleared()
            }
            persistTorchState()
            showMessage(
                if (step.lit) FlashlightMessage.TURN_ON_FAILED else FlashlightMessage.TURN_OFF_FAILED,
            )
            return 0L
        }
        _uiState.update {
            it.copy(
                isLit = step.lit,
                sosStep = stepIndex,
                torchAvailable = if (state.usesScreenOnly) it.torchAvailable else true,
            )
        }
        return step.durationMs
    }

    /**
     * 执行爆闪 / 信标节奏的下一步并返回该步应保持的毫秒数；
     * 未处于爆闪 / 信标或执行失败时返回 0 并终止闪烁。
     */
    fun performNextStrobeStep(): Long {
        val state = _uiState.value
        if (!state.isStrobe) return 0L
        val steps = StrobePattern.steps(state.strobeMode, state.strobeFrequencyTenths)
        val stepIndex = strobeStepIndex % steps.size
        val step = steps[stepIndex]
        strobeStepIndex = (strobeStepIndex + 1) % steps.size

        val success = if (state.usesScreenOnly) {
            true
        } else if (step.lit) {
            turnOnHardware(state.brightnessLevel).isSuccess
        } else {
            controller.turnOff()
        }
        if (!success) {
            sosStepIndex = 0
            strobeStepIndex = 0
            _uiState.update {
                it.copy(isOn = false, isSos = false, isStrobe = false, isLit = false, sosStep = -1, brightnessFallback = false)
                    .withTimerCleared()
            }
            persistTorchState()
            showMessage(
                if (step.lit) FlashlightMessage.TURN_ON_FAILED else FlashlightMessage.TURN_OFF_FAILED,
            )
            return 0L
        }
        _uiState.update {
            it.copy(
                isLit = step.lit,
                torchAvailable = if (state.usesScreenOnly) it.torchAvailable else true,
            )
        }
        return step.durationMs
    }

    /** 调节亮度档位；SOS 处于熄灭间隔时仅记录档位，下一次点亮生效。 */
    fun setBrightness(level: Int) {
        val state = _uiState.value
        if (!state.hasFlash) return
        if (!state.supportsBrightness) {
            showMessage(FlashlightMessage.BRIGHTNESS_UNSUPPORTED)
            return
        }
        val maxLevel = capabilities.maxBrightnessLevel.coerceAtLeast(1)
        val clamped = level.coerceIn(1, maxLevel)
        if (clamped == state.brightnessLevel) {
            if (brightnessPreviewPending) persistTorchState()
            return
        }
        if (state.isLit && !turnOnHardware(clamped).isSuccess) {
            // 切换失败时保留旧档位，避免界面与硬件不一致；若此前拖动已实时改档，则持久化实际档位。
            showMessage(FlashlightMessage.BRIGHTNESS_FAILED)
            if (brightnessPreviewPending) persistTorchState()
            return
        }
        _uiState.update { it.copy(brightnessLevel = clamped) }
        persistTorchState()
    }

    /**
     * 拖动滑杆过程中的实时预览：硬件跟随手指实时调光，但不写持久化存储；
     * 松手后由 [commitBrightnessPercent] 一次性提交。
     */
    fun previewBrightnessPercent(percent: Int) {
        applyBrightnessPercent(percent, persist = false, reportFailure = false)
    }

    /** 松手提交当前亮度百分比并持久化；失败时保留实际档位并提示。 */
    fun commitBrightnessPercent(percent: Int) {
        applyBrightnessPercent(percent, persist = true, reportFailure = true)
    }

    /**
     * 按 0..100 百分比设置亮度：多级调光映射到硬件档位并实时生效；
     * 硬件只支持开关或系统低于 Android 13 时切换到屏幕补光降级模式，只记录补光百分比。
     */
    fun setBrightnessPercent(percent: Int) {
        applyBrightnessPercent(percent, persist = true, reportFailure = true)
    }

    private fun applyBrightnessPercent(percent: Int, persist: Boolean, reportFailure: Boolean) {
        val state = _uiState.value
        val clamped = BrightnessScale.clampPercent(percent)
        if (state.supportsBrightness) {
            val maxLevel = capabilities.maxBrightnessLevel.coerceAtLeast(1)
            val targetLevel = BrightnessScale.hardwareLevelForPercent(clamped, maxLevel)
            if (targetLevel == state.brightnessLevel) {
                if (persist && brightnessPreviewPending) persistTorchState()
                return
            }
            if (state.isLit && !turnOnHardware(targetLevel).isSuccess) {
                if (reportFailure) {
                    showMessage(FlashlightMessage.BRIGHTNESS_FAILED)
                    if (brightnessPreviewPending) persistTorchState()
                }
                return
            }
            _uiState.update { it.copy(brightnessLevel = targetLevel) }
            if (persist) {
                persistTorchState()
            } else {
                brightnessPreviewPending = true
            }
            return
        }
        if (clamped == state.screenFillPercent) {
            if (persist && brightnessPreviewPending) persistTorchState()
            return
        }
        _uiState.update { it.copy(screenFillPercent = clamped) }
        if (persist) {
            persistTorchState()
        } else {
            brightnessPreviewPending = true
        }
    }

    /** 快捷亮度档位：按当前设备能力换算百分比后直接提交并持久化。 */
    fun selectBrightnessPreset(kind: BrightnessPresetKind) {
        val target = _uiState.value.brightnessPresets.firstOrNull { it.kind == kind } ?: return
        commitBrightnessPercent(target.percent)
    }

    /**
     * 音量键微调亮度：多级调光下按当前百分比增减后至少前进一个硬件档位，
     * 避免 5% 步进落在同一档位（例如 5 档硬件的 25% + 5% 仍映射到 2 档）导致按键“卡住”；
     * 屏幕补光模式按百分比直接增减并钳制在 0..100。
     */
    fun adjustBrightnessBy(deltaPercent: Int) {
        val state = _uiState.value
        if (deltaPercent == 0) return
        if (!state.supportsBrightness) {
            setBrightnessPercent(state.brightnessPercent + deltaPercent)
            return
        }
        val maxLevel = capabilities.maxBrightnessLevel.coerceAtLeast(1)
        val targetLevel = BrightnessScale.hardwareLevelForPercent(
            state.brightnessPercent + deltaPercent,
            maxLevel,
        )
        val steppedLevel = if (targetLevel == state.brightnessLevel) {
            if (deltaPercent > 0) {
                (state.brightnessLevel + 1).coerceAtMost(maxLevel)
            } else {
                (state.brightnessLevel - 1).coerceAtLeast(1)
            }
        } else {
            targetLevel
        }
        setBrightness(steppedLevel)
    }

    /** 长按滑杆：直接调到最亮。 */
    fun setBrightnessMax() {
        setBrightnessPercent(BrightnessScale.MAX_PERCENT)
    }

    /** 双击滑杆：回到默认亮度档位（硬件默认档位或屏幕补光 100%）。 */
    fun resetBrightnessToDefault() {
        setBrightnessPercent(_uiState.value.defaultBrightnessPercent)
    }

    /**
     * 设置定时关闭时长（分钟）；传 0 取消定时。关闭状态或不可用时忽略开启请求。
     * 重复选择同一档位不会重置正在进行的倒计时。
     */
    fun setAutoOffTimer(minutes: Int) {
        val state = _uiState.value
        if (minutes <= 0) {
            if (state.timerTotalSeconds != 0 || state.timerRemainingSeconds != 0) {
                _uiState.update { it.withTimerCleared() }
                persistTorchState()
            }
            return
        }
        if (!state.canUseTorch || !state.isOn) return
        val totalSeconds = minutes.coerceAtMost(MAX_TIMER_MINUTES) * 60
        if (state.timerTotalSeconds == totalSeconds) return
        val endsAt = clock() + totalSeconds * 1000L
        _uiState.update {
            it.copy(
                timerTotalSeconds = totalSeconds,
                timerRemainingSeconds = totalSeconds,
                timerEndsAtMillis = endsAt,
            )
        }
        persistTorchState()
    }

    /** 定时关闭倒计时推进 1 秒；归零时自动关闭常亮或 SOS。 */
    fun tickTimer() {
        val state = _uiState.value
        if (!state.isOn || state.timerRemainingSeconds <= 0) {
            if (state.timerTotalSeconds != 0 ||
                state.timerRemainingSeconds != 0 ||
                state.timerEndsAtMillis != 0L
            ) {
                _uiState.update { it.withTimerCleared() }
                persistTorchState()
            }
            return
        }
        val decremented = state.timerRemainingSeconds - 1
        // 主线程被挂起 / 进入休眠后一秒回调可能明显迟到：同时按截止时间换算剩余秒数并取较小值，
        // 保证倒计时不会慢于真实时间，也不会因为时钟回拨而变大。
        val byDeadline = if (state.timerEndsAtMillis > 0L) {
            val millisLeft = state.timerEndsAtMillis - clock()
            when {
                millisLeft <= 0L -> 0
                else -> ((millisLeft + 999L) / 1000L).toInt()
            }
        } else {
            decremented
        }
        val remaining = minOf(decremented, byDeadline).coerceAtLeast(0)
        if (remaining > 0) {
            _uiState.update { it.copy(timerRemainingSeconds = remaining) }
            return
        }
        // 到点自动关闭当前照明；即使关闭失败也清空定时，避免每秒重复触发。
        if (state.isBlinking) stopBlinking() else turnOffSteady()
        _uiState.update { it.withTimerCleared() }
        persistTorchState()
    }

    /** 通知栏“关闭”动作：停止 SOS / 爆闪或关闭常亮，并清理定时。 */
    fun stopActiveLight() {
        val state = _uiState.value
        when {
            state.isBlinking -> stopBlinking()
            state.isOn -> turnOffSteady()
            else -> {
                if (state.timerTotalSeconds != 0 || state.timerRemainingSeconds != 0) {
                    _uiState.update { it.withTimerCleared() }
                    persistTorchState()
                }
            }
        }
    }

    /**
     * 统一分发通知栏快捷动作：亮度 ±5%、循环定时（关 → 5 → 15 → 30 → 关）与关闭。
     * 复用界面 / 音量键 / 外部入口相同的方法，保证硬件、持久化、提示与状态一致。
     */
    fun executeSessionAction(action: SessionAction) {
        when (action) {
            SessionAction.BRIGHTNESS_DOWN -> adjustBrightnessBy(-BrightnessScale.VOLUME_STEP_PERCENT)
            SessionAction.BRIGHTNESS_UP -> adjustBrightnessBy(BrightnessScale.VOLUME_STEP_PERCENT)
            SessionAction.CYCLE_TIMER -> {
                val state = _uiState.value
                setAutoOffTimer(SessionControl.nextTimerMinutes(state.timerTotalSeconds))
            }

            SessionAction.STOP -> stopActiveLight()
        }
    }

    /**
     * 执行外部快捷入口动作（桌面快捷方式、小组件、外部 Intent）：
     * 复用与主界面相同的状态机路径，保证硬件、持久化与提示一致。
     */
    fun executeQuickAction(action: QuickAction) {
        val state = _uiState.value
        if (!state.canUseTorch) {
            showMessage(if (state.hasFlash) FlashlightMessage.TORCH_UNAVAILABLE else FlashlightMessage.NO_FLASH)
            return
        }
        when (action) {
            QuickAction.Toggle -> onPowerClick()
            QuickAction.TurnOn -> {
                val state = _uiState.value
                if (state.isBlinking && !stopCurrentForSwitch()) return
                val current = _uiState.value
                when {
                    current.isOn -> Unit
                    !current.canUseTorch -> {
                        showMessage(
                            if (current.hasFlash) FlashlightMessage.TORCH_UNAVAILABLE else FlashlightMessage.NO_FLASH,
                        )
                    }
                    else -> turnOnSteady()
                }
            }

            QuickAction.TurnOff -> stopActiveLight()
            QuickAction.ToggleSos -> setSosEnabled(!_uiState.value.isSos)
            QuickAction.ToggleStrobe -> setStrobeEnabled(!_uiState.value.isStrobe)
            is QuickAction.SetTimer -> executeTimerAction(action.minutes)
            is QuickAction.SetBrightnessPercent -> setBrightnessPercent(action.percent)
        }
    }

    /** 从闪烁模式切换到常亮前先关闭当前模式；关闭失败时保留原状态并返回 false。 */
    private fun stopCurrentForSwitch(): Boolean {
        val state = _uiState.value
        if (state.isBlinking) stopBlinking()
        return !_uiState.value.isBlinking
    }

    private fun executeTimerAction(minutes: Int) {
        val state = _uiState.value
        if (minutes <= 0) {
            setAutoOffTimer(0)
            return
        }
        if (!state.canUseTorch) {
            showMessage(if (state.hasFlash) FlashlightMessage.TORCH_UNAVAILABLE else FlashlightMessage.NO_FLASH)
            return
        }
        if (!state.isOn) {
            turnOnSteady()
            if (!_uiState.value.isOn) return
        }
        setAutoOffTimer(minutes.coerceAtMost(MAX_TIMER_MINUTES))
    }

    /**
     * 独立切换照明来源：多级调光设备可在闪光灯与屏幕补光间自由选择；
     * 无闪光灯设备固定为屏幕补光。切换时若正在照明，会先熄灭旧来源的硬件再切到新来源，
     * 闪烁中切换仅重置节奏，由服务下一步按新来源驱动。
     */
    fun setScreenFillEnabled(enabled: Boolean) {
        val state = _uiState.value
        if (!state.hasFlash) return
        if (state.settings.screenFillEnabled == enabled) return
        val wasScreenOnly = state.usesScreenOnly
        val blinking = state.isBlinking
        if (state.isOn) {
            if (enabled && !wasScreenOnly) {
                if (!controller.turnOff()) {
                    showMessage(FlashlightMessage.TURN_OFF_FAILED)
                    return
                }
            } else if (!enabled && wasScreenOnly && !blinking) {
                if (!turnOnHardware(state.brightnessLevel).isSuccess) {
                    showMessage(FlashlightMessage.TURN_ON_FAILED)
                    return
                }
            }
        }
        val newSettings = state.settings.copy(screenFillEnabled = enabled)
        sosStepIndex = 0
        strobeStepIndex = 0
        _uiState.update {
            it.copy(
                settings = newSettings,
                sosStep = -1,
                isLit = if (!it.isOn || blinking) false else true,
                brightnessFallback = if (enabled) false else it.brightnessFallback,
            )
        }
        store.saveSettings(newSettings)
        if (state.isOn) persistTorchState()
    }

    /** 选择屏幕补光颜色预设；仅影响界面补光面，不立即持久化运行态快照。 */
    fun setScreenLightPreset(preset: ScreenLightPreset) {
        if (_uiState.value.settings.screenLightPreset == preset) return
        updateSettings { it.copy(screenLightPreset = preset) }
    }

    fun setThemeMode(mode: ThemeMode) {
        if (_uiState.value.settings.themeMode == mode) return
        updateSettings { it.copy(themeMode = mode) }
    }

    fun setSosSpeed(speed: SosSpeed) {
        if (_uiState.value.settings.sosSpeed == speed) return
        updateSettings { it.copy(sosSpeed = speed) }
    }

    fun setAutoOffOnExit(enabled: Boolean) {
        if (_uiState.value.settings.autoOffOnExit == enabled) return
        updateSettings { it.copy(autoOffOnExit = enabled) }
    }

    /** 开关常亮常驻通知；开启后常亮时由前台服务维持通知与控制动作。 */
    fun setSteadyNotification(enabled: Boolean) {
        if (_uiState.value.settings.steadyNotification == enabled) return
        updateSettings { it.copy(steadyNotification = enabled) }
    }

    private fun updateSettings(transform: (FlashlightSettings) -> FlashlightSettings) {
        _uiState.update { it.copy(settings = transform(it.settings)) }
        store.saveSettings(_uiState.value.settings)
    }

    /**
     * Activity 进入后台（且非配置变更）时调用：
     * SOS / 爆闪由前台服务继续驱动；只有开启“离开应用时自动关闭”时才会熄灭常亮或停止闪烁。
     */
    fun onAppBackgrounded() {
        val state = _uiState.value
        if (state.isOn && state.settings.autoOffOnExit) {
            if (state.isBlinking) stopBlinking() else turnOffSteady()
        }
    }

    fun dismissMessage(messageId: Long) {
        _uiState.update { state ->
            if (state.messageId == messageId) state.copy(message = null) else state
        }
    }

    private fun onTorchEvent(event: TorchEvent) {
        val state = _uiState.value
        if (!state.hasFlash || state.usesScreenOnly) return
        when (event) {
            is TorchEvent.ModeChanged -> {
                // SOS / 爆闪自身会高频开关灯，回调中的开关变化不代表外部操作。
                if (state.isBlinking) return
                if (event.enabled) {
                    if (!state.isOn) {
                        sosStepIndex = 0
                        strobeStepIndex = 0
                        _uiState.update {
                            it.copy(
                                isOn = true,
                                isSos = false,
                                isStrobe = false,
                                isLit = true,
                                sosStep = -1,
                                torchAvailable = true,
                            )
                        }
                        persistTorchState()
                    } else {
                        _uiState.update { it.copy(isLit = true, torchAvailable = true) }
                    }
                } else {
                    if (state.isOn) {
                        sosStepIndex = 0
                        strobeStepIndex = 0
                        _uiState.update {
                            it.copy(isOn = false, isSos = false, isStrobe = false, isLit = false, sosStep = -1, brightnessFallback = false)
                                .withTimerCleared()
                        }
                        persistTorchState()
                    } else if (!state.torchAvailable) {
                        // 熄灭回调也意味着先前的“不可用”已解除。
                        _uiState.update { it.copy(torchAvailable = true) }
                    }
                }
            }

            TorchEvent.Unavailable -> {
                val wasActive = state.isOn || state.isSos || state.isStrobe
                if (!state.torchAvailable && !wasActive) return
                sosStepIndex = 0
                strobeStepIndex = 0
                _uiState.update {
                    it.copy(
                        isOn = false,
                        isSos = false,
                        isStrobe = false,
                        isLit = false,
                        sosStep = -1,
                        torchAvailable = false,
                        brightnessFallback = false,
                        message = FlashlightMessage.TORCH_UNAVAILABLE,
                        messageId = it.messageId + 1,
                    ).withTimerCleared()
                }
                if (wasActive) persistTorchState()
            }
        }
    }

    private fun persistTorchState() {
        brightnessPreviewPending = false
        val state = _uiState.value
        val timerActive = state.isOn && state.timerTotalSeconds > 0 && state.timerEndsAtMillis > 0L
        val sosActive = state.isOn && state.isSos && !state.isStrobe
        val strobeActive = state.isOn && state.isStrobe && !state.isSos
        store.saveTorchState(
            SavedTorchState(
                active = state.isOn,
                sos = sosActive,
                brightnessLevel = state.brightnessLevel,
                timerTotalSeconds = if (timerActive) state.timerTotalSeconds else 0,
                timerEndsAtMillis = if (timerActive) state.timerEndsAtMillis else 0L,
                screenFillPercent = state.screenFillPercent,
                strobe = strobeActive,
                strobeMode = state.strobeMode,
                strobeFrequencyTenths = StrobePattern.snap(state.strobeFrequencyTenths, state.strobeMode),
                screenFill = state.isOn && state.usesScreenOnly,
            ),
        )
    }

    /**
     * 打开硬件手电筒并同步降级状态：接口受限回退到默认亮度时标记 [FlashlightUiState.brightnessFallback]，
     * 仅在从正常进入降级时提示一次，避免拖动亮度或闪烁期间重复弹出 Snackbar。
     */
    private fun turnOnHardware(level: Int, reportFallback: Boolean = true): TorchTurnOnResult {
        val result = controller.turnOn(level)
        if (result == TorchTurnOnResult.FAILURE) return result
        val fallback = result == TorchTurnOnResult.FALLBACK
        val wasFallback = _uiState.value.brightnessFallback
        if (wasFallback != fallback) {
            _uiState.update { it.copy(brightnessFallback = fallback) }
        }
        if (fallback && !wasFallback && reportFallback) {
            showMessage(FlashlightMessage.BRIGHTNESS_FALLBACK)
        }
        return result
    }

    private fun showMessage(message: FlashlightMessage) {
        _uiState.update { it.copy(message = message, messageId = it.messageId + 1) }
    }

    override fun onCleared() {
        controller.unbind()
        super.onCleared()
    }

    companion object {
        /** 定时关闭允许的最大分钟数，与界面档位保持一致。 */
        const val MAX_TIMER_MINUTES = 30

        fun factory(controller: TorchController, store: FlashlightStore): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { FlashlightViewModel(controller, store) }
            }
    }
}

private fun FlashlightUiState.withTimerCleared(): FlashlightUiState =
    if (timerTotalSeconds == 0 && timerRemainingSeconds == 0 && timerEndsAtMillis == 0L) {
        this
    } else {
        copy(timerTotalSeconds = 0, timerRemainingSeconds = 0, timerEndsAtMillis = 0L)
    }
