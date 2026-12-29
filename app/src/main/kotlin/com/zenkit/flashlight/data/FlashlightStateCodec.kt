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
    private const val MAX_TIMER_SECONDS = 30 * 60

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

    fun encodeTorchState(state: SavedTorchState): String {
        val fields = mutableListOf(
            VERSION,
            if (state.active) "1" else "0",
            if (state.sos) "1" else "0",
            state.brightnessLevel.coerceIn(1, MAX_SAVED_BRIGHTNESS).toString(),
        )
        // 定时字段可选：未启用时保持旧的 4 字段格式，方便旧版本读取。
        val hasTimer = state.active &&
            state.timerTotalSeconds in 1..MAX_TIMER_SECONDS &&
            state.timerEndsAtMillis > 0L
        if (hasTimer) {
            fields += state.timerTotalSeconds.toString()
            fields += state.timerEndsAtMillis.toString()
        }
        // 屏幕补光百分比可选：仅在非默认值（100）时追加为第 7 字段，保持旧快照兼容。
        val fillPercent = state.screenFillPercent.coerceIn(0, 100)
        if (fillPercent != 100) {
            if (!hasTimer) {
                fields += "0"
                fields += "0"
            }
            fields += fillPercent.toString()
        }
        return fields.joinToString(FIELD_SEP)
    }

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
            var timerTotal = 0
            var timerEndsAt = 0L
            var fillPercent = 100
            if (active && fields.size >= 6) {
                val total = fields[4].toIntOrNull()
                val endsAt = fields[5].toLongOrNull()
                if (total != null && endsAt != null && total in 1..MAX_TIMER_SECONDS && endsAt > 0L) {
                    timerTotal = total
                    timerEndsAt = endsAt
                }
            }
            if (fields.size >= 7) {
                val parsedFill = fields[6].toIntOrNull()
                if (parsedFill != null && parsedFill in 0..100) {
                    fillPercent = parsedFill
                }
            }
            SavedTorchState(
                active = active,
                // SOS 必须依附于照明态，非法组合直接归零。
                sos = active && sos,
                brightnessLevel = level.coerceAtMost(MAX_SAVED_BRIGHTNESS),
                timerTotalSeconds = timerTotal,
                timerEndsAtMillis = timerEndsAt,
                screenFillPercent = fillPercent,
            )
        }.getOrDefault(SavedTorchState())
    }
}
