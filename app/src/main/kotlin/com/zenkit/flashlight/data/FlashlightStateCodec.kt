package com.zenkit.flashlight.data

import com.zenkit.flashlight.domain.FlashlightSettings
import com.zenkit.flashlight.domain.SavedTorchState
import com.zenkit.flashlight.domain.ScreenLightPreset
import com.zenkit.flashlight.domain.SosSpeed
import com.zenkit.flashlight.domain.StrobeMode
import com.zenkit.flashlight.domain.StrobePattern
import com.zenkit.flashlight.domain.ThemeMode

/**
 * 设置与运行态快照的纯 Kotlin 编解码。
 * 格式：单行记录，字段用 '|' 分隔，首字段为版本号；设置写入 v3（新增常亮通知开关），
 * 运行态快照仍为 v2；仍可读取 v1 / v2 旧记录。未知版本或损坏数据回退默认值。
 */
object FlashlightStateCodec {
    private const val FIELD_SEP = "|"
    private const val VERSION_V1 = "1"
    private const val VERSION_V2 = "2"
    private const val VERSION_SETTINGS = "3"
    private const val VERSION_TORCH = "2"
    private const val MAX_SAVED_BRIGHTNESS = 1_000
    private const val MAX_TIMER_SECONDS = 30 * 60

    fun encodeSettings(settings: FlashlightSettings): String {
        val mode = settings.strobeMode
        val frequency = StrobePattern.snap(settings.strobeFrequencyTenths, mode)
        return listOf(
            VERSION_SETTINGS,
            settings.themeMode.name,
            settings.sosSpeed.name,
            if (settings.autoOffOnExit) "1" else "0",
            mode.name,
            frequency.toString(),
            if (settings.screenFillEnabled) "1" else "0",
            settings.screenLightPreset.name,
            if (settings.steadyNotification) "1" else "0",
        ).joinToString(FIELD_SEP)
    }

    fun decodeSettings(raw: String?): FlashlightSettings {
        if (raw.isNullOrBlank()) return FlashlightSettings()
        return runCatching {
            val fields = raw.split(FIELD_SEP)
            when (fields.firstOrNull()) {
                VERSION_V1 -> decodeSettingsV1(fields)
                VERSION_V2 -> decodeSettingsV2(fields)
                VERSION_SETTINGS -> decodeSettingsV3(fields)
                else -> FlashlightSettings()
            }
        }.getOrDefault(FlashlightSettings())
    }

    private fun decodeSettingsV1(fields: List<String>): FlashlightSettings {
        if (fields.size < 4) return FlashlightSettings()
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
        return buildSettings(
            fields = fields,
            strobeMode = strobeMode,
            strobeFrequency = strobeFrequency,
            screenFillEnabled = false,
            screenLightPreset = ScreenLightPreset.WARM,
            steadyNotification = false,
        ) ?: FlashlightSettings()
    }

    private fun decodeSettingsV2(fields: List<String>): FlashlightSettings {
        if (fields.size != 8) return FlashlightSettings()
        return parseSettingsV2Fields(fields) ?: FlashlightSettings()
    }

    private fun decodeSettingsV3(fields: List<String>): FlashlightSettings {
        if (fields.size != 9) return FlashlightSettings()
        val base = parseSettingsV2Fields(fields) ?: return FlashlightSettings()
        val steadyNotification = parseFlag(fields[8]) ?: return FlashlightSettings()
        return base.copy(steadyNotification = steadyNotification)
    }

    /** 解析 v2 与 v3 共有的前 8 个字段；任何字段非法返回 null 由调用方回退默认设置。 */
    private fun parseSettingsV2Fields(fields: List<String>): FlashlightSettings? {
        val mode = runCatching { StrobeMode.valueOf(fields[4]) }.getOrNull() ?: return null
        val frequency = fields[5].toIntOrNull() ?: return null
        if (frequency !in StrobePattern.minTenths(mode)..StrobePattern.maxTenths(mode)) {
            return null
        }
        val screenFillEnabled = when (fields[6]) {
            "1" -> true
            "0" -> false
            else -> return null
        }
        val preset = ScreenLightPreset.fromName(fields[7]) ?: return null
        return buildSettings(
            fields = fields,
            strobeMode = mode,
            strobeFrequency = StrobePattern.snap(frequency, mode),
            screenFillEnabled = screenFillEnabled,
            screenLightPreset = preset,
            steadyNotification = false,
        )
    }

    private fun buildSettings(
        fields: List<String>,
        strobeMode: StrobeMode,
        strobeFrequency: Int,
        screenFillEnabled: Boolean,
        screenLightPreset: ScreenLightPreset,
        steadyNotification: Boolean,
    ): FlashlightSettings? = runCatching {
        FlashlightSettings(
            themeMode = ThemeMode.valueOf(fields[1]),
            sosSpeed = SosSpeed.valueOf(fields[2]),
            autoOffOnExit = when (fields[3]) {
                "1" -> true
                "0" -> false
                else -> return null
            },
            strobeMode = strobeMode,
            strobeFrequencyTenths = strobeFrequency,
            screenFillEnabled = screenFillEnabled,
            screenLightPreset = screenLightPreset,
            steadyNotification = steadyNotification,
        )
    }.getOrNull()

    fun encodeTorchState(state: SavedTorchState): String {
        val level = state.brightnessLevel.coerceIn(1, MAX_SAVED_BRIGHTNESS)
        val hasTimer = state.active &&
            state.timerTotalSeconds in 1..MAX_TIMER_SECONDS &&
            state.timerEndsAtMillis > 0L
        val fillPercent = state.screenFillPercent.coerceIn(0, 100)
        val strobeActive = state.active && state.strobe && !state.sos
        val mode = state.strobeMode
        val frequency = StrobePattern.snap(state.strobeFrequencyTenths, mode)
        val screenFill = state.active && state.screenFill
        return listOf(
            VERSION_TORCH,
            if (state.active) "1" else "0",
            if (state.sos) "1" else "0",
            level.toString(),
            if (hasTimer) state.timerTotalSeconds.toString() else "0",
            if (hasTimer) state.timerEndsAtMillis.toString() else "0",
            fillPercent.toString(),
            if (strobeActive) "1" else "0",
            if (strobeActive) mode.name else StrobeMode.STROBE.name,
            if (strobeActive) frequency.toString() else StrobePattern.STROBE_DEFAULT_TENTHS.toString(),
            if (screenFill) "1" else "0",
        ).joinToString(FIELD_SEP)
    }

    fun decodeTorchState(raw: String?): SavedTorchState {
        if (raw.isNullOrBlank()) return SavedTorchState()
        return runCatching {
            val fields = raw.split(FIELD_SEP)
            when (fields.firstOrNull()) {
                VERSION_V1 -> decodeTorchStateV1(fields)
                VERSION_TORCH -> decodeTorchStateV2(fields)
                else -> SavedTorchState()
            }
        }.getOrDefault(SavedTorchState())
    }

    private fun decodeTorchStateV1(fields: List<String>): SavedTorchState {
        if (fields.size < 4) return SavedTorchState()
        val active = parseFlag(fields[1]) ?: return SavedTorchState()
        val sos = parseFlag(fields[2]) ?: return SavedTorchState()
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
        return buildTorchState(
            active = active,
            sos = sos,
            level = level,
            timerTotal = timerTotal,
            timerEndsAt = timerEndsAt,
            fillPercent = fillPercent,
            strobe = strobe,
            strobeMode = strobeMode,
            strobeFrequency = strobeFrequency,
            screenFill = false,
        )
    }

    private fun decodeTorchStateV2(fields: List<String>): SavedTorchState {
        if (fields.size != 11) return SavedTorchState()
        val active = parseFlag(fields[1]) ?: return SavedTorchState()
        val sos = parseFlag(fields[2]) ?: return SavedTorchState()
        val level = fields[3].toIntOrNull()?.takeIf { it >= 1 } ?: return SavedTorchState()
        var timerTotal = 0
        var timerEndsAt = 0L
        if (active) {
            val total = fields[4].toIntOrNull()
            val endsAt = fields[5].toLongOrNull()
            if (total != null && endsAt != null && total in 1..MAX_TIMER_SECONDS && endsAt > 0L) {
                timerTotal = total
                timerEndsAt = endsAt
            }
        }
        val parsedFill = fields[6].toIntOrNull()
        val fillPercent = if (parsedFill != null && parsedFill in 0..100) parsedFill else 100
        var strobe = false
        var strobeMode = StrobeMode.STROBE
        var strobeFrequency = StrobePattern.STROBE_DEFAULT_TENTHS
        if (active && fields[7] == "1") {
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
        val screenFill = active && fields[10] == "1"
        return buildTorchState(
            active = active,
            sos = sos,
            level = level,
            timerTotal = timerTotal,
            timerEndsAt = timerEndsAt,
            fillPercent = fillPercent,
            strobe = strobe,
            strobeMode = strobeMode,
            strobeFrequency = strobeFrequency,
            screenFill = screenFill,
        )
    }

    private fun parseFlag(raw: String): Boolean? = when (raw) {
        "1" -> true
        "0" -> false
        else -> null
    }

    private fun buildTorchState(
        active: Boolean,
        sos: Boolean,
        level: Int,
        timerTotal: Int,
        timerEndsAt: Long,
        fillPercent: Int,
        strobe: Boolean,
        strobeMode: StrobeMode,
        strobeFrequency: Int,
        screenFill: Boolean,
    ): SavedTorchState {
        val strobeActive = active && strobe
        return SavedTorchState(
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
            screenFill = active && screenFill,
        )
    }
}
