package com.zenkit.flashlight.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class ScreenLightTest {
    @Test
    fun `preset colors are unique and parse by name`() {
        assertEquals(7, ScreenLightPreset.entries.size)
        assertEquals(
            ScreenLightPreset.entries.size,
            ScreenLightPreset.entries.map { it.baseArgb }.toSet().size,
        )
        ScreenLightPreset.entries.forEach { preset ->
            assertEquals(preset, ScreenLightPreset.fromName(preset.name))
            assertEquals(0xFF, (preset.baseArgb ushr 24) and 0xFF)
            assertEquals(0xFF, (preset.highlightArgb ushr 24) and 0xFF)
            assertEquals(0xFF, (preset.contentArgb ushr 24) and 0xFF)
        }
        assertNull(ScreenLightPreset.fromName("UNKNOWN"))
        assertNull(ScreenLightPreset.fromName(""))
    }

    @Test
    fun `fill color blends between base and highlight with clamped percent`() {
        ScreenLightPreset.entries.forEach { preset ->
            assertEquals(preset.baseArgb, preset.fillArgb(0))
            assertEquals(preset.highlightArgb, preset.fillArgb(100))
            // 越界百分比夹紧到端点，不产生溢出颜色。
            assertEquals(preset.baseArgb, preset.fillArgb(-20))
            assertEquals(preset.highlightArgb, preset.fillArgb(180))
        }
        // 中间百分比落在两端之间（按各通道线性插值）。
        val mid = ScreenLightPreset.WARM.fillArgb(50)
        assertEquals(0xFF, (mid ushr 24) and 0xFF)
        assertNotEquals(ScreenLightPreset.WARM.baseArgb, mid)
        assertNotEquals(ScreenLightPreset.WARM.highlightArgb, mid)
    }

    @Test
    fun `blend argb clamps fraction and handles zero delta`() {
        val from = 0xFF102030.toInt()
        val to = 0xFFF0E0D0.toInt()
        assertEquals(from, blendArgb(from, to, -1f))
        assertEquals(to, blendArgb(from, to, 2f))
        assertEquals(from, blendArgb(from, from, 0.5f))
        // 0.5 插值逐通道四舍五入：0x10..0xF0、0x20..0xE0、0x30..0xD0 的中点均为 0x80。
        assertEquals(0xFF808080.toInt(), blendArgb(from, to, 0.5f))
    }
}
