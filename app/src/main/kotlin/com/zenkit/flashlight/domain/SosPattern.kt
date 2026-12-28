package com.zenkit.flashlight.domain

/** SOS 闪烁速度：单位摩尔斯时长（点 = 1 单位，划 = 3 单位）。 */
enum class SosSpeed(val unitMs: Long) {
    SLOW(280L),
    STANDARD(200L),
    FAST(130L),
}

/** 单步闪烁动作：保持 [lit] 状态 [durationMs] 毫秒。 */
data class SosStep(
    val lit: Boolean,
    val durationMs: Long,
)

/**
 * 国际摩尔斯码 SOS（··· --- ···）节奏。
 * 每个点 / 划后跟静默间隔；字母间静默 3 单位，整组结束静默 7 单位。
 */
object SosPattern {
    const val STEPS_PER_CYCLE = 18
    const val TOTAL_UNITS = 34

    private val UNITS: List<Pair<Boolean, Int>> = listOf(
        // S: · · ·
        true to 1, false to 1, true to 1, false to 1, true to 1, false to 3,
        // O: — — —
        true to 3, false to 1, true to 3, false to 1, true to 3, false to 3,
        // S: · · ·
        true to 1, false to 1, true to 1, false to 1, true to 1, false to 7,
    )

    fun steps(speed: SosSpeed): List<SosStep> = UNITS.map { (lit, units) ->
        SosStep(lit = lit, durationMs = units * speed.unitMs)
    }

    fun cycleDurationMs(speed: SosSpeed): Long = TOTAL_UNITS * speed.unitMs
}
