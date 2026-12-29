package com.zenkit.flashlight.domain

import kotlin.math.roundToInt

/**
 * 亮度百分比与硬件档位、屏幕补光亮度的纯逻辑换算。
 * 界面统一使用 0..100 的整数百分比；支持多级调光时映射到 1..maxLevel 的硬件档位，
 * 不支持多级调光时改用屏幕补光并保留百分比。
 */
object BrightnessScale {
    const val MIN_PERCENT = 0
    const val MAX_PERCENT = 100
    const val VOLUME_STEP_PERCENT = 5
    const val SCREEN_FILL_STEP_PERCENT = 5

    fun clampPercent(percent: Int): Int = percent.coerceIn(MIN_PERCENT, MAX_PERCENT)

    /** 把 0..100 的百分比四舍五入映射到 1..maxLevel；maxLevel < 2 时视为单档。 */
    fun hardwareLevelForPercent(percent: Int, maxLevel: Int): Int {
        if (maxLevel < 2) return 1
        val clamped = clampPercent(percent)
        return 1 + ((clamped * (maxLevel - 1) + 50) / 100)
    }

    /** 把 1..maxLevel 的硬件档位映射回最接近的百分比。 */
    fun percentForHardwareLevel(level: Int, maxLevel: Int): Int {
        if (maxLevel < 2) return if (level >= 1) MAX_PERCENT else MIN_PERCENT
        val clamped = level.coerceIn(1, maxLevel)
        return (((clamped - 1) * 100 + (maxLevel - 1) / 2) / (maxLevel - 1))
            .coerceIn(MIN_PERCENT, MAX_PERCENT)
    }

    /** 滑杆松手后的吸附：多级闪光灯吸附到硬件档位对应百分比，屏幕补光按 5% 步进吸附。 */
    fun snapPercent(percent: Int, supportsHardwareLevels: Boolean, maxLevel: Int = 1): Int {
        val clamped = clampPercent(percent)
        return if (supportsHardwareLevels) {
            percentForHardwareLevel(hardwareLevelForPercent(clamped, maxLevel), maxLevel)
        } else {
            (
                ((clamped + SCREEN_FILL_STEP_PERCENT / 2) / SCREEN_FILL_STEP_PERCENT) *
                    SCREEN_FILL_STEP_PERCENT
                ).coerceIn(MIN_PERCENT, MAX_PERCENT)
        }
    }
}

/**
 * 弧形亮度滑杆的几何换算：角度范围以 3 点钟方向为 0°、顺时针增加，
 * 滑杆覆盖顶部弧段 200°..340°（270° 为正上方，对应 50%）。
 */
object BrightnessArc {
    const val START_ANGLE = 200f
    const val SWEEP_ANGLE = 140f
    const val CENTER_ANGLE = START_ANGLE + SWEEP_ANGLE / 2f

    fun angleForPercent(percent: Int): Float {
        val clamped = BrightnessScale.clampPercent(percent)
        return START_ANGLE + SWEEP_ANGLE * (clamped / 100f)
    }

    fun percentForAngle(angleDegrees: Float): Int {
        var angle = angleDegrees % 360f
        if (angle < 0f) angle += 360f
        val endAngle = START_ANGLE + SWEEP_ANGLE
        val clamped = when {
            angle in START_ANGLE..endAngle -> angle
            angularDistance(angle, START_ANGLE) <= angularDistance(angle, endAngle) -> START_ANGLE
            else -> endAngle
        }
        return (((clamped - START_ANGLE) / SWEEP_ANGLE) * 100f).roundToInt()
            .coerceIn(BrightnessScale.MIN_PERCENT, BrightnessScale.MAX_PERCENT)
    }

    /**
     * 由触摸点相对弧心的坐标换算出 0..100 百分比。
     * 默认按圆形弧计算；传入椭圆半轴 [radiusX] / [radiusY] 时按椭圆参数角换算，
     * 与 Canvas 上的椭圆弧线保持一致。
     */
    fun percentForPoint(
        x: Float,
        y: Float,
        centerX: Float,
        centerY: Float,
        radiusX: Float = 1f,
        radiusY: Float = 1f,
    ): Int {
        val rx = if (radiusX > 0f) radiusX else 1f
        val ry = if (radiusY > 0f) radiusY else 1f
        val angle = Math.toDegrees(
            kotlin.math.atan2(((y - centerY) / ry).toDouble(), ((x - centerX) / rx).toDouble()),
        ).toFloat()
        return percentForAngle(angle)
    }

    /** 弧线半径随亮度从近图标的小弧平滑扩展到靠近卡片上方的大弧。 */
    fun radiusFraction(percent: Int): Float {
        val p = BrightnessScale.clampPercent(percent) / 100f
        return 0.36f + 0.64f * p
    }

    /** 弧线扫过的角度随亮度增大：低亮度只显示一小段短弧，高亮度铺开整段。 */
    fun sweepDegrees(percent: Int): Float {
        val p = BrightnessScale.clampPercent(percent) / 100f
        return SWEEP_ANGLE * (0.22f + 0.78f * p)
    }

    /** 弧线粗细随亮度从细线过渡到粗白圆头。 */
    fun strokeFraction(percent: Int): Float {
        val p = BrightnessScale.clampPercent(percent) / 100f
        return 0.38f + 0.62f * p
    }

    private fun angularDistance(a: Float, b: Float): Float {
        val diff = kotlin.math.abs(a - b) % 360f
        return kotlin.math.min(diff, 360f - diff)
    }
}
