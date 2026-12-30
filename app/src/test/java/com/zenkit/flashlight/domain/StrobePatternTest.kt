package com.zenkit.flashlight.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StrobePatternTest {
    @Test
    fun `mode ranges defaults and duty match spec`() {
        assertEquals(10, StrobePattern.minTenths(StrobeMode.STROBE))
        assertEquals(100, StrobePattern.maxTenths(StrobeMode.STROBE))
        assertEquals(10, StrobePattern.stepTenths(StrobeMode.STROBE))
        assertEquals(50, StrobePattern.defaultTenths(StrobeMode.STROBE))
        assertEquals(25, StrobePattern.dutyPercent(StrobeMode.STROBE))

        assertEquals(5, StrobePattern.minTenths(StrobeMode.BEACON))
        assertEquals(20, StrobePattern.maxTenths(StrobeMode.BEACON))
        assertEquals(5, StrobePattern.stepTenths(StrobeMode.BEACON))
        assertEquals(10, StrobePattern.defaultTenths(StrobeMode.BEACON))
        assertEquals(70, StrobePattern.dutyPercent(StrobeMode.BEACON))
    }

    @Test
    fun `clamp snaps and adjusts within each mode range`() {
        assertEquals(10, StrobePattern.clamp(1, StrobeMode.STROBE))
        assertEquals(100, StrobePattern.clamp(999, StrobeMode.STROBE))
        assertEquals(15, StrobePattern.clamp(15, StrobeMode.STROBE))

        assertEquals(10, StrobePattern.snap(14, StrobeMode.STROBE))
        assertEquals(20, StrobePattern.snap(15, StrobeMode.STROBE))
        assertEquals(50, StrobePattern.snap(50, StrobeMode.STROBE))
        assertEquals(100, StrobePattern.snap(100, StrobeMode.STROBE))

        assertEquals(5, StrobePattern.snap(1, StrobeMode.BEACON))
        assertEquals(20, StrobePattern.snap(50, StrobeMode.BEACON))
        assertEquals(15, StrobePattern.snap(15, StrobeMode.BEACON))
        assertEquals(20, StrobePattern.snap(18, StrobeMode.BEACON))

        assertEquals(60, StrobePattern.adjust(50, StrobeMode.STROBE, 1))
        assertEquals(40, StrobePattern.adjust(50, StrobeMode.STROBE, -1))
        assertEquals(100, StrobePattern.adjust(100, StrobeMode.STROBE, 5))
        assertEquals(10, StrobePattern.adjust(10, StrobeMode.STROBE, -5))
        assertEquals(15, StrobePattern.adjust(10, StrobeMode.BEACON, 1))
        assertEquals(20, StrobePattern.adjust(20, StrobeMode.BEACON, 1))
        assertEquals(5, StrobePattern.adjust(5, StrobeMode.BEACON, -1))
    }

    @Test
    fun `durations follow frequency and duty`() {
        assertEquals(200L, StrobePattern.periodMs(50))
        assertEquals(50L, StrobePattern.onDurationMs(StrobeMode.STROBE, 50))
        assertEquals(150L, StrobePattern.offDurationMs(StrobeMode.STROBE, 50))

        assertEquals(1000L, StrobePattern.periodMs(10))
        assertEquals(250L, StrobePattern.onDurationMs(StrobeMode.STROBE, 10))
        assertEquals(750L, StrobePattern.offDurationMs(StrobeMode.STROBE, 10))

        assertEquals(100L, StrobePattern.periodMs(100))
        assertEquals(25L, StrobePattern.onDurationMs(StrobeMode.STROBE, 100))
        assertEquals(75L, StrobePattern.offDurationMs(StrobeMode.STROBE, 100))

        assertEquals(1000L, StrobePattern.periodMs(10))
        assertEquals(700L, StrobePattern.onDurationMs(StrobeMode.BEACON, 10))
        assertEquals(300L, StrobePattern.offDurationMs(StrobeMode.BEACON, 10))

        assertEquals(2000L, StrobePattern.periodMs(5))
        assertEquals(1400L, StrobePattern.onDurationMs(StrobeMode.BEACON, 5))
        assertEquals(600L, StrobePattern.offDurationMs(StrobeMode.BEACON, 5))

        assertEquals(500L, StrobePattern.periodMs(20))
        assertEquals(350L, StrobePattern.onDurationMs(StrobeMode.BEACON, 20))
        assertEquals(150L, StrobePattern.offDurationMs(StrobeMode.BEACON, 20))

        // 频率越界先钳制到模式下限。
        assertEquals(250L, StrobePattern.onDurationMs(StrobeMode.STROBE, 0))
        assertEquals(750L, StrobePattern.offDurationMs(StrobeMode.STROBE, 0))
        assertEquals(1400L, StrobePattern.onDurationMs(StrobeMode.BEACON, 1))
    }

    @Test
    fun `steps return one lit and one unlit step summing to period`() {
        listOf(
            StrobeMode.STROBE to 50,
            StrobeMode.STROBE to 10,
            StrobeMode.STROBE to 100,
            StrobeMode.BEACON to 5,
            StrobeMode.BEACON to 10,
            StrobeMode.BEACON to 20,
        ).forEach { (mode, tenths) ->
            val steps = StrobePattern.steps(mode, tenths)
            assertEquals(2, steps.size)
            assertTrue(steps[0].lit)
            assertFalse(steps[1].lit)
            assertEquals(StrobePattern.periodMs(tenths), steps[0].durationMs + steps[1].durationMs)
            assertTrue(steps.all { it.durationMs >= 1L })
        }
        assertEquals(
            listOf(StrobeStep(lit = true, durationMs = 700L), StrobeStep(lit = false, durationMs = 300L)),
            StrobePattern.steps(StrobeMode.BEACON, 10),
        )
    }

    @Test
    fun `format hz keeps one decimal`() {
        assertEquals("0.5 Hz", StrobePattern.formatHz(5))
        assertEquals("1.0 Hz", StrobePattern.formatHz(10))
        assertEquals("5.0 Hz", StrobePattern.formatHz(50))
        assertEquals("10.0 Hz", StrobePattern.formatHz(100))
    }

    @Test
    fun `clock keeps phase and skips missed beats`() {
        // 首次调度：从当前时刻起算一个完整步长。
        assertEquals(1_200L, StrobeClock.nextDeadline(previousDeadlineMs = 0L, nowMs = 1_000L, durationMs = 200L))
        // 准点或略早于上一步截止：沿用上一截止时间累加，不漂移。
        assertEquals(1_400L, StrobeClock.nextDeadline(previousDeadlineMs = 1_200L, nowMs = 1_250L, durationMs = 200L))
        assertEquals(1_400L, StrobeClock.nextDeadline(previousDeadlineMs = 1_200L, nowMs = 1_200L, durationMs = 200L))
        // 轻微迟到：仍按固定节拍落在下一个截止点。
        assertEquals(1_600L, StrobeClock.nextDeadline(previousDeadlineMs = 1_200L, nowMs = 1_450L, durationMs = 200L))
        // 主线程长时间挂起：跳到未来最近节拍，不补发积压闪次。
        assertEquals(2_200L, StrobeClock.nextDeadline(previousDeadlineMs = 1_200L, nowMs = 2_000L, durationMs = 200L))
        assertEquals(2_400L, StrobeClock.nextDeadline(previousDeadlineMs = 1_200L, nowMs = 2_200L, durationMs = 200L))
        // 非法非正步长按 1ms 处理。
        assertEquals(1_001L, StrobeClock.nextDeadline(previousDeadlineMs = 0L, nowMs = 1_000L, durationMs = 0L))
    }
}
