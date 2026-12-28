package com.zenkit.flashlight.data

import android.content.Context
import com.zenkit.flashlight.domain.FlashlightSettings
import com.zenkit.flashlight.domain.SavedTorchState

/** 设置与手电筒运行态快照的持久化接口，便于 ViewModel 单测替换。 */
interface FlashlightStore {
    fun loadSettings(): FlashlightSettings
    fun saveSettings(settings: FlashlightSettings)
    fun loadTorchState(): SavedTorchState
    fun saveTorchState(state: SavedTorchState)
}

/** 基于 SharedPreferences 的实现，实际读写委托给 [KeyValueStore]。 */
class PreferencesFlashlightStore(
    private val keyValueStore: KeyValueStore,
) : FlashlightStore {
    override fun loadSettings(): FlashlightSettings =
        FlashlightStateCodec.decodeSettings(keyValueStore.getString(KEY_SETTINGS))

    override fun saveSettings(settings: FlashlightSettings) {
        keyValueStore.putString(KEY_SETTINGS, FlashlightStateCodec.encodeSettings(settings))
    }

    override fun loadTorchState(): SavedTorchState =
        FlashlightStateCodec.decodeTorchState(keyValueStore.getString(KEY_TORCH_STATE))

    override fun saveTorchState(state: SavedTorchState) {
        keyValueStore.putString(KEY_TORCH_STATE, FlashlightStateCodec.encodeTorchState(state))
    }

    companion object {
        const val PREFS_NAME = "flashlight_prefs"
        const val KEY_SETTINGS = "settings"
        const val KEY_TORCH_STATE = "torch_state"

        fun create(context: Context): PreferencesFlashlightStore {
            val prefs = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return PreferencesFlashlightStore(SharedPreferencesStore(prefs))
        }
    }
}
