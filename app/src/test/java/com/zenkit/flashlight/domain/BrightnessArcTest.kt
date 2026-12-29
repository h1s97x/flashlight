package com.zenkit.flashlight.domain

import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BrightnessArcTest {
    @Test
    fun `percent maps to slider arc angle endpoints and center`() {
        assertEquals(200f, BrightnessArc.angleForPercent(0))
        assertEquals(270f, BrightnessArc.angleForPercent(50))
        assertEquals(340f, BrightnessArc.angleForPercent(100))
        assertEquals(235f, BrightnessArc.angleForPercent(25))
        assertEquals(200f, BrightnessArc.angleForPercent(-50))
        assertEquals(340f, BrightnessArc.angleForPercent(150))
    }

    @Test
    fun `angle maps back to percent and clamps to nearest endpoint`() {
        assertEquals(0, BrightnessArc.percentForAngle(200f))
        assertEquals(50, BrightnessArc.percentForAngle(270f))
        assertEquals(100, BrightnessArc.percentForAngle(340f))
        assertEquals(0, BrightnessArc.percentForAngle(190f))
        assertEquals(0, BrightnessArc.percentForAngle(180f))
        assertEquals(0, BrightnessArc.percentForAngle(150f))
        assertEquals(100, BrightnessArc.percentForAngle(350f))
        assertEquals(100, BrightnessArc.percentForAngle(0f))
        assertEquals(50, BrightnessArc.percentForAngle(-90f))
        assertEquals(0, BrightnessArc.percentForAngle(560f))
        assertEquals(100, BrightnessArc.percentForAngle(700f))
    }

    @Test
    fun `touch point on circle converts to percent`() {
        val cx = 100f
        val cy = 500f
        val radius = 300f
        fun pointAt(angleDegrees: Double): Pair<Float, Float> {
            val rad = Math.toRadians(angleDegrees)
            return (cx + radius * cos(rad).toFloat()) to (cy + radius * sin(rad).toFloat())
        }
        val (x0, y0) = pointAt(200.0)
        assertEquals(0, BrightnessArc.percentForPoint(x0, y0, cx, cy))
        val (xMid, yMid) = pointAt(270.0)
        assertEquals(50, BrightnessArc.percentForPoint(xMid, yMid, cx, cy))
        val (xEnd, yEnd) = pointAt(340.0)
        assertEquals(100, BrightnessArc.percentForPoint(xEnd, yEnd, cx, cy))
        val (xQuarter, yQuarter) = pointAt(235.0)
        assertEquals(25, BrightnessArc.percentForPoint(xQuarter, yQuarter, cx, cy))
    }

    @Test
    fun `touch point on ellipse normalizes by both radii`() {
        val cx = 200f
        val cy = 700f
        val rx = 320f
        val ry = 520f
        fun pointAt(angleDegrees: Double): Pair<Float, Float> {
            val rad = Math.toRadians(angleDegrees)
            return (cx + rx * cos(rad).toFloat()) to (cy + ry * sin(rad).toFloat())
        }
        val (x0, y0) = pointAt(200.0)
        assertEquals(0, BrightnessArc.percentForPoint(x0, y0, cx, cy, rx, ry))
        val (xMid, yMid) = pointAt(270.0)
        assertEquals(50, BrightnessArc.percentForPoint(xMid, yMid, cx, cy, rx, ry))
        val (xEnd, yEnd) = pointAt(340.0)
        assertEquals(100, BrightnessArc.percentForPoint(xEnd, yEnd, cx, cy, rx, ry))
        val (xHigh, yHigh) = pointAt(305.0)
        assertEquals(75, BrightnessArc.percentForPoint(xHigh, yHigh, cx, cy, rx, ry))
        // 非正半径按单位半径兜底，至少不会除零崩溃。
        assertEquals(50, BrightnessArc.percentForPoint(cx, cy - 1f, cx, cy, 0f, 0f))
    }

    @Test
    fun `slider geometry grows monotonically with brightness`() {
        assertTrue(BrightnessArc.radiusFraction(0) < BrightnessArc.radiusFraction(50))
        assertTrue(BrightnessArc.radiusFraction(50) < BrightnessArc.radiusFraction(100))
        assertTrue(BrightnessArc.sweepDegrees(0) < BrightnessArc.sweepDegrees(50))
        assertTrue(BrightnessArc.sweepDegrees(50) < BrightnessArc.sweepDegrees(100))
        assertTrue(BrightnessArc.strokeFraction(0) < BrightnessArc.strokeFraction(100))

        assertEquals(0.36f, BrightnessArc.radiusFraction(0))
        assertEquals(1f, BrightnessArc.radiusFraction(100))
        assertEquals(BrightnessArc.SWEEP_ANGLE, BrightnessArc.sweepDegrees(100))
        assertEquals(0.38f, BrightnessArc.strokeFraction(0))
        assertEquals(1f, BrightnessArc.strokeFraction(100))
        // 越界输入被钳制，与端点一致。
        assertEquals(BrightnessArc.radiusFraction(0), BrightnessArc.radiusFraction(-20))
        assertEquals(BrightnessArc.sweepDegrees(100), BrightnessArc.sweepDegrees(130))
        assertEquals(270f, BrightnessArc.CENTER_ANGLE)
    }
}
