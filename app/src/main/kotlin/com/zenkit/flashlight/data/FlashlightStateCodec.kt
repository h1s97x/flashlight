package com.zenkit.flashlight.data

import com.zenkit.flashlight.domain.FlashlightSettings
import com.zenkit.flashlight.domain.SavedTorchState
import com.zenkit.flashlight.domain.SosSpeed
import com.zenkit.flashlight.domain.StrobeMode
import com.zenkit.flashlight.domain.StrobePattern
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

    fun encodeSettings(settings: FlashlightSettings): String {
        val fields = mutableListOf(
            VERSION,
            settings.themeMode.name,
            settings.sosSpeed.name,
            if (settings.autoOffOnExit) "1" else "0",
        )
        // 爆闪 / 信标偏好可选：保持默认值时仍写入旧的 4 字段格式。
        val mode = settings.strobeMode
        val frequency = StrobePattern.snap(settings.strobeFrequencyTenths, mode)
        if (mode != StrobeMode.STROBE || frequency != StrobePattern.STROBE_DEFAULT_TENTHS) {
            fields += mode.name
            fields += frequency.toString()
        }
        return fields.joinToString(FIELD_SEP)
    }

    fun decodeSettings(raw: String?): FlashlightSettings {
        if (raw.isNullOrBlank()) return FlashlightSettings()
        return runCatching {
            val fields = raw.split(FIELD_SEP)
            if (fields.size < 4 || fields[0] != VERSION) return FlashlightSettings()
            var strobeMode = StrobeMode.STROBE
            var strobeFrequency = StrobePattern.STROBE_DEFAULT_TENTHS
            if (fields.size > 4) {
                if (fields.size < 6) return FlashlightSettings()
                val mode = StrobeMode.valueOf(fields[4])
                val frequency = fields[5].toIntOrNull() ?: return FlashlightSettings()
                if (frequency !in StrobePattern.minTenths(mode)..StrobePattern.maxTenths(mode)) {
                    return FlashlightSettings()
                }
                strobeMode = mode
                strobeFrequency = StrobePattern.snap(frequency, mode)
            }
            FlashlightSettings(
                themeMode = ThemeMode.valueOf(fields[1]),
                sosSpeed = SosSpeed.valueOf(fields[2]),
                autoOffOnExit = when (fields[3]) {
                    "1" -> true
                    "0" -> false
                    else -> return FlashlightSettings()
                },
                strobeMode = strobeMode,
                strobeFrequencyTenths = strobeFrequency,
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
        // 屏幕补光百分比与爆闪 / 信标快照均为可选尾字段：仅在需要时追加，保持旧快照兼容。
        val fillPercent = state.screenFillPercent.coerceIn(0, 100)
        val hasFillField = fillPercent != 100
        val strobeActive = state.active && state.strobe && !state.sos
        if (hasTimer) {
            fields += state.timerTotalSeconds.toString()
            fields += state.timerEndsAtMillis.toString()
        } else if (hasFillField || strobeActive) {
            fields += "0"
            fields += "0"
        }
        if (hasFillField) {
            fields += fillPercent.toString()
        } else if (strobeActive) {
            fields += "100"
        }
        if (strobeActive) {
            val mode = state.strobeMode
            fields += "1"
            fields += mode.name
            fields += StrobePattern.snap(state.strobeFrequencyTenths, mode).toString()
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
            var strobe = false
            var strobeMode = StrobeMode.STROBE
            var strobeFrequency = StrobePattern.STROBE_DEFAULT_TENTHS
            if (active && fields.size >= 10 && fields[7] == "1") {
                val parsedMode = runCatching { StrobeMode.valueOf(fields[8]) }.getOrNull()
                val parsedFrequency = fields[9].toIntOrNull()
                if (parsedMode != null &&
                    parsedFrequency != null &&
                    parsedFrequency in StrobePattern.minTenths(parsedMode)..StrobePattern.maxTenths(parsedMode)
                ) {
                    strobe = true
                    strobeMode = parsedMode
                    strobeFrequency = StrobePattern.snap(parsedFrequency, parsedMode)
                }
            }
            val strobeActive = active && strobe
            SavedTorchState(
                active = active,
                // SOS / 爆闪必须依附于照明态，非法组合直接归零；两者互斥，爆闪快照优先。
                sos = active && sos && !strobeActive,
                brightnessLevel = level.coerceAtMost(MAX_SAVED_BRIGHTNESS),
                timerTotalSeconds = timerTotal,
                timerEndsAtMillis = timerEndsAt,
                screenFillPercent = fillPercent,
                strobe = strobeActive,
                strobeMode = if (strobeActive) strobeMode else StrobeMode.STROBE,
                strobeFrequencyTenths = if (strobeActive) {
                    strobeFrequency
                } else {
                    StrobePattern.STROBE_DEFAULT_TENTHS
                },
            )
        }.getOrDefault(SavedTorchState())
    }
}
