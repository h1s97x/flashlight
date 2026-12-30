package com.zenkit.flashlight.domain

import java.util.Locale
import kotlin.math.roundToInt

/** 闪烁模式：高频爆闪用于警示，低频信标用于远距离提示位置。 */
enum class StrobeMode {
    STROBE,
    BEACON,
}

/** 闪烁节奏中的单步：亮 / 灭以及应保持的毫秒数。 */
data class StrobeStep(
    val lit: Boolean,
    val durationMs: Long,
)

/**
 * 爆闪 / 信标的纯节奏逻辑。
 * 频率以 0.1Hz 为单位存储（十进赫兹），避免浮点误差：
 * 爆闪 1.0–10.0Hz（步进 1.0Hz、占空比 25%），信标 0.5–2.0Hz（步进 0.5Hz、占空比 70%）。
 */
object StrobePattern {
    const val STROBE_MIN_TENTHS = 10
    const val STROBE_MAX_TENTHS = 100
    const val STROBE_STEP_TENTHS = 10
    const val STROBE_DEFAULT_TENTHS = 50
    const val BEACON_MIN_TENTHS = 5
    const val BEACON_MAX_TENTHS = 20
    const val BEACON_STEP_TENTHS = 5
    const val BEACON_DEFAULT_TENTHS = 10
    const val STROBE_DUTY_PERCENT = 25
    const val BEACON_DUTY_PERCENT = 70

    fun minTenths(mode: StrobeMode): Int = when (mode) {
        StrobeMode.STROBE -> STROBE_MIN_TENTHS
        StrobeMode.BEACON -> BEACON_MIN_TENTHS
    }

    fun maxTenths(mode: StrobeMode): Int = when (mode) {
        StrobeMode.STROBE -> STROBE_MAX_TENTHS
        StrobeMode.BEACON -> BEACON_MAX_TENTHS
    }

    fun stepTenths(mode: StrobeMode): Int = when (mode) {
        StrobeMode.STROBE -> STROBE_STEP_TENTHS
        StrobeMode.BEACON -> BEACON_STEP_TENTHS
    }

    fun defaultTenths(mode: StrobeMode): Int = when (mode) {
        StrobeMode.STROBE -> STROBE_DEFAULT_TENTHS
        StrobeMode.BEACON -> BEACON_DEFAULT_TENTHS
    }

    fun dutyPercent(mode: StrobeMode): Int = when (mode) {
        StrobeMode.STROBE -> STROBE_DUTY_PERCENT
        StrobeMode.BEACON -> BEACON_DUTY_PERCENT
    }

    /** 钳制到当前模式的合法频率范围；不做步进对齐。 */
    fun clamp(tenths: Int, mode: StrobeMode): Int = tenths.coerceIn(minTenths(mode), maxTenths(mode))

    /** 先钳制再吸附到当前模式的最近步进档位。 */
    fun snap(tenths: Int, mode: StrobeMode): Int {
        val clamped = clamp(tenths, mode)
        val min = minTenths(mode)
        val step = stepTenths(mode)
        val snapped = min + ((clamped - min + step / 2) / step) * step
        return clampedToRange(snapped, mode)
    }

    /** 按步进档位增减频率并钳制在合法范围内。 */
    fun adjust(currentTenths: Int, mode: StrobeMode, deltaSteps: Int): Int {
        val base = snap(currentTenths, mode)
        return clampedToRange(base + deltaSteps * stepTenths(mode), mode)
    }

    /** 一个完整周期的毫秒数（整数截断，最低 1ms）。 */
    fun periodMs(tenths: Int): Long = (10_000L / tenths.coerceAtLeast(1)).coerceAtLeast(1L)

    fun onDurationMs(mode: StrobeMode, tenths: Int): Long {
        val period = periodMs(clamp(tenths, mode))
        val on = (period * dutyPercent(mode) / 100.0).roundToInt().toLong()
        return on.coerceIn(1L, (period - 1L).coerceAtLeast(1L))
    }

    fun offDurationMs(mode: StrobeMode, tenths: Int): Long {
        val period = periodMs(clamp(tenths, mode))
        val on = onDurationMs(mode, tenths)
        return (period - on).coerceAtLeast(1L)
    }

    /** 返回一个周期内的两步：先点亮占空步，再熄灭剩余时长。 */
    fun steps(mode: StrobeMode, tenths: Int): List<StrobeStep> {
        val clamped = clamp(tenths, mode)
        return listOf(
            StrobeStep(lit = true, durationMs = onDurationMs(mode, clamped)),
            StrobeStep(lit = false, durationMs = offDurationMs(mode, clamped)),
        )
    }

    /** 频率展示文本：保留一位小数，例如 0.5 Hz / 5.0 Hz。 */
    fun formatHz(tenths: Int): String = String.format(Locale.ROOT, "%.1f Hz", tenths / 10f)

    private fun clampedToRange(value: Int, mode: StrobeMode): Int =
        value.coerceIn(minTenths(mode), maxTenths(mode))
}

/**
 * 闪烁调度的截止时间计算：优先保持上一次的节拍相位；
 * 主线程被挂起导致错过多个节拍时直接跳到下一个未来节拍，不补发积压的闪次。
 */
object StrobeClock {
    fun nextDeadline(previousDeadlineMs: Long, nowMs: Long, durationMs: Long): Long {
        val duration = durationMs.coerceAtLeast(1L)
        val base = if (previousDeadlineMs <= 0L) nowMs else previousDeadlineMs + duration
        if (base > nowMs) return base
        val missedPeriods = (nowMs - base) / duration + 1
        return base + missedPeriods * duration
    }
}
