package com.zenkit.flashlight.domain

/** 当前实际使用的照明来源：摄像头闪光灯或屏幕补光。 */
enum class LightSource {
    FLASH,
    SCREEN,
}

/**
 * 屏幕补光颜色预设。[baseArgb] 是低亮度色调，[highlightArgb] 是高亮度色调，
 * [contentArgb] 是补光面上文字与图标的推荐前景色；均为 ARGB 整数。
 */
enum class ScreenLightPreset(
    val baseArgb: Int,
    val highlightArgb: Int,
    val contentArgb: Int,
) {
    WHITE(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFF1E1A15.toInt()),
    WARM(0xFFFFC98A.toInt(), 0xFFFFF4E2.toInt(), 0xFF1E1A15.toInt()),
    COOL(0xFFB9DCFF.toInt(), 0xFFEFF7FF.toInt(), 0xFF14202B.toInt()),
    RED(0xFFFF453A.toInt(), 0xFFFFB4AD.toInt(), 0xFFFFFFFF.toInt()),
    GREEN(0xFF34C759.toInt(), 0xFFB8F5C4.toInt(), 0xFF0F2415.toInt()),
    BLUE(0xFF3B82F6.toInt(), 0xFFBFD7FF.toInt(), 0xFFFFFFFF.toInt()),
    AMBER(0xFFFFA726.toInt(), 0xFFFFE0A8.toInt(), 0xFF2A1800.toInt()),
    ;

    /** 按 0..100 补光百分比在低亮底色与高亮色调之间线性插值。 */
    fun fillArgb(percent: Int): Int =
        blendArgb(baseArgb, highlightArgb, BrightnessScale.clampPercent(percent) / 100f)

    companion object {
        /** 解析持久化枚举名，未知或损坏值返回 null（由调用方回退默认值）。 */
        fun fromName(raw: String): ScreenLightPreset? = entries.firstOrNull { it.name == raw }
    }
}

/** 纯整数 ARGB 线性插值，避免领域层依赖 Android / Compose 颜色类型。 */
fun blendArgb(from: Int, to: Int, fraction: Float): Int {
    val f = fraction.coerceIn(0f, 1f)
    fun channel(shift: Int): Int {
        val start = (from ushr shift) and 0xFF
        val end = (to ushr shift) and 0xFF
        return (start + (end - start) * f + 0.5f).toInt().coerceIn(0, 255)
    }
    return (0xFF shl 24) or
        (channel(16) shl 16) or
        (channel(8) shl 8) or
        channel(0)
}
