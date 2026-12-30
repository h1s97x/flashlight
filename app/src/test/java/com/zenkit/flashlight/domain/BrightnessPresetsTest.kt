package com.zenkit.flashlight.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BrightnessPresetsTest {
    @Test
    fun `single level device only offers high`() {
        val presets = BrightnessPresets.forMaxLevel(1)
        assertEquals(
            listOf(BrightnessPreset(BrightnessPresetKind.HIGH, 1)),
            presets,
        )
        assertEquals(1, BrightnessPresets.forMaxLevel(0).single().level)
        assertEquals(1, BrightnessPresets.forMaxLevel(-3).single().level)
    }

    @Test
    fun `two level device offers low and high`() {
        val presets = BrightnessPresets.forMaxLevel(2)
        assertEquals(
            listOf(
                BrightnessPreset(BrightnessPresetKind.LOW, 1),
                BrightnessPreset(BrightnessPresetKind.HIGH, 2),
            ),
            presets,
        )
    }

    @Test
    fun `three or more levels offer low medium high inside range`() {
        val cases = mapOf(
            3 to listOf(1, 2, 3),
            4 to listOf(1, 2, 4),
            5 to listOf(1, 3, 5),
            6 to listOf(1, 3, 6),
            10 to listOf(1, 5, 10),
        )
        cases.forEach { (maxLevel, expectedLevels) ->
            val presets = BrightnessPresets.forMaxLevel(maxLevel)
            assertEquals(
                listOf(BrightnessPresetKind.LOW, BrightnessPresetKind.MEDIUM, BrightnessPresetKind.HIGH),
                presets.map { it.kind },
                "max=$maxLevel kinds",
            )
            assertEquals(expectedLevels, presets.map { it.level }, "max=$maxLevel levels")
            assertEquals(1, presets.first().level)
            assertEquals(maxLevel, presets.last().level)
            assertTrue(presets.all { it.level in 1..maxLevel }, "max=$maxLevel levels must stay in range")
            assertTrue(presets.zipWithNext().all { (a, b) -> a.level < b.level }, "max=$maxLevel strictly ascending")
        }
    }

    @Test
    fun `preset targets map hardware levels to percent and screen fill to fixed steps`() {
        assertEquals(
            listOf(
                BrightnessPresetTarget(BrightnessPresetKind.LOW, 0),
                BrightnessPresetTarget(BrightnessPresetKind.MEDIUM, 73),
                BrightnessPresetTarget(BrightnessPresetKind.HIGH, 100),
            ),
            BrightnessPresets.targetsFor(supportsBrightness = true, maxLevel = 5),
        )
        assertEquals(
            listOf(
                BrightnessPresetTarget(BrightnessPresetKind.LOW, 0),
                BrightnessPresetTarget(BrightnessPresetKind.HIGH, 100),
            ),
            BrightnessPresets.targetsFor(supportsBrightness = true, maxLevel = 2),
        )
        assertEquals(
            listOf(
                BrightnessPresetTarget(BrightnessPresetKind.LOW, 25),
                BrightnessPresetTarget(BrightnessPresetKind.MEDIUM, 50),
                BrightnessPresetTarget(BrightnessPresetKind.HIGH, 100),
            ),
            BrightnessPresets.targetsFor(supportsBrightness = false, maxLevel = 5),
        )
    }
}
