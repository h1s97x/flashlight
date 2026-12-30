package com.zenkit.flashlight.domain

/** 快捷亮度档位类型：低 / 中 / 高。 */
enum class BrightnessPresetKind {
    LOW,
    MEDIUM,
    HIGH,
}

/** 一个快捷亮度档位：类型与它对应的硬件档位。 */
data class BrightnessPreset(
    val kind: BrightnessPresetKind,
    val level: Int,
)

/** 快捷档位对应的目标亮度百分比，界面与 ViewModel 统一按百分比提交。 */
data class BrightnessPresetTarget(
    val kind: BrightnessPresetKind,
    val percent: Int,
)

/**
 * 根据硬件的最大亮度档位推导常用快捷档位：
 * - 仅 1 档：只有「高」（即默认亮度）；
 * - 2 档：低（1）与高（2）；
 * - 3 档及以上：低（1）、中（居中档位，保证落在 2..max-1）与高（max）。
 */
object BrightnessPresets {
    fun forMaxLevel(maxLevel: Int): List<BrightnessPreset> {
        val max = maxLevel.coerceAtLeast(1)
        return when {
            max == 1 -> listOf(BrightnessPreset(BrightnessPresetKind.HIGH, 1))
            max == 2 -> listOf(
                BrightnessPreset(BrightnessPresetKind.LOW, 1),
                BrightnessPreset(BrightnessPresetKind.HIGH, 2),
            )
            else -> {
                val mid = ((1 + max) / 2).coerceIn(2, max - 1)
                listOf(
                    BrightnessPreset(BrightnessPresetKind.LOW, 1),
                    BrightnessPreset(BrightnessPresetKind.MEDIUM, mid),
                    BrightnessPreset(BrightnessPresetKind.HIGH, max),
                )
            }
        }
    }

    /** 屏幕补光降级模式的快捷档位：低 25% / 中 50% / 高 100%。 */
    fun screenFillTargets(): List<BrightnessPresetTarget> = listOf(
        BrightnessPresetTarget(BrightnessPresetKind.LOW, 25),
        BrightnessPresetTarget(BrightnessPresetKind.MEDIUM, 50),
        BrightnessPresetTarget(BrightnessPresetKind.HIGH, BrightnessScale.MAX_PERCENT),
    )

    /** 按当前设备能力返回快捷档位目标：多级硬件按档位换算百分比，降级模式使用屏幕补光百分比。 */
    fun targetsFor(supportsBrightness: Boolean, maxLevel: Int): List<BrightnessPresetTarget> =
        if (supportsBrightness) {
            forMaxLevel(maxLevel).map { preset ->
                BrightnessPresetTarget(
                    kind = preset.kind,
                    percent = BrightnessScale.percentForHardwareLevel(preset.level, maxLevel),
                )
            }
        } else {
            screenFillTargets()
        }
}
