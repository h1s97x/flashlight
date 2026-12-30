package com.zenkit.flashlight.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class BrightnessScaleTest {
    @Test
    fun `clamp keeps percent within zero and one hundred`() {
        assertEquals(0, BrightnessScale.clampPercent(-40))
        assertEquals(0, BrightnessScale.clampPercent(0))
        assertEquals(37, BrightnessScale.clampPercent(37))
        assertEquals(100, BrightnessScale.clampPercent(100))
        assertEquals(100, BrightnessScale.clampPercent(140))
    }

    @Test
    fun `hardware levels map through perceptual gamma curve and round trip`() {
        for (maxLevel in listOf(2, 3, 4, 5, 6, 10)) {
            assertEquals(1, BrightnessScale.hardwareLevelForPercent(0, maxLevel))
            assertEquals(maxLevel, BrightnessScale.hardwareLevelForPercent(100, maxLevel))
            for (level in 1..maxLevel) {
                val percent = BrightnessScale.percentForHardwareLevel(level, maxLevel)
                assertEquals(level, BrightnessScale.hardwareLevelForPercent(percent, maxLevel), "max=$maxLevel level=$level")
            }
        }
        // 5 档硬件按 gamma 2.2 映射：0/53/73/88/100 对应 1..5 档。
        assertEquals(listOf(0, 53, 73, 88, 100), (1..5).map { BrightnessScale.percentForHardwareLevel(it, 5) })
        assertEquals(listOf(1, 1, 2, 3, 5), listOf(0, 25, 50, 75, 100).map { BrightnessScale.hardwareLevelForPercent(it, 5) })
        assertEquals(listOf(2, 5, 5), listOf(30, 99, 200).map { BrightnessScale.hardwareLevelForPercent(it, 5) })
        // 2 档硬件在 50% 中点距离相等时偏向较高档位。
        assertEquals(listOf(0, 100), (1..2).map { BrightnessScale.percentForHardwareLevel(it, 2) })
        assertEquals(2, BrightnessScale.hardwareLevelForPercent(50, 2))
        assertEquals(listOf(0, 73, 100), (1..3).map { BrightnessScale.percentForHardwareLevel(it, 3) })
        // 超过最大档位或小于 1 的输入会被钳制。
        assertEquals(1, BrightnessScale.hardwareLevelForPercent(-10, 5))
        assertEquals(5, BrightnessScale.hardwareLevelForPercent(200, 5))
        assertEquals(0, BrightnessScale.percentForHardwareLevel(0, 5))
        assertEquals(100, BrightnessScale.percentForHardwareLevel(99, 5))
        assertEquals(2.2, BrightnessScale.PERCEPTUAL_GAMMA)
    }

    @Test
    fun `single level hardware treats percent as clamped`() {
        assertEquals(1, BrightnessScale.hardwareLevelForPercent(50, 1))
        assertEquals(100, BrightnessScale.percentForHardwareLevel(1, 1))
        assertEquals(100, BrightnessScale.percentForHardwareLevel(5, 1))
        assertEquals(0, BrightnessScale.percentForHardwareLevel(0, 1))
    }

    @Test
    fun `snap uses hardware levels when supported and five percent steps in fallback`() {
        assertEquals(0, BrightnessScale.snapPercent(12, supportsHardwareLevels = true, maxLevel = 5))
        assertEquals(0, BrightnessScale.snapPercent(13, supportsHardwareLevels = true, maxLevel = 5))
        assertEquals(53, BrightnessScale.snapPercent(37, supportsHardwareLevels = true, maxLevel = 5))
        assertEquals(53, BrightnessScale.snapPercent(38, supportsHardwareLevels = true, maxLevel = 5))
        assertEquals(73, BrightnessScale.snapPercent(63, supportsHardwareLevels = true, maxLevel = 5))
        assertEquals(73, BrightnessScale.snapPercent(64, supportsHardwareLevels = true, maxLevel = 5))
        assertEquals(88, BrightnessScale.snapPercent(81, supportsHardwareLevels = true, maxLevel = 5))
        assertEquals(100, BrightnessScale.snapPercent(94, supportsHardwareLevels = true, maxLevel = 5))
        assertEquals(100, BrightnessScale.snapPercent(101, supportsHardwareLevels = true, maxLevel = 5))
        assertEquals(0, BrightnessScale.snapPercent(49, supportsHardwareLevels = true, maxLevel = 2))
        assertEquals(100, BrightnessScale.snapPercent(50, supportsHardwareLevels = true, maxLevel = 2))

        assertEquals(0, BrightnessScale.snapPercent(2, supportsHardwareLevels = false))
        assertEquals(5, BrightnessScale.snapPercent(3, supportsHardwareLevels = false))
        assertEquals(10, BrightnessScale.snapPercent(12, supportsHardwareLevels = false))
        assertEquals(15, BrightnessScale.snapPercent(13, supportsHardwareLevels = false))
        assertEquals(100, BrightnessScale.snapPercent(98, supportsHardwareLevels = false))
        assertEquals(100, BrightnessScale.snapPercent(130, supportsHardwareLevels = false))
        assertEquals(0, BrightnessScale.snapPercent(-30, supportsHardwareLevels = false))
        assertEquals(5, BrightnessScale.VOLUME_STEP_PERCENT)
        assertEquals(5, BrightnessScale.SCREEN_FILL_STEP_PERCENT)
    }
}
