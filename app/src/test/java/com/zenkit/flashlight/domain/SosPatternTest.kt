package com.zenkit.flashlight.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SosPatternTest {
    @Test
    fun `standard pattern matches international morse SOS timing`() {
        val steps = SosPattern.steps(SosSpeed.STANDARD)

        assertEquals(SosPattern.STEPS_PER_CYCLE, steps.size)
        assertEquals(9, steps.count { it.lit })
        assertEquals(9, steps.count { !it.lit })
        assertTrue(steps.first().lit)
        assertTrue(!steps.last().lit)
        assertTrue(steps.zipWithNext().all { (a, b) -> a.lit != b.lit })

        val litUnits = steps.filter { it.lit }.map { it.durationMs / SosSpeed.STANDARD.unitMs }
        val offUnits = steps.filter { !it.lit }.map { it.durationMs / SosSpeed.STANDARD.unitMs }
        assertEquals(listOf(1L, 1L, 1L, 3L, 3L, 3L, 1L, 1L, 1L), litUnits)
        assertEquals(listOf(1L, 1L, 3L, 1L, 1L, 3L, 1L, 1L, 7L), offUnits)
    }

    @Test
    fun `standard cycle lasts 34 units of 200ms`() {
        assertEquals(6_800L, SosPattern.cycleDurationMs(SosSpeed.STANDARD))
        assertEquals(6_800L, SosPattern.steps(SosSpeed.STANDARD).sumOf { it.durationMs })
        assertEquals(34, SosPattern.TOTAL_UNITS)
    }

    @Test
    fun `speed presets scale all step durations`() {
        val slow = SosPattern.steps(SosSpeed.SLOW)
        val standard = SosPattern.steps(SosSpeed.STANDARD)
        val fast = SosPattern.steps(SosSpeed.FAST)

        assertEquals(
            listOf(9_520L, 6_800L, 4_420L),
            listOf(
                SosPattern.cycleDurationMs(SosSpeed.SLOW),
                SosPattern.cycleDurationMs(SosSpeed.STANDARD),
                SosPattern.cycleDurationMs(SosSpeed.FAST),
            ),
        )
        assertEquals(280L, slow.first().durationMs)
        assertEquals(200L, standard.first().durationMs)
        assertEquals(130L, fast.first().durationMs)
        assertTrue(slow.sumOf { it.durationMs } > standard.sumOf { it.durationMs })
        assertTrue(standard.sumOf { it.durationMs } > fast.sumOf { it.durationMs })
    }

    @Test
    fun `default settings are system theme standard sos and keep on exit`() {
        val settings = FlashlightSettings()
        assertEquals(ThemeMode.SYSTEM, settings.themeMode)
        assertEquals(SosSpeed.STANDARD, settings.sosSpeed)
        assertEquals(false, settings.autoOffOnExit)

        val saved = SavedTorchState()
        assertEquals(false, saved.active)
        assertEquals(false, saved.sos)
        assertEquals(1, saved.brightnessLevel)
    }
}
