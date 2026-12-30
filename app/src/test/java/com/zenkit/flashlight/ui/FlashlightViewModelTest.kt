package com.zenkit.flashlight.ui

import com.zenkit.flashlight.data.FlashlightStore
import com.zenkit.flashlight.domain.AutoOffTimer
import com.zenkit.flashlight.domain.BrightnessPresetKind
import com.zenkit.flashlight.domain.FlashlightSettings
import com.zenkit.flashlight.domain.LightSource
import com.zenkit.flashlight.domain.QuickAction
import com.zenkit.flashlight.domain.SavedTorchState
import com.zenkit.flashlight.domain.ScreenLightPreset
import com.zenkit.flashlight.domain.SessionAction
import com.zenkit.flashlight.domain.SosPattern
import com.zenkit.flashlight.domain.SosSpeed
import com.zenkit.flashlight.domain.StrobeMode
import com.zenkit.flashlight.domain.StrobePattern
import com.zenkit.flashlight.domain.ThemeMode
import com.zenkit.flashlight.hardware.TorchCapabilities
import com.zenkit.flashlight.hardware.TorchController
import com.zenkit.flashlight.hardware.TorchEvent
import com.zenkit.flashlight.hardware.TorchTurnOnResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FlashlightViewModelTest {
    private fun capabilities(
        hasFlash: Boolean = true,
        supportsBrightness: Boolean = false,
        maxLevel: Int = 1,
        defaultLevel: Int = 1,
    ) = TorchCapabilities(
        hasFlash = hasFlash,
        supportsBrightness = supportsBrightness,
        maxBrightnessLevel = maxLevel,
        defaultBrightnessLevel = defaultLevel,
    )

    private class FakeTorchController(
        override val capabilities: TorchCapabilities,
    ) : TorchController {
        var listener: ((TorchEvent) -> Unit)? = null
        var bound = false
        var turnOnResult = TorchTurnOnResult.SUCCESS
        var turnOffResult = true
        var hardwareOn = false
        val turnOnLevels = mutableListOf<Int>()
        var turnOffCalls = 0

        override fun bind(listener: (TorchEvent) -> Unit) {
            this.listener = listener
            bound = true
        }

        override fun unbind() {
            bound = false
            listener = null
        }

        override fun turnOn(level: Int): TorchTurnOnResult {
            turnOnLevels += level
            if (turnOnResult.isSuccess) hardwareOn = true
            return turnOnResult
        }

        override fun turnOff(): Boolean {
            turnOffCalls++
            if (turnOffResult) hardwareOn = false
            return turnOffResult
        }

        fun emit(event: TorchEvent) {
            listener?.invoke(event)
        }
    }

    private class FakeFlashlightStore(
        var settings: FlashlightSettings = FlashlightSettings(),
        var torchState: SavedTorchState = SavedTorchState(),
    ) : FlashlightStore {
        var settingsSaves = 0
        var torchSaves = 0

        override fun loadSettings(): FlashlightSettings = settings

        override fun saveSettings(settings: FlashlightSettings) {
            this.settings = settings
            settingsSaves++
        }

        override fun loadTorchState(): SavedTorchState = torchState

        override fun saveTorchState(state: SavedTorchState) {
            torchState = state
            torchSaves++
        }
    }

    @Test
    fun `no flash device uses screen fill for steady sos and strobe without hardware`() {
        val controller = FakeTorchController(capabilities(hasFlash = false))
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)

        val initial = viewModel.uiState.value
        assertFalse(initial.hasFlash)
        assertTrue(initial.usesScreenFill)
        assertTrue(initial.usesScreenOnly)
        assertTrue(initial.canUseTorch)
        assertEquals(LightSource.SCREEN, initial.lightSource)
        assertFalse(initial.isOn)
        assertTrue(controller.bound)
        assertTrue(controller.turnOnLevels.isEmpty())

        viewModel.onPowerClick()
        val afterPower = viewModel.uiState.value
        assertTrue(afterPower.isOn)
        assertTrue(afterPower.isLit)
        assertNull(afterPower.message)
        assertTrue(controller.turnOnLevels.isEmpty())
        assertFalse(controller.hardwareOn)
        assertTrue(store.torchState.active)
        assertTrue(store.torchState.screenFill)

        // 屏幕补光模式下百分比调光生效并持久化。
        viewModel.setBrightnessPercent(42)
        assertEquals(42, viewModel.uiState.value.brightnessPercent)
        assertEquals(42, store.torchState.screenFillPercent)
        assertNull(viewModel.uiState.value.message)
        viewModel.setBrightness(3)
        assertEquals(1, viewModel.uiState.value.brightnessLevel)
        assertEquals(42, viewModel.uiState.value.screenFillPercent)

        // SOS 节奏只切换屏幕点亮态，不触碰硬件。
        viewModel.setSosEnabled(true)
        val sosState = viewModel.uiState.value
        assertTrue(sosState.isOn)
        assertTrue(sosState.isSos)
        assertFalse(sosState.isLit)
        val sosSteps = SosPattern.steps(SosSpeed.STANDARD)
        repeat(6) { index ->
            val expected = sosSteps[index % sosSteps.size]
            assertEquals(expected.durationMs, viewModel.performNextSosStep())
            assertEquals(expected.lit, viewModel.uiState.value.isLit)
            assertTrue(controller.turnOnLevels.isEmpty())
            assertEquals(0, controller.turnOffCalls)
            assertFalse(controller.hardwareOn)
        }

        // 关闭当前闪烁后切到爆闪，同样由屏幕补光面完成节奏。
        viewModel.onPowerClick()
        val off = viewModel.uiState.value
        assertFalse(off.isOn)
        assertFalse(off.isLit)
        assertEquals(0, controller.turnOffCalls)
        viewModel.setStrobeEnabled(true)
        val strobe = viewModel.uiState.value
        assertTrue(strobe.isOn)
        assertTrue(strobe.isStrobe)
        assertFalse(strobe.isSos)
        assertFalse(strobe.isLit)
        val strobeStep = viewModel.performNextStrobeStep()
        assertTrue(strobeStep > 0L)
        assertTrue(controller.turnOnLevels.isEmpty())
        assertEquals(0, controller.turnOffCalls)
        assertFalse(controller.hardwareOn)

        viewModel.onPowerClick()
        val afterStrobeOff = viewModel.uiState.value
        assertFalse(afterStrobeOff.isOn)
        assertFalse(afterStrobeOff.isLit)
        assertFalse(store.torchState.active)
        assertFalse(store.torchState.screenFill)
    }

    @Test
    fun `no flash device restores active sos snapshot as screen fill`() {
        val controller = FakeTorchController(capabilities(hasFlash = false))
        val store = FakeFlashlightStore(
            torchState = SavedTorchState(active = true, sos = true, brightnessLevel = 4),
        )
        val viewModel = FlashlightViewModel(controller, store)

        val initial = viewModel.uiState.value
        assertTrue(initial.isOn)
        assertTrue(initial.isSos)
        assertFalse(initial.isLit)
        assertEquals(1, initial.brightnessLevel)
        assertTrue(controller.turnOnLevels.isEmpty())
        assertEquals(0, controller.turnOffCalls)
        val persisted = store.torchState
        assertTrue(persisted.active)
        assertTrue(persisted.sos)
        assertTrue(persisted.screenFill)
        assertEquals(1, persisted.brightnessLevel)

        val steps = SosPattern.steps(SosSpeed.STANDARD)
        assertEquals(steps.first().durationMs, viewModel.performNextSosStep())
        assertEquals(steps.first().lit, viewModel.uiState.value.isLit)
        assertTrue(controller.turnOnLevels.isEmpty())
    }

    @Test
    fun `initial state loads persisted settings and stays off`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5, defaultLevel = 2),
        )
        val settings = FlashlightSettings(
            themeMode = ThemeMode.DARK,
            sosSpeed = SosSpeed.FAST,
            autoOffOnExit = true,
        )
        val store = FakeFlashlightStore(settings = settings)
        val viewModel = FlashlightViewModel(controller, store)

        val state = viewModel.uiState.value
        assertEquals(settings, state.settings)
        assertFalse(state.isOn)
        assertFalse(state.isSos)
        assertFalse(state.isLit)
        assertTrue(state.torchAvailable)
        assertEquals(1, state.brightnessLevel)
        assertNull(state.message)
        assertEquals(0L, state.messageId)
        assertTrue(controller.bound)
        assertTrue(controller.turnOnLevels.isEmpty())
        assertTrue(controller.turnOnLevels.isEmpty())
        assertEquals(0, store.torchSaves)
    }

    @Test
    fun `power button toggles steady light and persists snapshot`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5),
        )
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 3))
        val viewModel = FlashlightViewModel(controller, store)
        assertEquals(3, viewModel.uiState.value.brightnessLevel)

        viewModel.onPowerClick()
        val on = viewModel.uiState.value
        assertEquals(listOf(3), controller.turnOnLevels)
        assertTrue(on.isOn)
        assertFalse(on.isSos)
        assertTrue(on.isLit)
        assertTrue(on.torchAvailable)
        assertTrue(controller.hardwareOn)
        assertEquals(SavedTorchState(active = true, sos = false, brightnessLevel = 3), store.torchState)
        assertEquals(1, store.torchSaves)

        viewModel.onPowerClick()
        val off = viewModel.uiState.value
        assertEquals(1, controller.turnOffCalls)
        assertFalse(off.isOn)
        assertFalse(off.isLit)
        assertFalse(controller.hardwareOn)
        assertEquals(SavedTorchState(active = false, sos = false, brightnessLevel = 3), store.torchState)
    }

    @Test
    fun `power on failure stays off and reports message`() {
        val controller = FakeTorchController(capabilities()).apply { turnOnResult = TorchTurnOnResult.FAILURE }
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)

        viewModel.onPowerClick()

        val state = viewModel.uiState.value
        assertFalse(state.isOn)
        assertFalse(state.isLit)
        assertEquals(FlashlightMessage.TURN_ON_FAILED, state.message)
        assertEquals(1L, state.messageId)
        assertEquals(listOf(1), controller.turnOnLevels)
        assertFalse(controller.hardwareOn)
        assertFalse(store.torchState.active)

        viewModel.dismissMessage(99L)
        assertNotNull(viewModel.uiState.value.message)
        viewModel.dismissMessage(1L)
        assertNull(viewModel.uiState.value.message)
        assertEquals(1L, viewModel.uiState.value.messageId)
    }

    @Test
    fun `steady turn off failure keeps ui on and reports`() {
        val controller = FakeTorchController(capabilities())
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.onPowerClick()
        assertTrue(viewModel.uiState.value.isOn)

        controller.turnOffResult = false
        viewModel.onPowerClick()
        val failed = viewModel.uiState.value
        assertTrue(failed.isOn)
        assertTrue(failed.isLit)
        assertEquals(FlashlightMessage.TURN_OFF_FAILED, failed.message)
        assertTrue(controller.hardwareOn)
        assertTrue(store.torchState.active)

        controller.turnOffResult = true
        viewModel.onPowerClick()
        assertFalse(viewModel.uiState.value.isOn)
        assertFalse(controller.hardwareOn)
        assertFalse(store.torchState.active)
    }

    @Test
    fun `restore saved steady torch state on startup`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5),
        )
        val saved = SavedTorchState(active = true, sos = false, brightnessLevel = 4)
        val store = FakeFlashlightStore(torchState = saved)
        val viewModel = FlashlightViewModel(controller, store)

        val state = viewModel.uiState.value
        assertEquals(listOf(4), controller.turnOnLevels)
        assertTrue(state.isOn)
        assertFalse(state.isSos)
        assertTrue(state.isLit)
        assertTrue(controller.hardwareOn)
        assertEquals(saved, store.torchState)
        assertEquals(1, store.torchSaves)
    }

    @Test
    fun `restore saved sos waits for first animation step`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 4),
        )
        val saved = SavedTorchState(active = true, sos = true, brightnessLevel = 2)
        val store = FakeFlashlightStore(torchState = saved)
        val viewModel = FlashlightViewModel(controller, store)

        val restored = viewModel.uiState.value
        assertTrue(restored.isOn)
        assertTrue(restored.isSos)
        assertFalse(restored.isLit)
        assertTrue(controller.turnOnLevels.isEmpty())
        assertEquals(saved, store.torchState)

        val firstStep = SosPattern.steps(SosSpeed.STANDARD).first()
        assertEquals(firstStep.durationMs, viewModel.performNextSosStep())
        assertEquals(listOf(2), controller.turnOnLevels)
        assertTrue(viewModel.uiState.value.isLit)
        assertTrue(controller.hardwareOn)
    }

    @Test
    fun `restore failure clears active flag and notifies`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5),
        ).apply { turnOnResult = TorchTurnOnResult.FAILURE }
        val store = FakeFlashlightStore(
            torchState = SavedTorchState(active = true, sos = false, brightnessLevel = 3),
        )
        val viewModel = FlashlightViewModel(controller, store)

        val state = viewModel.uiState.value
        assertFalse(state.isOn)
        assertFalse(state.isLit)
        assertEquals(FlashlightMessage.TURN_ON_FAILED, state.message)
        assertEquals(listOf(3), controller.turnOnLevels)
        assertEquals(SavedTorchState(active = false, sos = false, brightnessLevel = 3), store.torchState)
    }

    @Test
    fun `brightness clamps persists and applies only when lit`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5),
        )
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 9))
        val viewModel = FlashlightViewModel(controller, store)
        assertEquals(5, viewModel.uiState.value.brightnessLevel)

        viewModel.setBrightness(0)
        assertEquals(1, viewModel.uiState.value.brightnessLevel)
        assertEquals(1, store.torchState.brightnessLevel)
        assertTrue(controller.turnOnLevels.isEmpty())

        viewModel.onPowerClick()
        assertEquals(listOf(1), controller.turnOnLevels)
        viewModel.setBrightness(3)
        assertEquals(listOf(1, 3), controller.turnOnLevels)
        assertEquals(3, viewModel.uiState.value.brightnessLevel)
        assertEquals(3, store.torchState.brightnessLevel)

        viewModel.setBrightness(99)
        assertEquals(5, viewModel.uiState.value.brightnessLevel)
        assertEquals(listOf(1, 3, 5), controller.turnOnLevels)
        assertEquals(5, store.torchState.brightnessLevel)

        controller.turnOnResult = TorchTurnOnResult.FAILURE
        viewModel.setBrightness(2)
        val failed = viewModel.uiState.value
        assertEquals(FlashlightMessage.BRIGHTNESS_FAILED, failed.message)
        assertEquals(5, failed.brightnessLevel)
        assertTrue(failed.isOn)
        assertTrue(failed.isLit)
        assertEquals(5, store.torchState.brightnessLevel)
        assertEquals(listOf(1, 3, 5, 2), controller.turnOnLevels)

        controller.turnOnResult = TorchTurnOnResult.SUCCESS
        viewModel.setBrightness(5)
        assertEquals(listOf(1, 3, 5, 2), controller.turnOnLevels)
    }

    @Test
    fun `brightness unsupported reports once and keeps single level`() {
        val controller = FakeTorchController(capabilities(supportsBrightness = false))
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 5))
        val viewModel = FlashlightViewModel(controller, store)
        assertEquals(1, viewModel.uiState.value.brightnessLevel)
        assertFalse(viewModel.uiState.value.supportsBrightness)

        viewModel.onPowerClick()
        assertEquals(listOf(1), controller.turnOnLevels)
        viewModel.setBrightness(2)
        val state = viewModel.uiState.value
        assertEquals(FlashlightMessage.BRIGHTNESS_UNSUPPORTED, state.message)
        assertEquals(1, state.brightnessLevel)
        assertTrue(state.isOn)
        assertEquals(1, store.torchState.brightnessLevel)
    }

    @Test
    fun `fallback mode uses screen fill percent and persists changes`() {
        val controller = FakeTorchController(capabilities(supportsBrightness = false))
        val store = FakeFlashlightStore(
            torchState = SavedTorchState(active = false, screenFillPercent = 35),
        )
        val viewModel = FlashlightViewModel(controller, store)
        val initial = viewModel.uiState.value
        assertTrue(initial.usesScreenFill)
        assertFalse(initial.supportsBrightness)
        assertEquals(35, initial.screenFillPercent)
        assertEquals(35, initial.brightnessPercent)
        assertEquals(100, initial.defaultBrightnessPercent)
        assertTrue(controller.turnOnLevels.isEmpty())

        viewModel.onPowerClick()
        assertEquals(listOf(1), controller.turnOnLevels)
        assertTrue(viewModel.uiState.value.isOn)

        // 屏幕补光模式下调整百分比不触碰闪光灯硬件，也不弹“不支持调光”提示。
        viewModel.setBrightnessPercent(42)
        val changed = viewModel.uiState.value
        assertEquals(42, changed.screenFillPercent)
        assertEquals(42, changed.brightnessPercent)
        assertNull(changed.message)
        assertEquals(42, store.torchState.screenFillPercent)
        assertEquals(listOf(1), controller.turnOnLevels)

        viewModel.setBrightnessPercent(130)
        assertEquals(100, viewModel.uiState.value.screenFillPercent)
        assertEquals(100, store.torchState.screenFillPercent)
        viewModel.setBrightnessPercent(-10)
        assertEquals(0, viewModel.uiState.value.screenFillPercent)
        assertEquals(0, store.torchState.screenFillPercent)

        // 音量键微调按 5% 步进并钳制。
        viewModel.setBrightnessPercent(50)
        viewModel.adjustBrightnessBy(5)
        assertEquals(55, viewModel.uiState.value.brightnessPercent)
        viewModel.adjustBrightnessBy(-10)
        assertEquals(45, viewModel.uiState.value.brightnessPercent)
        viewModel.adjustBrightnessBy(-100)
        assertEquals(0, viewModel.uiState.value.brightnessPercent)

        // 长按最亮、双击回默认（屏幕补光默认 100%）。
        viewModel.setBrightnessPercent(20)
        viewModel.setBrightnessMax()
        assertEquals(100, viewModel.uiState.value.screenFillPercent)
        viewModel.setBrightnessPercent(20)
        viewModel.resetBrightnessToDefault()
        assertEquals(100, viewModel.uiState.value.screenFillPercent)

        // 旧档位接口仍按原有约定提示不支持，且不破坏屏幕补光百分比。
        viewModel.setBrightness(2)
        assertEquals(FlashlightMessage.BRIGHTNESS_UNSUPPORTED, viewModel.uiState.value.message)
        assertEquals(100, viewModel.uiState.value.screenFillPercent)
        assertEquals(1, viewModel.uiState.value.brightnessLevel)
    }

    @Test
    fun `fallback mode restores persisted screen fill percent with saved active state`() {
        val controller = FakeTorchController(capabilities(supportsBrightness = false))
        val saved = SavedTorchState(active = true, brightnessLevel = 1, screenFillPercent = 40)
        val store = FakeFlashlightStore(torchState = saved)
        val viewModel = FlashlightViewModel(controller, store)

        val state = viewModel.uiState.value
        assertTrue(state.isOn)
        assertTrue(state.usesScreenFill)
        assertEquals(40, state.screenFillPercent)
        assertEquals(40, state.brightnessPercent)
        assertEquals(listOf(1), controller.turnOnLevels)
        assertEquals(saved, store.torchState)
    }

    @Test
    fun `fallback mode clamps invalid persisted screen fill percent on startup`() {
        val controller = FakeTorchController(capabilities(supportsBrightness = false))
        val store = FakeFlashlightStore(
            torchState = SavedTorchState(active = false, screenFillPercent = 160),
        )
        val viewModel = FlashlightViewModel(controller, store)
        assertEquals(100, viewModel.uiState.value.screenFillPercent)

        val lowStore = FakeFlashlightStore(
            torchState = SavedTorchState(active = false, screenFillPercent = -20),
        )
        val lowViewModel = FlashlightViewModel(
            FakeTorchController(capabilities(supportsBrightness = false)),
            lowStore,
        )
        assertEquals(0, lowViewModel.uiState.value.screenFillPercent)
    }

    @Test
    fun `manual screen fill switches source independently and persists color preset`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5, defaultLevel = 3),
        )
        val settings = FlashlightSettings(
            screenFillEnabled = true,
            screenLightPreset = ScreenLightPreset.RED,
        )
        val store = FakeFlashlightStore(
            settings = settings,
            torchState = SavedTorchState(active = false, brightnessLevel = 4, screenFillPercent = 30),
        )
        val viewModel = FlashlightViewModel(controller, store)
        val initial = viewModel.uiState.value
        assertTrue(initial.usesScreenFill)
        assertTrue(initial.usesScreenOnly)
        assertFalse(initial.supportsBrightness)
        assertEquals(LightSource.SCREEN, initial.lightSource)
        assertEquals(ScreenLightPreset.RED, initial.screenLightPreset)
        assertEquals(30, initial.brightnessPercent)
        assertEquals(100, initial.defaultBrightnessPercent)
        assertTrue(controller.turnOnLevels.isEmpty())

        viewModel.onPowerClick()
        val on = viewModel.uiState.value
        assertTrue(on.isOn)
        assertTrue(on.isLit)
        assertTrue(controller.turnOnLevels.isEmpty())
        assertFalse(controller.hardwareOn)
        assertTrue(store.torchState.active)
        assertTrue(store.torchState.screenFill)
        assertEquals(30, store.torchState.screenFillPercent)

        // 屏幕补光独立运行时忽略硬件回调，保持开启。
        controller.emit(TorchEvent.Unavailable)
        controller.emit(TorchEvent.ModeChanged(false))
        assertTrue(viewModel.uiState.value.isOn)
        assertTrue(viewModel.uiState.value.isLit)
        assertTrue(viewModel.uiState.value.torchAvailable)
        assertNull(viewModel.uiState.value.message)

        viewModel.setBrightnessPercent(42)
        assertEquals(42, viewModel.uiState.value.brightnessPercent)
        assertEquals(42, store.torchState.screenFillPercent)
        viewModel.selectBrightnessPreset(BrightnessPresetKind.LOW)
        assertEquals(25, viewModel.uiState.value.screenFillPercent)
        viewModel.selectBrightnessPreset(BrightnessPresetKind.HIGH)
        assertEquals(100, viewModel.uiState.value.screenFillPercent)
        viewModel.adjustBrightnessBy(-5)
        assertEquals(95, viewModel.uiState.value.brightnessPercent)
        assertEquals(95, store.torchState.screenFillPercent)

        val savesBeforePreset = store.settingsSaves
        viewModel.setScreenLightPreset(ScreenLightPreset.BLUE)
        assertEquals(ScreenLightPreset.BLUE, viewModel.uiState.value.screenLightPreset)
        assertEquals(ScreenLightPreset.BLUE, store.settings.screenLightPreset)
        assertEquals(savesBeforePreset + 1, store.settingsSaves)
        viewModel.setScreenLightPreset(ScreenLightPreset.BLUE)
        assertEquals(savesBeforePreset + 1, store.settingsSaves)

        // 运行中切回硬件：熄灭旧来源后点亮闪光灯档位；再切回屏幕补光只熄灭硬件。
        viewModel.setScreenFillEnabled(false)
        val hardware = viewModel.uiState.value
        assertTrue(hardware.usesScreenOnly.not())
        assertFalse(hardware.usesScreenFill)
        assertTrue(hardware.supportsBrightness)
        assertEquals(LightSource.FLASH, hardware.lightSource)
        assertTrue(hardware.isOn)
        assertTrue(hardware.isLit)
        assertEquals(listOf(4), controller.turnOnLevels)
        assertTrue(controller.hardwareOn)
        assertEquals(88, hardware.brightnessPercent)
        assertFalse(store.torchState.screenFill)
        assertTrue(store.settings.screenFillEnabled.not())

        viewModel.setScreenFillEnabled(true)
        val screen = viewModel.uiState.value
        assertTrue(screen.usesScreenOnly)
        assertEquals(LightSource.SCREEN, screen.lightSource)
        assertTrue(screen.isOn)
        assertTrue(screen.isLit)
        assertEquals(1, controller.turnOffCalls)
        assertFalse(controller.hardwareOn)
        assertEquals(listOf(4), controller.turnOnLevels)
        assertEquals(95, screen.brightnessPercent)
        assertTrue(store.torchState.screenFill)
        assertEquals(95, store.torchState.screenFillPercent)

        // 手动屏幕补光快照重启后无硬件调用地恢复，并保留颜色预设。
        val restoreController = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5, defaultLevel = 3),
        )
        val restored = FlashlightViewModel(restoreController, store)
        val restoredState = restored.uiState.value
        assertTrue(restoredState.isOn)
        assertTrue(restoredState.isLit)
        assertTrue(restoredState.usesScreenOnly)
        assertEquals(LightSource.SCREEN, restoredState.lightSource)
        assertEquals(ScreenLightPreset.BLUE, restoredState.screenLightPreset)
        assertEquals(95, restoredState.brightnessPercent)
        assertTrue(restoreController.turnOnLevels.isEmpty())
    }

    @Test
    fun `manual screen fill handles source switch during blinking and failures`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5, defaultLevel = 3),
        )
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.onPowerClick()
        assertEquals(listOf(1), controller.turnOnLevels)
        assertTrue(controller.hardwareOn)

        viewModel.setSosEnabled(true)
        viewModel.setScreenFillEnabled(true)
        val switching = viewModel.uiState.value
        assertTrue(switching.isOn)
        assertTrue(switching.isSos)
        assertFalse(switching.isLit)
        assertTrue(switching.usesScreenOnly)
        assertEquals(1, controller.turnOffCalls)
        assertFalse(controller.hardwareOn)
        assertTrue(store.torchState.screenFill)

        val steps = SosPattern.steps(SosSpeed.STANDARD)
        repeat(2) { index ->
            assertEquals(steps[index % steps.size].durationMs, viewModel.performNextSosStep())
            assertEquals(steps[index % steps.size].lit, viewModel.uiState.value.isLit)
        }
        assertEquals(listOf(1), controller.turnOnLevels)
        assertEquals(1, controller.turnOffCalls)

        viewModel.setScreenFillEnabled(false)
        val backToHardware = viewModel.uiState.value
        assertFalse(backToHardware.usesScreenOnly)
        assertTrue(backToHardware.isSos)
        assertFalse(backToHardware.isLit)
        assertEquals(listOf(1), controller.turnOnLevels)
        val firstStep = steps.first()
        val turnOnsBefore = controller.turnOnLevels.size
        val turnOffsBefore = controller.turnOffCalls
        assertEquals(firstStep.durationMs, viewModel.performNextSosStep())
        assertEquals(firstStep.lit, viewModel.uiState.value.isLit)
        if (firstStep.lit) {
            assertEquals(listOf(1, 1), controller.turnOnLevels)
            assertTrue(controller.hardwareOn)
        } else {
            assertEquals(turnOnsBefore, controller.turnOnLevels.size)
            assertEquals(turnOffsBefore + 1, controller.turnOffCalls)
        }

        // 来源切换硬件调用失败时保持原来源与原状态并提示。
        val failController = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5, defaultLevel = 3),
        )
        val failStore = FakeFlashlightStore()
        val failViewModel = FlashlightViewModel(failController, failStore)
        failViewModel.onPowerClick()
        failController.turnOffResult = false
        failViewModel.setScreenFillEnabled(true)
        val turnOffFailed = failViewModel.uiState.value
        assertEquals(FlashlightMessage.TURN_OFF_FAILED, turnOffFailed.message)
        assertFalse(turnOffFailed.usesScreenOnly)
        assertTrue(turnOffFailed.isOn)
        assertFalse(failStore.settings.screenFillEnabled)
        assertTrue(failController.hardwareOn)

        failController.turnOffResult = true
        failViewModel.setScreenFillEnabled(true)
        assertTrue(failViewModel.uiState.value.usesScreenOnly)
        assertFalse(failController.hardwareOn)
        failController.turnOnResult = TorchTurnOnResult.FAILURE
        failViewModel.setScreenFillEnabled(false)
        val turnOnFailed = failViewModel.uiState.value
        assertEquals(FlashlightMessage.TURN_ON_FAILED, turnOnFailed.message)
        assertTrue(turnOnFailed.usesScreenOnly)
        assertTrue(turnOnFailed.isOn)
        assertTrue(failStore.settings.screenFillEnabled)

        failController.turnOnResult = TorchTurnOnResult.SUCCESS
        failViewModel.setScreenFillEnabled(false)
        assertFalse(failViewModel.uiState.value.usesScreenOnly)
        assertTrue(failController.hardwareOn)
        assertFalse(failStore.settings.screenFillEnabled)
    }

    @Test
    fun `percent brightness maps to hardware levels and supports max reset and volume steps`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5, defaultLevel = 3),
        )
        val store = FakeFlashlightStore(
            torchState = SavedTorchState(active = false, brightnessLevel = 2),
        )
        val viewModel = FlashlightViewModel(controller, store)
        val initial = viewModel.uiState.value
        assertFalse(initial.usesScreenFill)
        assertEquals(53, initial.brightnessPercent)
        assertEquals(73, initial.defaultBrightnessPercent)

        viewModel.onPowerClick()
        assertEquals(listOf(2), controller.turnOnLevels)

        // 0..100 感知百分比映射到 1..5 档；相同档位不重复调用硬件。
        viewModel.setBrightnessPercent(100)
        assertEquals(5, viewModel.uiState.value.brightnessLevel)
        assertEquals(100, viewModel.uiState.value.brightnessPercent)
        assertEquals(listOf(2, 5), controller.turnOnLevels)
        assertEquals(5, store.torchState.brightnessLevel)

        viewModel.setBrightnessPercent(50)
        assertEquals(2, viewModel.uiState.value.brightnessLevel)
        assertEquals(53, viewModel.uiState.value.brightnessPercent)
        assertEquals(listOf(2, 5, 2), controller.turnOnLevels)

        viewModel.setBrightnessPercent(70)
        assertEquals(3, viewModel.uiState.value.brightnessLevel)
        assertEquals(73, viewModel.uiState.value.brightnessPercent)
        assertEquals(listOf(2, 5, 2, 3), controller.turnOnLevels)

        viewModel.setBrightnessPercent(99)
        assertEquals(5, viewModel.uiState.value.brightnessLevel)
        assertEquals(listOf(2, 5, 2, 3, 5), controller.turnOnLevels)

        // 长按最亮。
        viewModel.setBrightnessPercent(30)
        assertEquals(2, viewModel.uiState.value.brightnessLevel)
        viewModel.setBrightnessMax()
        assertEquals(5, viewModel.uiState.value.brightnessLevel)
        assertEquals(100, viewModel.uiState.value.brightnessPercent)

        // 双击回硬件默认档位（3 档 = 73%）。
        viewModel.resetBrightnessToDefault()
        assertEquals(3, viewModel.uiState.value.brightnessLevel)
        assertEquals(73, viewModel.uiState.value.brightnessPercent)

        // 音量键基于当前百分比增减后再映射硬件档位。
        viewModel.adjustBrightnessBy(20)
        assertEquals(4, viewModel.uiState.value.brightnessLevel)
        assertEquals(88, viewModel.uiState.value.brightnessPercent)
        viewModel.adjustBrightnessBy(-100)
        assertEquals(1, viewModel.uiState.value.brightnessLevel)
        assertEquals(0, viewModel.uiState.value.brightnessPercent)
        assertEquals(1, store.torchState.brightnessLevel)
    }

    @Test
    fun `volume keys advance one hardware level even when five percent stays in same level`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5, defaultLevel = 3),
        )
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)

        // 5 档硬件从最低档开始，每次 +5% 都应至少上升一档：53 / 73 / 88 / 100。
        val upPercents = mutableListOf<Int>()
        repeat(4) {
            viewModel.adjustBrightnessBy(5)
            upPercents += viewModel.uiState.value.brightnessPercent
        }
        assertEquals(listOf(53, 73, 88, 100), upPercents)
        assertEquals(5, viewModel.uiState.value.brightnessLevel)

        // 已在最亮时继续增大不改变状态，也不会越界。
        val callsAtMax = controller.turnOnLevels.size
        viewModel.adjustBrightnessBy(5)
        assertEquals(5, viewModel.uiState.value.brightnessLevel)
        assertEquals(callsAtMax, controller.turnOnLevels.size)

        val downPercents = mutableListOf<Int>()
        repeat(4) {
            viewModel.adjustBrightnessBy(-5)
            downPercents += viewModel.uiState.value.brightnessPercent
        }
        assertEquals(listOf(88, 73, 53, 0), downPercents)
        viewModel.adjustBrightnessBy(-5)
        assertEquals(0, viewModel.uiState.value.brightnessPercent)
        assertEquals(1, viewModel.uiState.value.brightnessLevel)

        // delta 为 0 时不产生任何变化。
        viewModel.adjustBrightnessBy(0)
        assertEquals(1, viewModel.uiState.value.brightnessLevel)

        // 10 档硬件每个 5% 步进也都应跨越到相邻档位，而不是原地停留。
        val tenLevel = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 10, defaultLevel = 5),
        )
        val tenLevelViewModel = FlashlightViewModel(tenLevel, FakeFlashlightStore())
        tenLevelViewModel.onPowerClick()
        var previousLevel = tenLevelViewModel.uiState.value.brightnessLevel
        repeat(12) {
            tenLevelViewModel.adjustBrightnessBy(5)
            val level = tenLevelViewModel.uiState.value.brightnessLevel
            assertTrue(level >= previousLevel, "亮度只能单调上升：$previousLevel -> $level")
            if (previousLevel < 10) {
                assertTrue(level > previousLevel, "未到最亮时每按一次都应换档：$previousLevel -> $level")
            }
            previousLevel = level
        }
        assertEquals(10, tenLevelViewModel.uiState.value.brightnessLevel)
    }

    @Test
    fun `brightness drag preview updates hardware live and persists once on commit`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5),
        )
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 2))
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.onPowerClick()
        assertEquals(1, store.torchSaves)
        assertEquals(listOf(2), controller.turnOnLevels)

        viewModel.previewBrightnessPercent(75)
        viewModel.previewBrightnessPercent(85)
        viewModel.previewBrightnessPercent(100)
        val previewed = viewModel.uiState.value
        assertEquals(5, previewed.brightnessLevel)
        assertEquals(100, previewed.brightnessPercent)
        assertEquals(listOf(2, 3, 4, 5), controller.turnOnLevels)
        // 拖动预览期间硬件实时跟手，但不写持久化存储。
        assertEquals(1, store.torchSaves)
        assertEquals(2, store.torchState.brightnessLevel)

        viewModel.commitBrightnessPercent(100)
        assertEquals(2, store.torchSaves)
        assertEquals(5, store.torchState.brightnessLevel)
        assertEquals(5, viewModel.uiState.value.brightnessLevel)

        // 没有新的预览位移时，重复提交同一亮度不会重复写存储。
        viewModel.commitBrightnessPercent(100)
        assertEquals(2, store.torchSaves)
    }

    @Test
    fun `screen fill drag preview updates percent live and persists only on release`() {
        val controller = FakeTorchController(capabilities())
        val store = FakeFlashlightStore(torchState = SavedTorchState(screenFillPercent = 40))
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.onPowerClick()
        assertEquals(1, store.torchSaves)

        viewModel.previewBrightnessPercent(41)
        viewModel.previewBrightnessPercent(44)
        assertEquals(44, viewModel.uiState.value.screenFillPercent)
        assertEquals(1, store.torchSaves)
        assertEquals(40, store.torchState.screenFillPercent)

        viewModel.commitBrightnessPercent(45)
        assertEquals(45, viewModel.uiState.value.screenFillPercent)
        assertEquals(2, store.torchSaves)
        assertEquals(45, store.torchState.screenFillPercent)

        viewModel.commitBrightnessPercent(45)
        assertEquals(2, store.torchSaves)
    }

    @Test
    fun `brightness preview failure is silent and commit reports while keeping actual level`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5),
        )
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 2))
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.onPowerClick()
        assertEquals(1, store.torchSaves)

        viewModel.previewBrightnessPercent(75)
        assertEquals(3, viewModel.uiState.value.brightnessLevel)
        assertEquals(1, store.torchSaves)

        controller.turnOnResult = TorchTurnOnResult.FAILURE
        viewModel.previewBrightnessPercent(100)
        assertEquals(3, viewModel.uiState.value.brightnessLevel)
        assertNull(viewModel.uiState.value.message)
        assertEquals(1, store.torchSaves)

        viewModel.commitBrightnessPercent(100)
        val failed = viewModel.uiState.value
        assertEquals(FlashlightMessage.BRIGHTNESS_FAILED, failed.message)
        assertEquals(3, failed.brightnessLevel)
        assertTrue(failed.isOn)
        // 失败后持久化此前预览已实际生效的档位，避免状态快照与硬件不一致。
        assertEquals(2, store.torchSaves)
        assertEquals(3, store.torchState.brightnessLevel)
    }

    @Test
    fun `brightness presets commit hardware levels and screen fill targets`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5),
        )
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 3))
        val viewModel = FlashlightViewModel(controller, store)

        viewModel.selectBrightnessPreset(BrightnessPresetKind.HIGH)
        assertEquals(5, viewModel.uiState.value.brightnessLevel)
        assertEquals(100, viewModel.uiState.value.brightnessPercent)
        assertEquals(1, store.torchSaves)
        assertEquals(5, store.torchState.brightnessLevel)

        viewModel.selectBrightnessPreset(BrightnessPresetKind.MEDIUM)
        assertEquals(3, viewModel.uiState.value.brightnessLevel)
        assertEquals(73, viewModel.uiState.value.brightnessPercent)
        assertEquals(2, store.torchSaves)

        viewModel.selectBrightnessPreset(BrightnessPresetKind.LOW)
        assertEquals(1, viewModel.uiState.value.brightnessLevel)
        assertEquals(0, viewModel.uiState.value.brightnessPercent)
        assertEquals(3, store.torchSaves)

        val fillController = FakeTorchController(capabilities())
        val fillStore = FakeFlashlightStore()
        val fillViewModel = FlashlightViewModel(fillController, fillStore)
        fillViewModel.selectBrightnessPreset(BrightnessPresetKind.LOW)
        assertEquals(25, fillViewModel.uiState.value.screenFillPercent)
        assertEquals(1, fillStore.torchSaves)
        fillViewModel.selectBrightnessPreset(BrightnessPresetKind.MEDIUM)
        assertEquals(50, fillViewModel.uiState.value.screenFillPercent)
        assertEquals(2, fillStore.torchSaves)
        fillViewModel.selectBrightnessPreset(BrightnessPresetKind.HIGH)
        assertEquals(100, fillViewModel.uiState.value.screenFillPercent)
        assertEquals(3, fillStore.torchSaves)
    }

    @Test
    fun `sos runs full morse cycle and repeats until stopped`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 3),
        )
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 2))
        val viewModel = FlashlightViewModel(controller, store)

        viewModel.setSosEnabled(true)
        val started = viewModel.uiState.value
        assertTrue(started.isOn)
        assertTrue(started.isSos)
        assertFalse(started.isLit)
        assertTrue(controller.turnOnLevels.isEmpty())
        assertEquals(SavedTorchState(active = true, sos = true, brightnessLevel = 2), store.torchState)

        val steps = SosPattern.steps(SosSpeed.STANDARD)
        var expectedTurnOffs = 0
        for (index in 0 until SosPattern.STEPS_PER_CYCLE + 1) {
            val expected = steps[index % steps.size]
            val duration = viewModel.performNextSosStep()
            assertEquals(expected.durationMs, duration)
            assertEquals(expected.lit, viewModel.uiState.value.isLit)
            assertEquals(expected.lit, controller.hardwareOn)
            if (expected.lit) {
                assertEquals(index / 2 + 1, controller.turnOnLevels.size)
            } else {
                expectedTurnOffs++
                assertEquals(expectedTurnOffs, controller.turnOffCalls)
            }
        }
        assertEquals(10, controller.turnOnLevels.size)
        assertEquals(9, controller.turnOffCalls)
        assertTrue(controller.turnOnLevels.all { it == 2 })

        viewModel.setSosEnabled(false)
        val stopped = viewModel.uiState.value
        assertFalse(stopped.isOn)
        assertFalse(stopped.isSos)
        assertFalse(stopped.isLit)
        assertFalse(controller.hardwareOn)
        assertEquals(10, controller.turnOffCalls)
        assertEquals(SavedTorchState(active = false, sos = false, brightnessLevel = 2), store.torchState)

        val onCalls = controller.turnOnLevels.size
        val offCalls = controller.turnOffCalls
        assertEquals(0L, viewModel.performNextSosStep())
        assertEquals(onCalls, controller.turnOnLevels.size)
        assertEquals(offCalls, controller.turnOffCalls)
    }

    @Test
    fun `sos aborts when a lit or dark step fails`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 3),
        )
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 2))
        val viewModel = FlashlightViewModel(controller, store)

        viewModel.setSosEnabled(true)
        controller.turnOnResult = TorchTurnOnResult.FAILURE
        assertEquals(0L, viewModel.performNextSosStep())
        val onFailed = viewModel.uiState.value
        assertFalse(onFailed.isOn)
        assertFalse(onFailed.isSos)
        assertFalse(onFailed.isLit)
        assertEquals(FlashlightMessage.TURN_ON_FAILED, onFailed.message)
        assertFalse(store.torchState.active)
        assertFalse(store.torchState.sos)
        assertEquals(0L, viewModel.performNextSosStep())

        val controller2 = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 3),
        )
        val store2 = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 2))
        val viewModel2 = FlashlightViewModel(controller2, store2)
        viewModel2.setSosEnabled(true)
        assertEquals(200L, viewModel2.performNextSosStep())
        assertTrue(controller2.hardwareOn)

        controller2.turnOffResult = false
        assertEquals(0L, viewModel2.performNextSosStep())
        val offFailed = viewModel2.uiState.value
        assertFalse(offFailed.isOn)
        assertFalse(offFailed.isSos)
        assertFalse(offFailed.isLit)
        assertEquals(FlashlightMessage.TURN_OFF_FAILED, offFailed.message)
        assertFalse(store2.torchState.active)
        assertFalse(store2.torchState.sos)
    }

    @Test
    fun `sos stop failure keeps sos active and reports instead of pretending off`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 3),
        )
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 2))
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.setSosEnabled(true)
        viewModel.performNextSosStep()
        assertTrue(viewModel.uiState.value.isLit)

        controller.turnOffResult = false
        viewModel.onPowerClick()
        val failed = viewModel.uiState.value
        assertTrue(failed.isOn)
        assertTrue(failed.isSos)
        assertTrue(failed.isLit)
        assertEquals(FlashlightMessage.TURN_OFF_FAILED, failed.message)
        assertTrue(store.torchState.active)
        assertTrue(store.torchState.sos)

        // 下一步按节奏继续尝试熄灭，成功后 SOS 仍保持运行直到用户再次停止。
        controller.turnOffResult = true
        assertEquals(200L, viewModel.performNextSosStep())
        assertFalse(viewModel.uiState.value.isLit)
        assertTrue(viewModel.uiState.value.isOn)
        assertTrue(viewModel.uiState.value.isSos)
        assertFalse(controller.hardwareOn)

        viewModel.onPowerClick()
        val stopped = viewModel.uiState.value
        assertFalse(stopped.isOn)
        assertFalse(stopped.isSos)
        assertFalse(stopped.isLit)
        assertFalse(store.torchState.active)
    }

    @Test
    fun `power button stops running sos`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 3),
        )
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 2))
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.setSosEnabled(true)
        viewModel.performNextSosStep()
        assertTrue(controller.hardwareOn)

        viewModel.onPowerClick()

        val state = viewModel.uiState.value
        assertFalse(state.isOn)
        assertFalse(state.isSos)
        assertFalse(state.isLit)
        assertFalse(controller.hardwareOn)
        assertEquals(1, controller.turnOffCalls)
        assertEquals(SavedTorchState(active = false, sos = false, brightnessLevel = 2), store.torchState)
        assertEquals(0L, viewModel.performNextSosStep())
    }

    @Test
    fun `switching from steady to sos keeps torch control and persists sos`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 3),
        )
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 2))
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.onPowerClick()
        assertTrue(viewModel.uiState.value.isOn)

        viewModel.setSosEnabled(true)
        val switched = viewModel.uiState.value
        assertTrue(switched.isOn)
        assertTrue(switched.isSos)
        assertFalse(switched.isLit)
        assertEquals(0, controller.turnOffCalls)
        assertEquals(SavedTorchState(active = true, sos = true, brightnessLevel = 2), store.torchState)

        assertEquals(200L, viewModel.performNextSosStep())
        assertEquals(listOf(2, 2), controller.turnOnLevels)
        assertTrue(viewModel.uiState.value.isLit)
        assertEquals(130L, SosPattern.steps(SosSpeed.FAST)[1].durationMs)
    }

    @Test
    fun `external mode callbacks sync state and persistence`() {
        val controller = FakeTorchController(capabilities())
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)

        controller.emit(TorchEvent.ModeChanged(true))
        val on = viewModel.uiState.value
        assertTrue(on.isOn)
        assertTrue(on.isLit)
        assertFalse(on.isSos)
        assertTrue(store.torchState.active)
        assertFalse(store.torchState.sos)

        controller.emit(TorchEvent.ModeChanged(false))
        val off = viewModel.uiState.value
        assertFalse(off.isOn)
        assertFalse(off.isLit)
        assertFalse(store.torchState.active)
    }

    @Test
    fun `sos ignores mode change callbacks caused by its own blinking`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 2),
        )
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 1))
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.setSosEnabled(true)
        viewModel.performNextSosStep()
        assertTrue(viewModel.uiState.value.isLit)

        controller.emit(TorchEvent.ModeChanged(false))
        val afterFalse = viewModel.uiState.value
        assertTrue(afterFalse.isOn)
        assertTrue(afterFalse.isSos)
        assertTrue(afterFalse.isLit)
        controller.emit(TorchEvent.ModeChanged(true))
        val afterTrue = viewModel.uiState.value
        assertTrue(afterTrue.isOn)
        assertTrue(afterTrue.isSos)
        assertTrue(afterTrue.isLit)
        assertTrue(store.torchState.active)
        assertTrue(store.torchState.sos)
    }

    @Test
    fun `unavailable event turns light off stops sos and recovers on callback`() {
        val controller = FakeTorchController(capabilities())
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.onPowerClick()
        assertTrue(viewModel.uiState.value.isOn)

        controller.emit(TorchEvent.Unavailable)
        val unavailable = viewModel.uiState.value
        assertFalse(unavailable.isOn)
        assertFalse(unavailable.isLit)
        assertFalse(unavailable.isSos)
        assertFalse(unavailable.torchAvailable)
        assertEquals(FlashlightMessage.TORCH_UNAVAILABLE, unavailable.message)
        assertFalse(store.torchState.active)

        val messageId = unavailable.messageId
        viewModel.onPowerClick()
        assertEquals(messageId + 1, viewModel.uiState.value.messageId)
        assertFalse(viewModel.uiState.value.isOn)
        assertEquals(listOf(1), controller.turnOnLevels)

        controller.emit(TorchEvent.Unavailable)
        assertEquals(messageId + 1, viewModel.uiState.value.messageId)

        controller.emit(TorchEvent.ModeChanged(false))
        assertTrue(viewModel.uiState.value.torchAvailable)
        viewModel.onPowerClick()
        assertTrue(viewModel.uiState.value.isOn)
        assertEquals(listOf(1, 1), controller.turnOnLevels)

        val sosController = FakeTorchController(capabilities())
        val sosStore = FakeFlashlightStore()
        val sosViewModel = FlashlightViewModel(sosController, sosStore)
        sosViewModel.setSosEnabled(true)
        sosViewModel.performNextSosStep()
        sosController.emit(TorchEvent.Unavailable)
        val stopped = sosViewModel.uiState.value
        assertFalse(stopped.isOn)
        assertFalse(stopped.isSos)
        assertFalse(stopped.torchAvailable)
        assertEquals(FlashlightMessage.TORCH_UNAVAILABLE, stopped.message)
        assertFalse(sosStore.torchState.active)
        assertFalse(sosStore.torchState.sos)
    }

    @Test
    fun `background keeps steady and sos on unless auto off enabled`() {
        val controller = FakeTorchController(capabilities())
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.onPowerClick()
        viewModel.setSosEnabled(true)
        viewModel.onPowerClick() // 关闭，回到纯常亮基线
        controller.emit(TorchEvent.ModeChanged(false))
        viewModel.onPowerClick()
        assertTrue(viewModel.uiState.value.isOn)
        val offCallsBefore = controller.turnOffCalls

        viewModel.onAppBackgrounded()
        assertTrue(viewModel.uiState.value.isOn)
        assertTrue(controller.hardwareOn)
        assertEquals(offCallsBefore, controller.turnOffCalls)
        assertTrue(store.torchState.active)

        val restoredController = FakeTorchController(capabilities())
        val restored = FlashlightViewModel(restoredController, store)
        assertTrue(restored.uiState.value.isOn)
        assertEquals(listOf(1), restoredController.turnOnLevels)

        viewModel.setAutoOffOnExit(true)
        assertTrue(store.settings.autoOffOnExit)
        viewModel.onAppBackgrounded()
        assertFalse(viewModel.uiState.value.isOn)
        assertFalse(controller.hardwareOn)
        assertFalse(store.torchState.active)

        val sosController = FakeTorchController(capabilities())
        val sosStore = FakeFlashlightStore()
        val sosViewModel = FlashlightViewModel(sosController, sosStore)
        sosViewModel.setSosEnabled(true)
        sosViewModel.performNextSosStep()
        assertTrue(sosController.hardwareOn)
        sosViewModel.onAppBackgrounded()
        val kept = sosViewModel.uiState.value
        assertTrue(kept.isOn)
        assertTrue(kept.isSos)
        assertTrue(sosController.hardwareOn)
        assertTrue(sosStore.torchState.active)
        assertTrue(sosStore.torchState.sos)

        val sosAutoStore = FakeFlashlightStore(settings = FlashlightSettings(autoOffOnExit = true))
        val sosAutoController = FakeTorchController(capabilities())
        val sosAutoViewModel = FlashlightViewModel(sosAutoController, sosAutoStore)
        sosAutoViewModel.setSosEnabled(true)
        sosAutoViewModel.performNextSosStep()
        sosAutoViewModel.onAppBackgrounded()
        assertFalse(sosAutoViewModel.uiState.value.isSos)
        assertFalse(sosAutoController.hardwareOn)
        assertFalse(sosAutoStore.torchState.active)
    }

    @Test
    fun `settings persist once per change and speed change affects next sos step`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 2),
        )
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 1))
        val viewModel = FlashlightViewModel(controller, store)

        viewModel.setThemeMode(ThemeMode.DARK)
        viewModel.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, store.settings.themeMode)
        assertEquals(1, store.settingsSaves)

        viewModel.setAutoOffOnExit(true)
        assertTrue(store.settings.autoOffOnExit)
        assertEquals(2, store.settingsSaves)

        viewModel.setSosEnabled(true)
        assertEquals(200L, viewModel.performNextSosStep())
        assertTrue(viewModel.uiState.value.isLit)

        viewModel.setSosSpeed(SosSpeed.FAST)
        viewModel.setSosSpeed(SosSpeed.FAST)
        assertEquals(SosSpeed.FAST, store.settings.sosSpeed)
        assertEquals(3, store.settingsSaves)
        assertEquals(130L, viewModel.performNextSosStep())
        assertFalse(viewModel.uiState.value.isLit)

        viewModel.setSosSpeed(SosSpeed.SLOW)
        assertEquals(SosSpeed.SLOW, store.settings.sosSpeed)
        assertEquals(280L, viewModel.performNextSosStep())
        assertTrue(viewModel.uiState.value.isLit)
    }

    @Test
    fun `brightness changes during sos apply immediately when lit or on next lit step in dark`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5),
        )
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 2))
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.setSosEnabled(true)
        assertEquals(200L, viewModel.performNextSosStep())
        assertEquals(listOf(2), controller.turnOnLevels)
        assertTrue(viewModel.uiState.value.isLit)

        viewModel.setBrightness(4)
        assertEquals(listOf(2, 4), controller.turnOnLevels)
        assertEquals(4, viewModel.uiState.value.brightnessLevel)
        assertEquals(4, store.torchState.brightnessLevel)
        assertTrue(store.torchState.active)
        assertTrue(store.torchState.sos)

        assertEquals(200L, viewModel.performNextSosStep()) // 熄灭步
        assertFalse(viewModel.uiState.value.isLit)
        assertFalse(controller.hardwareOn)
        val onCallsBefore = controller.turnOnLevels.size

        // 熄灭间隔内只更新档位，不直接操作硬件，下一步点亮时生效。
        viewModel.setBrightness(3)
        assertEquals(onCallsBefore, controller.turnOnLevels.size)
        assertNull(viewModel.uiState.value.message)
        assertEquals(3, viewModel.uiState.value.brightnessLevel)
        assertEquals(3, store.torchState.brightnessLevel)
        assertTrue(viewModel.uiState.value.isSos)

        assertEquals(200L, viewModel.performNextSosStep()) // 点亮步使用新档位
        assertEquals(3, controller.turnOnLevels.last())
        assertTrue(viewModel.uiState.value.isLit)
        assertTrue(controller.hardwareOn)

        // SOS 点亮期间切换失败：保留旧档位并提示。
        controller.turnOnResult = TorchTurnOnResult.FAILURE
        viewModel.setBrightness(5)
        assertEquals(FlashlightMessage.BRIGHTNESS_FAILED, viewModel.uiState.value.message)
        assertEquals(3, viewModel.uiState.value.brightnessLevel)
        assertEquals(3, store.torchState.brightnessLevel)
        assertTrue(viewModel.uiState.value.isSos)

        controller.turnOnResult = TorchTurnOnResult.SUCCESS
        viewModel.setBrightness(5)
        assertEquals(5, controller.turnOnLevels.last())
        assertEquals(5, viewModel.uiState.value.brightnessLevel)
        assertEquals(5, store.torchState.brightnessLevel)
    }

    @Test
    fun `sos step index tracks rhythm progress and clears when sos ends`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 3),
        )
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 2))
        val viewModel = FlashlightViewModel(controller, store)
        assertEquals(-1, viewModel.uiState.value.sosStep)

        viewModel.setSosEnabled(true)
        assertEquals(-1, viewModel.uiState.value.sosStep)
        val steps = SosPattern.steps(SosSpeed.STANDARD)
        for (index in 0 until SosPattern.STEPS_PER_CYCLE + 1) {
            assertEquals(steps[index % steps.size].durationMs, viewModel.performNextSosStep())
            assertEquals(index % steps.size, viewModel.uiState.value.sosStep)
        }

        viewModel.setSosEnabled(false)
        assertEquals(-1, viewModel.uiState.value.sosStep)

        viewModel.onPowerClick()
        assertTrue(viewModel.uiState.value.isOn)
        assertEquals(-1, viewModel.uiState.value.sosStep)
        viewModel.onPowerClick()
        assertEquals(-1, viewModel.uiState.value.sosStep)

        viewModel.setSosEnabled(true)
        viewModel.performNextSosStep()
        assertEquals(0, viewModel.uiState.value.sosStep)
        controller.emit(TorchEvent.Unavailable)
        assertEquals(-1, viewModel.uiState.value.sosStep)

        // SOS 自身闪烁触发的开关回调既不推进也不清除节奏索引。
        val restoredController = FakeTorchController(capabilities())
        val restoredStore = FakeFlashlightStore(
            torchState = SavedTorchState(active = true, sos = true, brightnessLevel = 1),
        )
        val restored = FlashlightViewModel(restoredController, restoredStore)
        assertEquals(-1, restored.uiState.value.sosStep)
        restored.performNextSosStep()
        assertEquals(0, restored.uiState.value.sosStep)
        assertTrue(restored.uiState.value.isLit)
        restoredController.emit(TorchEvent.ModeChanged(false))
        assertEquals(0, restored.uiState.value.sosStep)
        assertTrue(restored.uiState.value.isSos)

        // 节奏步执行失败中止 SOS 时也会复位。
        controller.emit(TorchEvent.ModeChanged(false))
        viewModel.setSosEnabled(true)
        viewModel.performNextSosStep()
        assertEquals(0, viewModel.uiState.value.sosStep)
        controller.turnOffResult = false
        assertEquals(0L, viewModel.performNextSosStep())
        assertEquals(-1, viewModel.uiState.value.sosStep)
    }

    @Test
    fun `auto off timer counts down and turns off steady torch when expired`() {
        val controller = FakeTorchController(capabilities())
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)

        // 关闭状态下不能开启定时。
        viewModel.setAutoOffTimer(AutoOffTimer.FIVE.minutes)
        assertEquals(0, viewModel.uiState.value.timerTotalSeconds)
        assertEquals(0, viewModel.uiState.value.timerRemainingSeconds)
        assertFalse(viewModel.uiState.value.hasActiveTimer)

        viewModel.onPowerClick()
        viewModel.setAutoOffTimer(AutoOffTimer.FIVE.minutes)
        val armed = viewModel.uiState.value
        assertTrue(armed.hasActiveTimer)
        assertEquals(300, armed.timerTotalSeconds)
        assertEquals(300, armed.timerRemainingSeconds)

        repeat(299) { viewModel.tickTimer() }
        assertEquals(1, viewModel.uiState.value.timerRemainingSeconds)
        assertTrue(viewModel.uiState.value.isOn)
        assertTrue(controller.hardwareOn)

        viewModel.tickTimer()
        val expired = viewModel.uiState.value
        assertFalse(expired.isOn)
        assertFalse(expired.isLit)
        assertEquals(0, expired.timerTotalSeconds)
        assertEquals(0, expired.timerRemainingSeconds)
        assertFalse(expired.hasActiveTimer)
        assertFalse(controller.hardwareOn)
        assertFalse(store.torchState.active)

        // 到点后再 tick 不会操作硬件。
        val offCalls = controller.turnOffCalls
        viewModel.tickTimer()
        assertEquals(offCalls, controller.turnOffCalls)
    }

    @Test
    fun `auto off timer presets reset countdown and can be cancelled`() {
        val controller = FakeTorchController(capabilities())
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.onPowerClick()

        viewModel.setAutoOffTimer(AutoOffTimer.FIFTEEN.minutes)
        repeat(5) { viewModel.tickTimer() }
        assertEquals(895, viewModel.uiState.value.timerRemainingSeconds)

        // 选择新档位会以完整时长重新开始。
        viewModel.setAutoOffTimer(AutoOffTimer.FIVE.minutes)
        assertEquals(300, viewModel.uiState.value.timerTotalSeconds)
        assertEquals(300, viewModel.uiState.value.timerRemainingSeconds)

        // 重复选择当前档位不重置正在进行的倒计时。
        viewModel.tickTimer()
        assertEquals(299, viewModel.uiState.value.timerRemainingSeconds)
        viewModel.setAutoOffTimer(AutoOffTimer.FIVE.minutes)
        assertEquals(299, viewModel.uiState.value.timerRemainingSeconds)

        // 选择“关闭”取消定时，照明与硬件保持开启。
        viewModel.setAutoOffTimer(AutoOffTimer.OFF.minutes)
        assertEquals(0, viewModel.uiState.value.timerTotalSeconds)
        assertEquals(0, viewModel.uiState.value.timerRemainingSeconds)
        assertFalse(viewModel.uiState.value.hasActiveTimer)
        assertTrue(viewModel.uiState.value.isOn)
        assertTrue(controller.hardwareOn)

        // 手动关闭手电筒会同时清空定时。
        viewModel.setAutoOffTimer(AutoOffTimer.THIRTY.minutes)
        assertEquals(1800, viewModel.uiState.value.timerRemainingSeconds)
        viewModel.onPowerClick()
        assertFalse(viewModel.uiState.value.isOn)
        assertEquals(0, viewModel.uiState.value.timerTotalSeconds)
        assertEquals(0, viewModel.uiState.value.timerRemainingSeconds)
    }

    @Test
    fun `auto off timer expires during sos and clears on manual stop`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 3),
        )
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 2))
        val viewModel = FlashlightViewModel(controller, store)

        viewModel.setSosEnabled(true)
        viewModel.performNextSosStep()
        viewModel.setAutoOffTimer(AutoOffTimer.FIVE.minutes)
        assertTrue(viewModel.uiState.value.hasActiveTimer)
        assertEquals(300, viewModel.uiState.value.timerRemainingSeconds)

        // SOS 运行中手动停止，定时同步取消。
        viewModel.setSosEnabled(false)
        assertEquals(0, viewModel.uiState.value.timerTotalSeconds)
        assertEquals(0, viewModel.uiState.value.timerRemainingSeconds)

        // 再次开启 SOS + 定时，倒计时结束时连 SOS 一并停止。
        viewModel.setSosEnabled(true)
        viewModel.performNextSosStep()
        viewModel.setAutoOffTimer(AutoOffTimer.FIVE.minutes)
        repeat(300) { viewModel.tickTimer() }
        val expired = viewModel.uiState.value
        assertFalse(expired.isOn)
        assertFalse(expired.isSos)
        assertFalse(expired.isLit)
        assertEquals(0, expired.timerTotalSeconds)
        assertEquals(0, expired.timerRemainingSeconds)
        assertFalse(controller.hardwareOn)
        assertFalse(store.torchState.active)
        assertFalse(store.torchState.sos)
        assertEquals(0L, viewModel.performNextSosStep())
    }

    @Test
    fun `auto off timer clears when torch becomes unavailable`() {
        val controller = FakeTorchController(capabilities())
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.onPowerClick()
        viewModel.setAutoOffTimer(AutoOffTimer.FIVE.minutes)
        assertTrue(viewModel.uiState.value.hasActiveTimer)

        controller.emit(TorchEvent.Unavailable)
        val unavailable = viewModel.uiState.value
        assertFalse(unavailable.isOn)
        assertEquals(0, unavailable.timerTotalSeconds)
        assertEquals(0, unavailable.timerRemainingSeconds)
        assertFalse(unavailable.hasActiveTimer)

        controller.emit(TorchEvent.ModeChanged(false))
        viewModel.onPowerClick()
        viewModel.setAutoOffTimer(AutoOffTimer.FIVE.minutes)
        assertTrue(viewModel.uiState.value.hasActiveTimer)
        viewModel.stopActiveLight()
        assertFalse(viewModel.uiState.value.isOn)
        assertEquals(0, viewModel.uiState.value.timerRemainingSeconds)
        assertFalse(controller.hardwareOn)
    }

    @Test
    fun `auto off timer restores remaining time from persisted deadline`() {
        val controller = FakeTorchController(capabilities())
        val store = FakeFlashlightStore()
        var now = 1_000_000L
        val viewModel = FlashlightViewModel(controller, store) { now }

        viewModel.onPowerClick()
        viewModel.setAutoOffTimer(AutoOffTimer.FIVE.minutes)
        assertEquals(300, viewModel.uiState.value.timerTotalSeconds)
        assertEquals(300, viewModel.uiState.value.timerRemainingSeconds)
        assertEquals(now + 300_000L, store.torchState.timerEndsAtMillis)

        repeat(5) { viewModel.tickTimer() }
        now += 5_000L

        // 模拟进程重启：按截止时间换算出剩余 295 秒并恢复倒计时。
        val restoredController = FakeTorchController(capabilities())
        val restored = FlashlightViewModel(restoredController, store) { now }
        assertEquals(300, restored.uiState.value.timerTotalSeconds)
        assertEquals(295, restored.uiState.value.timerRemainingSeconds)
        assertTrue(restored.uiState.value.hasActiveTimer)
        assertTrue(restoredController.hardwareOn)

        // 取消定时后持久化字段同步清空。
        restored.setAutoOffTimer(AutoOffTimer.OFF.minutes)
        assertEquals(0, store.torchState.timerTotalSeconds)
        assertEquals(0L, store.torchState.timerEndsAtMillis)

        // 进程在定时结束后重启：不再恢复定时，并尊重自动关闭不再重新点亮照明。
        restored.setAutoOffTimer(AutoOffTimer.FIVE.minutes)
        now += 300_000L
        val expiredController = FakeTorchController(capabilities())
        val expired = FlashlightViewModel(expiredController, store) { now }
        assertFalse(expired.uiState.value.isOn)
        assertFalse(expired.uiState.value.isLit)
        assertEquals(0, expired.uiState.value.timerTotalSeconds)
        assertEquals(0, expired.uiState.value.timerRemainingSeconds)
        assertFalse(expired.uiState.value.hasActiveTimer)
        assertTrue(expiredController.turnOnLevels.isEmpty())
        assertFalse(expiredController.hardwareOn)
        assertFalse(store.torchState.active)
        assertEquals(0, store.torchState.timerTotalSeconds)
        assertEquals(0L, store.torchState.timerEndsAtMillis)
    }

    @Test
    fun `timer tick catches up after long delay and ignores backwards clock`() {
        val controller = FakeTorchController(capabilities())
        val store = FakeFlashlightStore()
        var now = 1_000_000L
        val viewModel = FlashlightViewModel(controller, store) { now }
        viewModel.onPowerClick()
        viewModel.setAutoOffTimer(AutoOffTimer.FIVE.minutes)
        assertEquals(now + 300_000L, store.torchState.timerEndsAtMillis)

        // 模拟主线程被挂起 12.5 秒，只补跑一次 tick 也应立刻追到剩余 288 秒。
        now += 12_500L
        viewModel.tickTimer()
        assertEquals(288, viewModel.uiState.value.timerRemainingSeconds)
        assertTrue(viewModel.uiState.value.isOn)

        // 系统时钟回拨时倒计时不会倒退变大，仍按最小一秒继续。
        now -= 50_000L
        viewModel.tickTimer()
        assertEquals(287, viewModel.uiState.value.timerRemainingSeconds)

        // 时钟已越过截止时间：本次 tick 立即到点关闭。
        now = 1_000_000L + 300_000L + 1L
        viewModel.tickTimer()
        val expired = viewModel.uiState.value
        assertFalse(expired.isOn)
        assertFalse(expired.isLit)
        assertEquals(0, expired.timerTotalSeconds)
        assertEquals(0, expired.timerRemainingSeconds)
        assertFalse(controller.hardwareOn)
        assertFalse(store.torchState.active)
    }

    @Test
    fun `notification stop failure keeps steady torch timer and persistence`() {
        val controller = FakeTorchController(capabilities())
        val store = FakeFlashlightStore()
        val now = 1_000_000L
        val viewModel = FlashlightViewModel(controller, store) { now }
        viewModel.onPowerClick()
        viewModel.setAutoOffTimer(AutoOffTimer.FIVE.minutes)

        // 通知栏关闭失败：保持点亮、倒计时与已持久化截止时间，供用户重试。
        controller.turnOffResult = false
        viewModel.stopActiveLight()
        val failed = viewModel.uiState.value
        assertTrue(failed.isOn)
        assertTrue(failed.hasActiveTimer)
        assertEquals(300, failed.timerRemainingSeconds)
        assertEquals(FlashlightMessage.TURN_OFF_FAILED, failed.message)
        assertTrue(controller.hardwareOn)
        assertTrue(store.torchState.active)
        assertEquals(now + 300_000L, store.torchState.timerEndsAtMillis)

        // 再次关闭成功后才熄灭并清空定时。
        controller.turnOffResult = true
        viewModel.stopActiveLight()
        val stopped = viewModel.uiState.value
        assertFalse(stopped.isOn)
        assertFalse(stopped.hasActiveTimer)
        assertEquals(0, stopped.timerTotalSeconds)
        assertFalse(controller.hardwareOn)
        assertFalse(store.torchState.active)
        assertEquals(0, store.torchState.timerTotalSeconds)
        assertEquals(0L, store.torchState.timerEndsAtMillis)
    }

    @Test
    fun `expired timer sos snapshot stays off on restart and keeps display settings`() {
        val controller = FakeTorchController(capabilities())
        val store = FakeFlashlightStore(
            torchState = SavedTorchState(
                active = true,
                sos = true,
                brightnessLevel = 3,
                timerTotalSeconds = 300,
                timerEndsAtMillis = 900_000L,
                screenFillPercent = 60,
            ),
        )
        val viewModel = FlashlightViewModel(controller, store) { 1_000_000L }
        val state = viewModel.uiState.value
        assertFalse(state.isOn)
        assertFalse(state.isSos)
        assertFalse(state.isLit)
        assertFalse(state.hasActiveTimer)
        // 单档硬件没有多级档位，开机时按降级能力钳制到 1 档，但屏幕补光百分比仍保留。
        assertEquals(1, state.brightnessLevel)
        assertEquals(60, state.screenFillPercent)
        assertEquals(0L, viewModel.performNextSosStep())
        assertTrue(controller.turnOnLevels.isEmpty())
        assertFalse(store.torchState.active)
        assertFalse(store.torchState.sos)
        assertEquals(1, store.torchState.brightnessLevel)
        assertEquals(60, store.torchState.screenFillPercent)
        assertEquals(0, store.torchState.timerTotalSeconds)
        assertEquals(0L, store.torchState.timerEndsAtMillis)
    }

    @Test
    fun `quick actions toggle on off and switch between sos and steady`() {
        val controller = FakeTorchController(capabilities())
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)

        viewModel.executeQuickAction(QuickAction.TurnOn)
        assertTrue(viewModel.uiState.value.isOn)
        assertTrue(viewModel.uiState.value.isLit)
        assertTrue(controller.hardwareOn)

        viewModel.executeQuickAction(QuickAction.TurnOff)
        assertFalse(viewModel.uiState.value.isOn)
        assertFalse(controller.hardwareOn)

        viewModel.executeQuickAction(QuickAction.Toggle)
        assertTrue(viewModel.uiState.value.isOn)
        assertTrue(controller.hardwareOn)

        viewModel.executeQuickAction(QuickAction.ToggleSos)
        assertTrue(viewModel.uiState.value.isOn)
        assertTrue(viewModel.uiState.value.isSos)

        // SOS 运行中执行“开启常亮”：先熄灭 SOS 再以常亮重新点亮。
        viewModel.executeQuickAction(QuickAction.TurnOn)
        val steady = viewModel.uiState.value
        assertTrue(steady.isOn)
        assertFalse(steady.isSos)
        assertTrue(steady.isLit)
        assertTrue(controller.hardwareOn)

        // SOS 熄灭失败时保持 SOS 状态，不谎报已切换为常亮。
        viewModel.executeQuickAction(QuickAction.ToggleSos)
        controller.turnOffResult = false
        viewModel.executeQuickAction(QuickAction.TurnOn)
        assertTrue(viewModel.uiState.value.isSos)
        assertEquals(FlashlightMessage.TURN_OFF_FAILED, viewModel.uiState.value.message)
        controller.turnOffResult = true

        // 再次执行 Toggle 会整体关闭 SOS。
        viewModel.executeQuickAction(QuickAction.Toggle)
        val off = viewModel.uiState.value
        assertFalse(off.isOn)
        assertFalse(off.isSos)
        assertFalse(off.isLit)
        assertFalse(controller.hardwareOn)
    }

    @Test
    fun `quick timer action powers on steady then schedules timer and cancels with zero`() {
        val controller = FakeTorchController(capabilities())
        val store = FakeFlashlightStore()
        val now = 1_000_000L
        val viewModel = FlashlightViewModel(controller, store) { now }

        viewModel.executeQuickAction(QuickAction.SetTimer(15))
        val scheduled = viewModel.uiState.value
        assertTrue(scheduled.isOn)
        assertTrue(scheduled.isLit)
        assertTrue(scheduled.hasActiveTimer)
        assertEquals(15 * 60, scheduled.timerTotalSeconds)
        assertEquals(15 * 60, scheduled.timerRemainingSeconds)
        assertEquals(now + 15 * 60 * 1000L, scheduled.timerEndsAtMillis)
        assertEquals(now + 15 * 60 * 1000L, store.torchState.timerEndsAtMillis)

        viewModel.executeQuickAction(QuickAction.SetTimer(0))
        val cancelled = viewModel.uiState.value
        assertTrue(cancelled.isOn)
        assertFalse(cancelled.hasActiveTimer)
        assertEquals(0, cancelled.timerTotalSeconds)
        assertEquals(0L, cancelled.timerEndsAtMillis)

        // 硬件点亮失败时保持关闭且不设置定时。
        viewModel.executeQuickAction(QuickAction.TurnOff)
        controller.turnOnResult = TorchTurnOnResult.FAILURE
        viewModel.executeQuickAction(QuickAction.SetTimer(5))
        val failed = viewModel.uiState.value
        assertFalse(failed.isOn)
        assertFalse(failed.hasActiveTimer)
        assertEquals(FlashlightMessage.TURN_ON_FAILED, failed.message)
    }

    @Test
    fun `quick brightness action applies hardware level or screen fill percent`() {
        val hardwareController = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5, defaultLevel = 3),
        )
        val hardwareStore = FakeFlashlightStore()
        val hardwareViewModel = FlashlightViewModel(hardwareController, hardwareStore)
        hardwareViewModel.executeQuickAction(QuickAction.TurnOn)
        hardwareViewModel.executeQuickAction(QuickAction.SetBrightnessPercent(100))
        val hardware = hardwareViewModel.uiState.value
        assertTrue(hardware.isOn)
        assertEquals(5, hardware.brightnessLevel)
        assertEquals(100, hardware.brightnessPercent)
        assertEquals(5, hardwareStore.torchState.brightnessLevel)

        val fillController = FakeTorchController(capabilities(supportsBrightness = false))
        val fillStore = FakeFlashlightStore()
        val fillViewModel = FlashlightViewModel(fillController, fillStore)
        fillViewModel.executeQuickAction(QuickAction.SetBrightnessPercent(45))
        assertEquals(45, fillViewModel.uiState.value.screenFillPercent)
        assertEquals(45, fillStore.torchState.screenFillPercent)
    }

    @Test
    fun `quick action without flash uses screen fill and leaves hardware untouched`() {
        val controller = FakeTorchController(capabilities(hasFlash = false))
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)

        viewModel.executeQuickAction(QuickAction.TurnOn)
        val state = viewModel.uiState.value
        assertTrue(state.isOn)
        assertTrue(state.isLit)
        assertNull(state.message)
        assertTrue(controller.turnOnLevels.isEmpty())
        assertFalse(controller.hardwareOn)

        viewModel.executeQuickAction(QuickAction.SetBrightnessPercent(45))
        assertEquals(45, viewModel.uiState.value.brightnessPercent)
        assertEquals(45, store.torchState.screenFillPercent)

        viewModel.executeQuickAction(QuickAction.ToggleSos)
        assertTrue(viewModel.uiState.value.isSos)
        val stepDuration = viewModel.performNextSosStep()
        assertTrue(stepDuration > 0L)
        assertTrue(controller.turnOnLevels.isEmpty())

        viewModel.executeQuickAction(QuickAction.TurnOff)
        assertFalse(viewModel.uiState.value.isOn)
        assertFalse(store.torchState.active)

        // 无闪光灯设备上的有效爆闪快照按屏幕补光恢复，不触碰硬件。
        val strobeStore = FakeFlashlightStore(
            torchState = SavedTorchState(
                active = true,
                brightnessLevel = 4,
                strobe = true,
                strobeMode = StrobeMode.BEACON,
                strobeFrequencyTenths = 15,
            ),
        )
        val strobeViewModel = FlashlightViewModel(controller, strobeStore)
        val restored = strobeViewModel.uiState.value
        assertTrue(restored.isOn)
        assertTrue(restored.isStrobe)
        assertEquals(StrobeMode.BEACON, restored.strobeMode)
        assertEquals(15, restored.strobeFrequencyTenths)
        assertTrue(strobeViewModel.performNextStrobeStep() > 0L)
        assertTrue(controller.turnOnLevels.isEmpty())
        assertTrue(strobeStore.torchState.active)
        assertTrue(strobeStore.torchState.screenFill)
    }

    @Test
    fun `strobe steps cycle with brightness and mode frequency changes persist immediately`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5),
        )
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 2))
        val viewModel = FlashlightViewModel(controller, store)

        viewModel.setStrobeEnabled(true)
        val enabled = viewModel.uiState.value
        assertTrue(enabled.isOn)
        assertTrue(enabled.isStrobe)
        assertTrue(enabled.isBlinking)
        assertTrue(enabled.needsSession)
        assertFalse(enabled.isLit)
        assertTrue(enabled.torchAvailable)
        assertTrue(store.torchState.active)
        assertFalse(store.torchState.sos)
        assertTrue(store.torchState.strobe)
        assertEquals(StrobeMode.STROBE, store.torchState.strobeMode)
        assertEquals(StrobePattern.STROBE_DEFAULT_TENTHS, store.torchState.strobeFrequencyTenths)

        assertEquals(50L, viewModel.performNextStrobeStep())
        assertTrue(viewModel.uiState.value.isLit)
        assertEquals(listOf(2), controller.turnOnLevels)
        assertTrue(controller.hardwareOn)
        assertEquals(150L, viewModel.performNextStrobeStep())
        assertFalse(viewModel.uiState.value.isLit)
        assertFalse(controller.hardwareOn)
        assertEquals(50L, viewModel.performNextStrobeStep())
        assertTrue(controller.hardwareOn)

        // 点亮期间调亮度立即生效并写入爆闪快照。
        viewModel.setBrightness(4)
        assertEquals(4, controller.turnOnLevels.last())
        assertEquals(4, store.torchState.brightnessLevel)
        assertTrue(store.torchState.strobe)

        // 熄灭间隔内调亮度只记录，下一步点亮生效。
        assertEquals(150L, viewModel.performNextStrobeStep())
        assertFalse(viewModel.uiState.value.isLit)
        val onCallsBefore = controller.turnOnLevels.size
        viewModel.setBrightness(5)
        assertEquals(onCallsBefore, controller.turnOnLevels.size)
        assertEquals(5, store.torchState.brightnessLevel)
        assertTrue(store.torchState.strobe)
        assertEquals(50L, viewModel.performNextStrobeStep())
        assertEquals(5, controller.turnOnLevels.last())

        // 切换信标：频率按信标上限吸附为 2.0Hz，运行中立即持久化并按新节奏从下一步开始。
        viewModel.setStrobeMode(StrobeMode.BEACON)
        val beacon = viewModel.uiState.value
        assertEquals(StrobeMode.BEACON, beacon.strobeMode)
        assertEquals(20, beacon.strobeFrequencyTenths)
        assertEquals(StrobeMode.BEACON, store.settings.strobeMode)
        assertEquals(20, store.settings.strobeFrequencyTenths)
        assertEquals(StrobeMode.BEACON, store.torchState.strobeMode)
        assertEquals(20, store.torchState.strobeFrequencyTenths)
        assertTrue(store.torchState.strobe)
        assertEquals(350L, viewModel.performNextStrobeStep())
        assertTrue(viewModel.uiState.value.isLit)
        assertEquals(150L, viewModel.performNextStrobeStep())
        assertFalse(viewModel.uiState.value.isLit)

        // 运行中降频到 1.5Hz：重置节奏，重新从点亮步开始，持久化新频率。
        viewModel.adjustStrobeFrequency(-1)
        assertEquals(15, viewModel.uiState.value.strobeFrequencyTenths)
        assertEquals(15, store.settings.strobeFrequencyTenths)
        assertEquals(15, store.torchState.strobeFrequencyTenths)
        assertEquals(BeaconStepExpectation.ON_MS, viewModel.performNextStrobeStep())
        assertTrue(viewModel.uiState.value.isLit)
        assertEquals(BeaconStepExpectation.OFF_MS, viewModel.performNextStrobeStep())
        assertFalse(viewModel.uiState.value.isLit)

        // 停止爆闪后回到关闭态，但保留已选择的模式与频率配置。
        viewModel.setStrobeEnabled(false)
        val stopped = viewModel.uiState.value
        assertFalse(stopped.isOn)
        assertFalse(stopped.isStrobe)
        assertFalse(stopped.isBlinking)
        assertFalse(stopped.isLit)
        assertFalse(stopped.needsSession)
        assertEquals(StrobeMode.BEACON, stopped.strobeMode)
        assertEquals(15, stopped.strobeFrequencyTenths)
        assertFalse(controller.hardwareOn)
        assertFalse(store.torchState.active)
        assertFalse(store.torchState.strobe)
        assertEquals(0L, viewModel.performNextStrobeStep())
    }

    private object BeaconStepExpectation {
        const val ON_MS = 466L
        const val OFF_MS = 200L
    }

    @Test
    fun `strobe mode and frequency persist once per change and clamp to mode range`() {
        val controller = FakeTorchController(capabilities())
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)

        viewModel.setStrobeMode(StrobeMode.STROBE)
        assertEquals(0, store.settingsSaves)

        viewModel.setStrobeMode(StrobeMode.BEACON)
        assertEquals(StrobeMode.BEACON, viewModel.uiState.value.strobeMode)
        assertEquals(20, viewModel.uiState.value.strobeFrequencyTenths)
        assertEquals(StrobeMode.BEACON, store.settings.strobeMode)
        assertEquals(20, store.settings.strobeFrequencyTenths)
        assertEquals(1, store.settingsSaves)
        assertEquals(0, store.torchSaves)

        // 已在边界时调整不写入设置。
        viewModel.adjustStrobeFrequency(0)
        viewModel.adjustStrobeFrequency(1)
        assertEquals(1, store.settingsSaves)
        assertEquals(20, viewModel.uiState.value.strobeFrequencyTenths)

        viewModel.adjustStrobeFrequency(-1)
        assertEquals(15, viewModel.uiState.value.strobeFrequencyTenths)
        assertEquals(15, store.settings.strobeFrequencyTenths)
        assertEquals(2, store.settingsSaves)

        // 切回爆闪时 1.5Hz 向上吸附到 2.0Hz。
        viewModel.setStrobeMode(StrobeMode.STROBE)
        assertEquals(20, viewModel.uiState.value.strobeFrequencyTenths)
        assertEquals(StrobeMode.STROBE, store.settings.strobeMode)
        assertEquals(3, store.settingsSaves)

        viewModel.adjustStrobeFrequency(-10)
        assertEquals(10, viewModel.uiState.value.strobeFrequencyTenths)
        assertEquals(4, store.settingsSaves)
        viewModel.adjustStrobeFrequency(-1)
        assertEquals(10, viewModel.uiState.value.strobeFrequencyTenths)
        assertEquals(4, store.settingsSaves)
        viewModel.adjustStrobeFrequency(100)
        assertEquals(100, viewModel.uiState.value.strobeFrequencyTenths)
        assertEquals(5, store.settingsSaves)
        viewModel.adjustStrobeFrequency(1)
        assertEquals(100, viewModel.uiState.value.strobeFrequencyTenths)
        assertEquals(5, store.settingsSaves)
        assertTrue(controller.turnOnLevels.isEmpty())
        assertFalse(store.torchState.active)
    }

    @Test
    fun `strobe guards no flash and unavailable device then recovers`() {
        val controller = FakeTorchController(capabilities())
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)

        controller.emit(TorchEvent.Unavailable)
        assertFalse(viewModel.uiState.value.torchAvailable)
        viewModel.setStrobeEnabled(true)
        val unavailable = viewModel.uiState.value
        assertEquals(FlashlightMessage.TORCH_UNAVAILABLE, unavailable.message)
        assertFalse(unavailable.isStrobe)
        assertFalse(unavailable.isOn)
        assertEquals(0L, viewModel.performNextStrobeStep())
        assertTrue(controller.turnOnLevels.isEmpty())

        controller.emit(TorchEvent.ModeChanged(false))
        assertTrue(viewModel.uiState.value.torchAvailable)
        viewModel.setStrobeEnabled(true)
        assertTrue(viewModel.uiState.value.isStrobe)
        assertTrue(controller.bound)
    }

    @Test
    fun `strobe step failure stops blinking clears timer and reports message`() {
        val onController = FakeTorchController(capabilities())
        val onStore = FakeFlashlightStore()
        val onViewModel = FlashlightViewModel(onController, onStore)
        onViewModel.setStrobeEnabled(true)
        onViewModel.setAutoOffTimer(AutoOffTimer.FIVE.minutes)
        assertTrue(onViewModel.uiState.value.hasActiveTimer)
        onController.turnOnResult = TorchTurnOnResult.FAILURE
        assertEquals(0L, onViewModel.performNextStrobeStep())
        val onFailed = onViewModel.uiState.value
        assertFalse(onFailed.isOn)
        assertFalse(onFailed.isStrobe)
        assertFalse(onFailed.isLit)
        assertFalse(onFailed.hasActiveTimer)
        assertEquals(FlashlightMessage.TURN_ON_FAILED, onFailed.message)
        assertFalse(onStore.torchState.active)
        assertFalse(onStore.torchState.strobe)
        assertEquals(0, onStore.torchState.timerTotalSeconds)

        val offController = FakeTorchController(capabilities())
        val offStore = FakeFlashlightStore()
        val offViewModel = FlashlightViewModel(offController, offStore)
        offViewModel.setStrobeEnabled(true)
        assertEquals(50L, offViewModel.performNextStrobeStep())
        offViewModel.setAutoOffTimer(AutoOffTimer.FIVE.minutes)
        offController.turnOffResult = false
        assertEquals(0L, offViewModel.performNextStrobeStep())
        val offFailed = offViewModel.uiState.value
        assertFalse(offFailed.isOn)
        assertFalse(offFailed.isStrobe)
        assertFalse(offFailed.isLit)
        assertFalse(offFailed.hasActiveTimer)
        assertEquals(FlashlightMessage.TURN_OFF_FAILED, offFailed.message)
        assertTrue(offController.hardwareOn)
        assertFalse(offStore.torchState.active)
        assertEquals(0, offStore.torchState.timerTotalSeconds)
    }

    @Test
    fun `auto off timer expiry stops strobe and clears snapshot`() {
        val controller = FakeTorchController(capabilities())
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.setStrobeEnabled(true)
        assertEquals(50L, viewModel.performNextStrobeStep())
        viewModel.setAutoOffTimer(AutoOffTimer.FIVE.minutes)
        assertTrue(store.torchState.strobe)
        assertEquals(300, store.torchState.timerTotalSeconds)

        repeat(299) { viewModel.tickTimer() }
        assertEquals(1, viewModel.uiState.value.timerRemainingSeconds)
        assertTrue(viewModel.uiState.value.isStrobe)
        assertTrue(controller.hardwareOn)

        viewModel.tickTimer()
        val expired = viewModel.uiState.value
        assertFalse(expired.isOn)
        assertFalse(expired.isStrobe)
        assertFalse(expired.isLit)
        assertFalse(expired.hasActiveTimer)
        assertFalse(controller.hardwareOn)
        assertFalse(store.torchState.active)
        assertFalse(store.torchState.strobe)
        assertEquals(0, store.torchState.timerTotalSeconds)
        assertEquals(0L, viewModel.performNextStrobeStep())
    }

    @Test
    fun `strobe ignores mode callbacks and restores snapshot or discards expired timer`() {
        val controller = FakeTorchController(capabilities())
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.setStrobeEnabled(true)
        assertEquals(50L, viewModel.performNextStrobeStep())
        assertTrue(viewModel.uiState.value.isLit)

        controller.emit(TorchEvent.ModeChanged(false))
        val ignored = viewModel.uiState.value
        assertTrue(ignored.isOn)
        assertTrue(ignored.isStrobe)
        assertTrue(ignored.isLit)
        controller.emit(TorchEvent.ModeChanged(true))
        assertTrue(viewModel.uiState.value.isStrobe)
        assertTrue(viewModel.uiState.value.isLit)

        controller.emit(TorchEvent.Unavailable)
        val unavailable = viewModel.uiState.value
        assertFalse(unavailable.isOn)
        assertFalse(unavailable.isStrobe)
        assertFalse(unavailable.isLit)
        assertFalse(unavailable.torchAvailable)
        assertEquals(FlashlightMessage.TORCH_UNAVAILABLE, unavailable.message)
        assertFalse(store.torchState.active)
        assertFalse(store.torchState.strobe)

        // 进程重启后恢复爆闪快照：不立即点亮，由服务下一步驱动硬件。
        val restoreController = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5),
        )
        val restoreStore = FakeFlashlightStore(
            torchState = SavedTorchState(
                active = true,
                brightnessLevel = 2,
                strobe = true,
                strobeMode = StrobeMode.BEACON,
                strobeFrequencyTenths = 15,
            ),
        )
        val restored = FlashlightViewModel(restoreController, restoreStore)
        val restoredState = restored.uiState.value
        assertTrue(restoredState.isOn)
        assertTrue(restoredState.isStrobe)
        assertFalse(restoredState.isSos)
        assertFalse(restoredState.isLit)
        assertTrue(restoredState.needsSession)
        assertEquals(StrobeMode.BEACON, restoredState.strobeMode)
        assertEquals(15, restoredState.strobeFrequencyTenths)
        assertEquals(2, restoredState.brightnessLevel)
        assertTrue(restoreController.turnOnLevels.isEmpty())
        assertTrue(restoreStore.torchState.active)
        assertTrue(restoreStore.torchState.strobe)
        assertEquals(BeaconStepExpectation.ON_MS, restored.performNextStrobeStep())
        assertEquals(listOf(2), restoreController.turnOnLevels)

        // 定时在进程不在期间到点：尊重自动关闭，不恢复爆闪。
        val expiredController = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5),
        )
        val expiredStore = FakeFlashlightStore(
            torchState = SavedTorchState(
                active = true,
                brightnessLevel = 2,
                timerTotalSeconds = 300,
                timerEndsAtMillis = 900_000L,
                strobe = true,
                strobeMode = StrobeMode.BEACON,
                strobeFrequencyTenths = 15,
            ),
        )
        val expired = FlashlightViewModel(expiredController, expiredStore) { 1_000_000L }
        val expiredState = expired.uiState.value
        assertFalse(expiredState.isOn)
        assertFalse(expiredState.isStrobe)
        assertFalse(expiredState.isLit)
        assertFalse(expiredState.hasActiveTimer)
        assertEquals(StrobeMode.STROBE, expiredState.strobeMode)
        assertEquals(StrobePattern.STROBE_DEFAULT_TENTHS, expiredState.strobeFrequencyTenths)
        assertEquals(0L, expired.performNextStrobeStep())
        assertTrue(expiredController.turnOnLevels.isEmpty())
        assertFalse(expiredStore.torchState.active)
        assertFalse(expiredStore.torchState.strobe)
        assertEquals(0, expiredStore.torchState.timerTotalSeconds)
    }

    @Test
    fun `quick strobe action switches among steady sos and strobe modes`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 2),
        )
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 1))
        val viewModel = FlashlightViewModel(controller, store)

        viewModel.executeQuickAction(QuickAction.ToggleStrobe)
        val strobeStarted = viewModel.uiState.value
        assertTrue(strobeStarted.isOn)
        assertTrue(strobeStarted.isStrobe)
        assertFalse(strobeStarted.isSos)
        assertFalse(strobeStarted.isLit)
        assertTrue(store.torchState.active)
        assertTrue(store.torchState.strobe)
        assertFalse(store.torchState.sos)
        assertEquals(50L, viewModel.performNextStrobeStep())
        assertTrue(controller.hardwareOn)

        viewModel.executeQuickAction(QuickAction.ToggleStrobe)
        assertFalse(viewModel.uiState.value.isOn)
        assertFalse(viewModel.uiState.value.isStrobe)
        assertFalse(controller.hardwareOn)

        // SOS 与爆闪相互切换时保持互斥。
        viewModel.executeQuickAction(QuickAction.ToggleSos)
        assertTrue(viewModel.uiState.value.isSos)
        assertEquals(200L, viewModel.performNextSosStep())
        viewModel.executeQuickAction(QuickAction.ToggleStrobe)
        val strobeFromSos = viewModel.uiState.value
        assertTrue(strobeFromSos.isStrobe)
        assertFalse(strobeFromSos.isSos)
        assertTrue(store.torchState.strobe)
        assertFalse(store.torchState.sos)
        assertEquals(50L, viewModel.performNextStrobeStep())
        assertTrue(viewModel.uiState.value.isLit)

        viewModel.executeQuickAction(QuickAction.ToggleSos)
        val sosFromStrobe = viewModel.uiState.value
        assertTrue(sosFromStrobe.isSos)
        assertFalse(sosFromStrobe.isStrobe)
        assertTrue(store.torchState.sos)
        assertFalse(store.torchState.strobe)

        // 爆闪运行中执行“开启常亮”：先停止闪烁再以常亮点亮；停止失败时保留爆闪。
        viewModel.executeQuickAction(QuickAction.ToggleStrobe)
        assertEquals(50L, viewModel.performNextStrobeStep())
        controller.turnOffResult = false
        viewModel.executeQuickAction(QuickAction.TurnOn)
        assertTrue(viewModel.uiState.value.isStrobe)
        assertEquals(FlashlightMessage.TURN_OFF_FAILED, viewModel.uiState.value.message)
        controller.turnOffResult = true
        viewModel.executeQuickAction(QuickAction.TurnOn)
        val steady = viewModel.uiState.value
        assertTrue(steady.isOn)
        assertTrue(steady.isLit)
        assertFalse(steady.isSos)
        assertFalse(steady.isStrobe)
        assertTrue(controller.hardwareOn)
        assertFalse(store.torchState.sos)
        assertFalse(store.torchState.strobe)

        viewModel.executeQuickAction(QuickAction.ToggleSos)
        viewModel.performNextSosStep()
        viewModel.executeQuickAction(QuickAction.TurnOff)
        val off = viewModel.uiState.value
        assertFalse(off.isOn)
        assertFalse(off.isSos)
        assertFalse(off.isStrobe)
        assertFalse(controller.hardwareOn)
        assertFalse(store.torchState.active)
    }

    @Test
    fun `strobe respects auto off on exit and notification stop action`() {
        val controller = FakeTorchController(capabilities())
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.setStrobeEnabled(true)
        assertEquals(50L, viewModel.performNextStrobeStep())
        viewModel.onAppBackgrounded()
        assertTrue(viewModel.uiState.value.isStrobe)
        assertTrue(controller.hardwareOn)
        assertTrue(store.torchState.active)
        assertTrue(store.torchState.strobe)

        // 通知栏关闭失败时保留爆闪状态，重试成功后才熄灭。
        controller.turnOffResult = false
        viewModel.stopActiveLight()
        assertTrue(viewModel.uiState.value.isStrobe)
        assertEquals(FlashlightMessage.TURN_OFF_FAILED, viewModel.uiState.value.message)
        assertTrue(controller.hardwareOn)
        controller.turnOffResult = true
        viewModel.stopActiveLight()
        val stopped = viewModel.uiState.value
        assertFalse(stopped.isOn)
        assertFalse(stopped.isStrobe)
        assertFalse(stopped.isLit)
        assertFalse(controller.hardwareOn)
        assertFalse(store.torchState.active)
        assertFalse(store.torchState.strobe)

        val autoController = FakeTorchController(capabilities())
        val autoStore = FakeFlashlightStore(
            settings = FlashlightSettings(autoOffOnExit = true),
        )
        val autoViewModel = FlashlightViewModel(autoController, autoStore)
        autoViewModel.setStrobeEnabled(true)
        assertEquals(50L, autoViewModel.performNextStrobeStep())
        autoViewModel.onAppBackgrounded()
        assertFalse(autoViewModel.uiState.value.isOn)
        assertFalse(autoViewModel.uiState.value.isStrobe)
        assertFalse(autoController.hardwareOn)
        assertFalse(autoStore.torchState.active)
        assertFalse(autoStore.torchState.strobe)
    }

    @Test
    fun `steady notification policy requires session only for steady on`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5, defaultLevel = 3),
        )
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 3))
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.onPowerClick()
        assertTrue(viewModel.uiState.value.isOn)
        assertFalse(viewModel.uiState.value.keepsSteadyNotification)
        assertFalse(viewModel.uiState.value.needsSession)

        // 开关开启后常亮期间需要前台会话；重复设置不重复持久化。
        viewModel.setSteadyNotification(true)
        viewModel.setSteadyNotification(true)
        assertTrue(store.settings.steadyNotification)
        assertEquals(1, store.settingsSaves)
        assertTrue(viewModel.uiState.value.keepsSteadyNotification)
        assertTrue(viewModel.uiState.value.needsSession)

        // 定时关闭叠加时常亮通知继续保留，由同一会话驱动倒计时与快捷动作。
        viewModel.setAutoOffTimer(5)
        assertTrue(viewModel.uiState.value.keepsSteadyNotification)
        assertTrue(viewModel.uiState.value.hasActiveTimer)
        assertTrue(viewModel.uiState.value.needsSession)

        // 进入 SOS 闪烁后由闪烁驱动会话，不再视为常亮常驻通知。
        viewModel.setSosEnabled(true)
        assertTrue(viewModel.uiState.value.isSos)
        assertFalse(viewModel.uiState.value.keepsSteadyNotification)
        assertTrue(viewModel.uiState.value.needsSession)

        // 关闭后不再需要任何前台会话。
        viewModel.stopActiveLight()
        assertFalse(viewModel.uiState.value.isOn)
        assertFalse(viewModel.uiState.value.keepsSteadyNotification)
        assertFalse(viewModel.uiState.value.needsSession)

        // 关闭状态下切换设置只更新偏好，不触发会话。
        viewModel.setSteadyNotification(false)
        assertEquals(2, store.settingsSaves)
        assertFalse(store.settings.steadyNotification)
        assertFalse(viewModel.uiState.value.needsSession)
    }

    @Test
    fun `steady notification blinks stay out of steady session and auto off ends it`() {
        val strobeController = FakeTorchController(capabilities())
        val strobeStore = FakeFlashlightStore(settings = FlashlightSettings(steadyNotification = true))
        val strobeViewModel = FlashlightViewModel(strobeController, strobeStore)
        strobeViewModel.setStrobeEnabled(true)
        assertTrue(strobeViewModel.uiState.value.isStrobe)
        assertFalse(strobeViewModel.uiState.value.keepsSteadyNotification)
        assertTrue(strobeViewModel.uiState.value.needsSession)

        // 离场自动关闭与常亮通知同时开启时，进入后台熄灭常亮并释放会话。
        val autoController = FakeTorchController(capabilities())
        val autoStore = FakeFlashlightStore(
            settings = FlashlightSettings(autoOffOnExit = true, steadyNotification = true),
        )
        val autoViewModel = FlashlightViewModel(autoController, autoStore)
        autoViewModel.onPowerClick()
        assertTrue(autoViewModel.uiState.value.keepsSteadyNotification)
        autoViewModel.onAppBackgrounded()
        assertFalse(autoViewModel.uiState.value.isOn)
        assertFalse(autoViewModel.uiState.value.keepsSteadyNotification)
        assertFalse(autoViewModel.uiState.value.needsSession)
        assertFalse(autoController.hardwareOn)
    }

    @Test
    fun `session actions adjust hardware brightness cycle timer and stop`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5, defaultLevel = 3),
        )
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 3))
        val now = 1_000_000L
        val viewModel = FlashlightViewModel(controller, store) { now }
        viewModel.onPowerClick()
        assertEquals(listOf(3), controller.turnOnLevels)

        viewModel.executeSessionAction(SessionAction.BRIGHTNESS_UP)
        assertEquals(4, viewModel.uiState.value.brightnessLevel)
        assertEquals(88, viewModel.uiState.value.brightnessPercent)
        assertEquals(4, store.torchState.brightnessLevel)

        viewModel.executeSessionAction(SessionAction.BRIGHTNESS_DOWN)
        assertEquals(3, viewModel.uiState.value.brightnessLevel)
        assertEquals(73, viewModel.uiState.value.brightnessPercent)

        // 定时动作按 关 → 5 → 15 → 30 → 关 循环，每次都持久化截止时间。
        viewModel.executeSessionAction(SessionAction.CYCLE_TIMER)
        assertEquals(300, viewModel.uiState.value.timerTotalSeconds)
        assertEquals(300, viewModel.uiState.value.timerRemainingSeconds)
        assertTrue(viewModel.uiState.value.hasActiveTimer)
        assertEquals(now + 300_000L, store.torchState.timerEndsAtMillis)

        viewModel.executeSessionAction(SessionAction.CYCLE_TIMER)
        assertEquals(900, viewModel.uiState.value.timerTotalSeconds)
        assertEquals(now + 900_000L, store.torchState.timerEndsAtMillis)

        viewModel.executeSessionAction(SessionAction.CYCLE_TIMER)
        assertEquals(1800, viewModel.uiState.value.timerTotalSeconds)

        viewModel.executeSessionAction(SessionAction.CYCLE_TIMER)
        assertEquals(0, viewModel.uiState.value.timerTotalSeconds)
        assertFalse(viewModel.uiState.value.hasActiveTimer)
        assertEquals(0L, store.torchState.timerEndsAtMillis)

        // 亮度切换失败时保留实际档位并提示。
        controller.turnOnResult = TorchTurnOnResult.FAILURE
        viewModel.executeSessionAction(SessionAction.BRIGHTNESS_UP)
        assertEquals(3, viewModel.uiState.value.brightnessLevel)
        assertEquals(FlashlightMessage.BRIGHTNESS_FAILED, viewModel.uiState.value.message)
        controller.turnOnResult = TorchTurnOnResult.SUCCESS

        viewModel.executeSessionAction(SessionAction.STOP)
        val stopped = viewModel.uiState.value
        assertFalse(stopped.isOn)
        assertFalse(controller.hardwareOn)
        assertFalse(store.torchState.active)

        // 关闭状态下的定时动作被忽略。
        viewModel.executeSessionAction(SessionAction.CYCLE_TIMER)
        assertEquals(0, viewModel.uiState.value.timerTotalSeconds)
        assertFalse(viewModel.uiState.value.isOn)
    }

    @Test
    fun `session actions tune screen fill brightness and stop without hardware`() {
        val controller = FakeTorchController(capabilities(hasFlash = false))
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.onPowerClick()
        viewModel.setBrightnessPercent(50)

        viewModel.executeSessionAction(SessionAction.BRIGHTNESS_UP)
        assertEquals(55, viewModel.uiState.value.brightnessPercent)
        assertEquals(55, store.torchState.screenFillPercent)
        viewModel.executeSessionAction(SessionAction.BRIGHTNESS_DOWN)
        assertEquals(50, viewModel.uiState.value.brightnessPercent)
        viewModel.executeSessionAction(SessionAction.BRIGHTNESS_DOWN)
        assertEquals(45, viewModel.uiState.value.brightnessPercent)
        assertEquals(45, store.torchState.screenFillPercent)
        assertTrue(controller.turnOnLevels.isEmpty())

        viewModel.executeSessionAction(SessionAction.CYCLE_TIMER)
        assertTrue(viewModel.uiState.value.hasActiveTimer)
        assertEquals(300, viewModel.uiState.value.timerTotalSeconds)
        viewModel.executeSessionAction(SessionAction.CYCLE_TIMER)
        assertEquals(900, viewModel.uiState.value.timerTotalSeconds)

        viewModel.executeSessionAction(SessionAction.STOP)
        val stopped = viewModel.uiState.value
        assertFalse(stopped.isOn)
        assertFalse(stopped.hasActiveTimer)
        assertFalse(store.torchState.active)
        assertTrue(controller.turnOnLevels.isEmpty())
        assertEquals(0, controller.turnOffCalls)
    }

    @Test
    fun `brightness fallback flags degraded hardware and reports once until cleared`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5, defaultLevel = 3),
        )
        val store = FakeFlashlightStore()
        val viewModel = FlashlightViewModel(controller, store)
        viewModel.onPowerClick()
        assertFalse(viewModel.uiState.value.brightnessFallback)
        assertNull(viewModel.uiState.value.message)

        controller.turnOnResult = TorchTurnOnResult.FALLBACK
        viewModel.setBrightnessPercent(100)
        val entered = viewModel.uiState.value
        assertTrue(entered.brightnessFallback)
        assertTrue(entered.isOn)
        assertTrue(entered.isLit)
        assertEquals(FlashlightMessage.BRIGHTNESS_FALLBACK, entered.message)
        val messageId = entered.messageId
        assertEquals(5, entered.brightnessLevel)

        // 持续处于降级状态时不再重复弹出提示。
        viewModel.setBrightnessPercent(70)
        val repeated = viewModel.uiState.value
        assertTrue(repeated.brightnessFallback)
        assertEquals(FlashlightMessage.BRIGHTNESS_FALLBACK, repeated.message)
        assertEquals(messageId, repeated.messageId)
        assertEquals(3, repeated.brightnessLevel)

        // 恢复多档调光后清除降级标记。
        controller.turnOnResult = TorchTurnOnResult.SUCCESS
        viewModel.setBrightnessPercent(100)
        assertFalse(viewModel.uiState.value.brightnessFallback)

        // 熄灭后再次进入降级会重新提示一次。
        controller.turnOnResult = TorchTurnOnResult.FALLBACK
        viewModel.setBrightnessPercent(70)
        assertTrue(viewModel.uiState.value.brightnessFallback)
        viewModel.setBrightnessPercent(100)
        assertEquals(messageId + 1, viewModel.uiState.value.messageId)

        viewModel.onPowerClick()
        val off = viewModel.uiState.value
        assertFalse(off.isOn)
        assertFalse(off.brightnessFallback)
        assertFalse(controller.hardwareOn)
    }

    @Test
    fun `restore from degraded hardware flags fallback without snackbar and source switch clears`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5, defaultLevel = 3),
        ).apply { turnOnResult = TorchTurnOnResult.FALLBACK }
        val store = FakeFlashlightStore(
            torchState = SavedTorchState(active = true, brightnessLevel = 3),
        )
        val viewModel = FlashlightViewModel(controller, store)
        val restored = viewModel.uiState.value
        assertTrue(restored.isOn)
        assertTrue(restored.isLit)
        assertTrue(restored.brightnessFallback)
        assertNull(restored.message)
        assertEquals(listOf(3), controller.turnOnLevels)
        assertEquals(73, restored.brightnessPercent)

        // 手动切到屏幕补光清除降级标记，切回硬件再次降级时重新标记。
        viewModel.setScreenFillEnabled(true)
        assertTrue(viewModel.uiState.value.usesScreenOnly)
        assertFalse(viewModel.uiState.value.brightnessFallback)
        assertFalse(controller.hardwareOn)

        viewModel.setScreenFillEnabled(false)
        assertFalse(viewModel.uiState.value.usesScreenFill)
        assertTrue(viewModel.uiState.value.brightnessFallback)
        assertTrue(controller.hardwareOn)
        assertEquals(FlashlightMessage.BRIGHTNESS_FALLBACK, viewModel.uiState.value.message)
    }

    @Test
    fun `blinking steps entering fallback keep blinking and clear flag when stopped`() {
        val controller = FakeTorchController(
            capabilities(supportsBrightness = true, maxLevel = 5, defaultLevel = 3),
        ).apply { turnOnResult = TorchTurnOnResult.FALLBACK }
        val store = FakeFlashlightStore(torchState = SavedTorchState(brightnessLevel = 3))
        val viewModel = FlashlightViewModel(controller, store)

        viewModel.setSosEnabled(true)
        assertTrue(viewModel.performNextSosStep() > 0L)
        val lit = viewModel.uiState.value
        assertTrue(lit.isOn)
        assertTrue(lit.isSos)
        assertTrue(lit.isLit)
        assertTrue(lit.brightnessFallback)
        assertEquals(FlashlightMessage.BRIGHTNESS_FALLBACK, lit.message)

        viewModel.setSosEnabled(false)
        val stopped = viewModel.uiState.value
        assertFalse(stopped.isOn)
        assertFalse(stopped.isSos)
        assertFalse(stopped.isLit)
        assertFalse(stopped.brightnessFallback)
        assertFalse(controller.hardwareOn)
    }
}
