package com.zenkit.flashlight.data

import com.zenkit.flashlight.domain.FlashlightSettings
import com.zenkit.flashlight.domain.SavedTorchState
import com.zenkit.flashlight.domain.SosSpeed
import com.zenkit.flashlight.domain.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals

class PreferencesFlashlightStoreTest {
    @Test
    fun `empty storage returns defaults`() {
        val store = PreferencesFlashlightStore(InMemoryKeyValueStore())
        assertEquals(FlashlightSettings(), store.loadSettings())
        assertEquals(SavedTorchState(), store.loadTorchState())
    }

    @Test
    fun `settings and torch state persist through key value store`() {
        val keyValues = InMemoryKeyValueStore()
        val store = PreferencesFlashlightStore(keyValues)

        val settings = FlashlightSettings(
            themeMode = ThemeMode.LIGHT,
            sosSpeed = SosSpeed.FAST,
            autoOffOnExit = true,
        )
        val torchState = SavedTorchState(active = true, sos = false, brightnessLevel = 4)
        store.saveSettings(settings)
        store.saveTorchState(torchState)

        val reopened = PreferencesFlashlightStore(keyValues)
        assertEquals(settings, reopened.loadSettings())
        assertEquals(torchState, reopened.loadTorchState())
    }

    @Test
    fun `saved values overwrite previous ones and bad raw values degrade to defaults`() {
        val keyValues = InMemoryKeyValueStore()
        val store = PreferencesFlashlightStore(keyValues)
        store.saveSettings(FlashlightSettings(ThemeMode.DARK, SosSpeed.SLOW, true))
        store.saveSettings(FlashlightSettings(ThemeMode.SYSTEM, SosSpeed.STANDARD, false))
        assertEquals(FlashlightSettings(), store.loadSettings())

        keyValues.putString(PreferencesFlashlightStore.KEY_SETTINGS, "not-a-valid-record")
        keyValues.putString(PreferencesFlashlightStore.KEY_TORCH_STATE, "not-a-valid-record")
        assertEquals(FlashlightSettings(), store.loadSettings())
        assertEquals(SavedTorchState(), store.loadTorchState())
    }
}

class InMemoryKeyValueStore : KeyValueStore {
    private val values = mutableMapOf<String, String>()
    override fun getString(key: String): String? = values[key]
    override fun putString(key: String, value: String) {
        values[key] = value
    }
}
