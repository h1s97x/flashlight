package com.zenkit.flashlight.data

import com.zenkit.flashlight.domain.FlashlightSettings
import com.zenkit.flashlight.domain.SavedTorchState
import com.zenkit.flashlight.domain.SosSpeed
import com.zenkit.flashlight.domain.ThemeMode

/**
 * 设置与运行态快照的纯 Kotlin 编解码。
 * 格式：单行记录，字段用 '|' 分隔，首字段为版本号；未知版本或损坏数据回退默认值。
 */
object FlashlightStateCodec {
    private const val FIELD_SEP = "|"
    private const val VERSION = "1"
    private const val MAX_SAVED_BRIGHTNESS = 1_000

    fun encodeSettings(settings: FlashlightSettings): String = listOf(
        VERSION,
        settings.themeMode.name,
        settings.sosSpeed.name,
        if (settings.autoOffOnExit) "1" else "0",
    ).joinToString(FIELD_SEP)

    fun decodeSettings(raw: String?): FlashlightSettings {
        if (raw.isNullOrBlank()) return FlashlightSettings()
        return runCatching {
            val fields = raw.split(FIELD_SEP)
            if (fields.size < 4 || fields[0] != VERSION) return FlashlightSettings()
            FlashlightSettings(
                themeMode = ThemeMode.valueOf(fields[1]),
                sosSpeed = SosSpeed.valueOf(fields[2]),
                autoOffOnExit = when (fields[3]) {
                    "1" -> true
                    "0" -> false
                    else -> return FlashlightSettings()
                },
            )
        }.getOrDefault(FlashlightSettings())
    }

    fun encodeTorchState(state: SavedTorchState): String = listOf(
        VERSION,
        if (state.active) "1" else "0",
        if (state.sos) "1" else "0",
        state.brightnessLevel.coerceIn(1, MAX_SAVED_BRIGHTNESS).toString(),
    ).joinToString(FIELD_SEP)

    fun decodeTorchState(raw: String?): SavedTorchState {
        if (raw.isNullOrBlank()) return SavedTorchState()
        return runCatching {
            val fields = raw.split(FIELD_SEP)
            if (fields.size < 4 || fields[0] != VERSION) return SavedTorchState()
            val active = when (fields[1]) {
                "1" -> true
                "0" -> false
                else -> return SavedTorchState()
            }
            val sos = when (fields[2]) {
                "1" -> true
                "0" -> false
                else -> return SavedTorchState()
            }
            val level = fields[3].toIntOrNull()?.takeIf { it >= 1 } ?: return SavedTorchState()
            SavedTorchState(
                active = active,
                // SOS 必须依附于照明态，非法组合直接归零。
                sos = active && sos,
                brightnessLevel = level.coerceAtMost(MAX_SAVED_BRIGHTNESS),
            )
        }.getOrDefault(SavedTorchState())
    }
}
