package com.zenkit.flashlight.data

import com.zenkit.flashlight.domain.FlashlightSettings
import com.zenkit.flashlight.domain.SavedTorchState
import com.zenkit.flashlight.domain.SosSpeed
import com.zenkit.flashlight.domain.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals

class FlashlightStateCodecTest {
    @Test
    fun `settings round trip keeps every field`() {
        val values = listOf(
            FlashlightSettings(ThemeMode.SYSTEM, SosSpeed.STANDARD, false),
            FlashlightSettings(ThemeMode.LIGHT, SosSpeed.SLOW, true),
            FlashlightSettings(ThemeMode.DARK, SosSpeed.FAST, false),
        )
        values.forEach { settings ->
            assertEquals(settings, FlashlightStateCodec.decodeSettings(FlashlightStateCodec.encodeSettings(settings)))
        }
        assertEquals("1|DARK|FAST|1", FlashlightStateCodec.encodeSettings(FlashlightSettings(ThemeMode.DARK, SosSpeed.FAST, true)))
    }

    @Test
    fun `malformed settings fall back to defaults`() {
        val invalid = listOf(
            null,
            "",
            "  ",
            "1|SYSTEM|STANDARD",
            "2|DARK|FAST|1",
            "1|UNKNOWN|FAST|1",
            "1|DARK|TURBO|1",
            "1|DARK|FAST|yes",
            "garbage",
        )
        invalid.forEach { raw ->
            assertEquals(FlashlightSettings(), FlashlightStateCodec.decodeSettings(raw), "raw=$raw")
        }
    }

    @Test
    fun `torch state round trip keeps active sos and brightness`() {
        val values = listOf(
            SavedTorchState(active = false, sos = false, brightnessLevel = 1),
            SavedTorchState(active = true, sos = false, brightnessLevel = 3),
            SavedTorchState(active = true, sos = true, brightnessLevel = 7),
        )
        values.forEach { state ->
            assertEquals(state, FlashlightStateCodec.decodeTorchState(FlashlightStateCodec.encodeTorchState(state)))
        }
        assertEquals("1|1|1|7", FlashlightStateCodec.encodeTorchState(SavedTorchState(true, true, 7)))
        assertEquals(1, FlashlightStateCodec.decodeTorchState("1|0|0|0").brightnessLevel)
        assertEquals(1_000, FlashlightStateCodec.decodeTorchState("1|0|0|999999").brightnessLevel)
    }

    @Test
    fun `sos without active light or malformed torch state falls back safely`() {
        assertEquals(
            SavedTorchState(active = false, sos = false, brightnessLevel = 2),
            FlashlightStateCodec.decodeTorchState("1|0|1|2"),
        )
        val invalid = listOf(
            null,
            "",
            "1|1|0",
            "9|1|0|3",
            "1|yes|0|3",
            "1|1|maybe|3",
            "1|1|0|abc",
            "1|1|0|-4",
            "broken",
        )
        invalid.forEach { raw ->
            assertEquals(SavedTorchState(), FlashlightStateCodec.decodeTorchState(raw), "raw=$raw")
        }
    }

    @Test
    fun `torch state round trip keeps screen fill percent`() {
        val fillOnly = SavedTorchState(active = false, brightnessLevel = 3, screenFillPercent = 80)
        val fillEncoded = FlashlightStateCodec.encodeTorchState(fillOnly)
        assertEquals("1|0|0|3|0|0|80", fillEncoded)
        assertEquals(fillOnly, FlashlightStateCodec.decodeTorchState(fillEncoded))

        val timedFill = SavedTorchState(
            active = true,
            sos = false,
            brightnessLevel = 2,
            timerTotalSeconds = 300,
            timerEndsAtMillis = 123_456_789L,
            screenFillPercent = 35,
        )
        val timedEncoded = FlashlightStateCodec.encodeTorchState(timedFill)
        assertEquals("1|1|0|2|300|123456789|35", timedEncoded)
        assertEquals(timedFill, FlashlightStateCodec.decodeTorchState(timedEncoded))

        // 默认值 100 不写第 7 字段；旧快照缺字段时也回落到 100。
        assertEquals(100, FlashlightStateCodec.decodeTorchState("1|1|0|3").screenFillPercent)
        assertEquals(100, FlashlightStateCodec.decodeTorchState("1|1|0|3|300|123456789").screenFillPercent)
        // 越界或损坏的补光百分比忽略并回落到默认 100。
        listOf(
            "1|0|0|3|0|0|150",
            "1|0|0|3|0|0|-5",
            "1|0|0|3|0|0|abc",
        ).forEach { raw ->
            val state = FlashlightStateCodec.decodeTorchState(raw)
            assertEquals(100, state.screenFillPercent, "raw=$raw")
            assertEquals(3, state.brightnessLevel, "raw=$raw")
        }
        // 关闭状态的带定时占位字段仍能读出补光百分比。
        assertEquals(60, FlashlightStateCodec.decodeTorchState("1|0|0|2|300|123456789|60").screenFillPercent)
        assertEquals(0, FlashlightStateCodec.decodeTorchState("1|0|0|2|300|123456789|60").timerTotalSeconds)
    }

    @Test
    fun `torch state round trip keeps optional timer deadline`() {
        val timed = SavedTorchState(
            active = true,
            sos = false,
            brightnessLevel = 3,
            timerTotalSeconds = 300,
            timerEndsAtMillis = 123_456_789L,
        )
        val encoded = FlashlightStateCodec.encodeTorchState(timed)
        assertEquals("1|1|0|3|300|123456789", encoded)
        assertEquals(timed, FlashlightStateCodec.decodeTorchState(encoded))

        // 未启用定时的旧 4 字段格式保持兼容。
        assertEquals(0, FlashlightStateCodec.decodeTorchState("1|1|0|3").timerTotalSeconds)
        assertEquals(0L, FlashlightStateCodec.decodeTorchState("1|1|0|3").timerEndsAtMillis)
        // 熄灭状态、越界或损坏的定时字段一律忽略，不影响照明状态恢复。
        val ignored = listOf(
            "1|0|0|3|300|123456789",
            "1|1|0|3|9999|123456789",
            "1|1|0|3|300|-1",
            "1|1|0|3|abc|123456789",
        )
        ignored.forEach { raw ->
            val state = FlashlightStateCodec.decodeTorchState(raw)
            assertEquals(0, state.timerTotalSeconds, "raw=$raw")
            assertEquals(0L, state.timerEndsAtMillis, "raw=$raw")
        }
    }

    @Test
    fun `encoding normalizes out of range brightness timer and fill values`() {
        val encoded = FlashlightStateCodec.encodeTorchState(
            SavedTorchState(
                active = false,
                sos = true,
                brightnessLevel = 9_999,
                timerTotalSeconds = 300,
                timerEndsAtMillis = 123L,
                screenFillPercent = 150,
            ),
        )
        assertEquals("1|0|1|1000", encoded)
        assertEquals(
            SavedTorchState(active = false, sos = false, brightnessLevel = 1_000),
            FlashlightStateCodec.decodeTorchState(encoded),
        )

        // 补光百分比越界会被钳制；0 与默认 100 不同，需要写入第 7 字段保留。
        val clampedLow = FlashlightStateCodec.encodeTorchState(
            SavedTorchState(active = true, brightnessLevel = 2, screenFillPercent = -10),
        )
        assertEquals("1|1|0|2|0|0|0", clampedLow)
        assertEquals(0, FlashlightStateCodec.decodeTorchState(clampedLow).screenFillPercent)
    }
}
