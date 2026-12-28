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
}
