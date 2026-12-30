package com.zenkit.flashlight.data

import com.zenkit.flashlight.domain.FlashlightSettings
import com.zenkit.flashlight.domain.SavedTorchState
import com.zenkit.flashlight.domain.ScreenLightPreset
import com.zenkit.flashlight.domain.SosSpeed
import com.zenkit.flashlight.domain.StrobeMode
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
        assertEquals(
            "3|DARK|FAST|1|STROBE|50|0|WARM|0",
            FlashlightStateCodec.encodeSettings(FlashlightSettings(ThemeMode.DARK, SosSpeed.FAST, true)),
        )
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
            "3|DARK|FAST|1|STROBE|50|0|WARM",
            "3|DARK|FAST|1|STROBE|50|0|WARM|maybe",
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
        assertEquals(
            "2|1|1|7|0|0|100|0|STROBE|50|0",
            FlashlightStateCodec.encodeTorchState(SavedTorchState(true, true, 7)),
        )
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
        assertEquals("2|0|0|3|0|0|80|0|STROBE|50|0", fillEncoded)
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
        assertEquals("2|1|0|2|300|123456789|35|0|STROBE|50|0", timedEncoded)
        assertEquals(timedFill, FlashlightStateCodec.decodeTorchState(timedEncoded))

        // 默认值 100 完整写入 v2 第 7 字段；旧 v1 快照缺字段时也回落到 100。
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
        assertEquals("2|1|0|3|300|123456789|100|0|STROBE|50|0", encoded)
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
    fun `strobe settings stay optional and snap frequency`() {
        // 默认爆闪 5.0Hz 完整写入 v3 设置字段。
        assertEquals(
            "3|SYSTEM|STANDARD|0|STROBE|50|0|WARM|0",
            FlashlightStateCodec.encodeSettings(FlashlightSettings()),
        )
        assertEquals(
            "3|DARK|FAST|1|STROBE|70|0|WARM|0",
            FlashlightStateCodec.encodeSettings(
                FlashlightSettings(
                    themeMode = ThemeMode.DARK,
                    sosSpeed = SosSpeed.FAST,
                    autoOffOnExit = true,
                    strobeMode = StrobeMode.STROBE,
                    strobeFrequencyTenths = 70,
                ),
            ),
        )
        val beacon = FlashlightSettings(
            themeMode = ThemeMode.LIGHT,
            strobeMode = StrobeMode.BEACON,
            strobeFrequencyTenths = 15,
        )
        val encoded = FlashlightStateCodec.encodeSettings(beacon)
        assertEquals("3|LIGHT|STANDARD|0|BEACON|15|0|WARM|0", encoded)
        assertEquals(beacon, FlashlightStateCodec.decodeSettings(encoded))

        // 编码前按模式吸附步进档位；解码也会吸附非整档频率。
        assertEquals(
            StrobeMode.BEACON to 20,
            FlashlightStateCodec.decodeSettings("1|SYSTEM|STANDARD|0|BEACON|18").let {
                it.strobeMode to it.strobeFrequencyTenths
            },
        )
        assertEquals(
            60,
            FlashlightStateCodec.decodeSettings("1|SYSTEM|STANDARD|0|STROBE|55").strobeFrequencyTenths,
        )
        assertEquals(
            StrobeMode.STROBE to 50,
            FlashlightStateCodec.decodeSettings("1|SYSTEM|STANDARD|0|STROBE|50").let {
                it.strobeMode to it.strobeFrequencyTenths
            },
        )
        listOf(
            "1|DARK|FAST|1|BEACON",
            "1|DARK|FAST|1|UNKNOWN|15",
            "1|DARK|FAST|1|BEACON|abc",
            "1|DARK|FAST|1|BEACON|25",
            "1|DARK|FAST|1|BEACON|4",
            "1|DARK|FAST|1|STROBE|5",
            "1|DARK|FAST|1|STROBE|110",
        ).forEach { raw ->
            assertEquals(FlashlightSettings(), FlashlightStateCodec.decodeSettings(raw), "raw=$raw")
        }
    }

    @Test
    fun `torch state round trips active strobe and beacon snapshots`() {
        val strobeDefault = SavedTorchState(
            active = true,
            brightnessLevel = 3,
            strobe = true,
            strobeMode = StrobeMode.STROBE,
            strobeFrequencyTenths = 50,
        )
        assertEquals(
            "2|1|0|3|0|0|100|1|STROBE|50|0",
            FlashlightStateCodec.encodeTorchState(strobeDefault),
        )
        assertEquals(
            strobeDefault,
            FlashlightStateCodec.decodeTorchState(FlashlightStateCodec.encodeTorchState(strobeDefault)),
        )

        val beaconWithFill = SavedTorchState(
            active = true,
            brightnessLevel = 2,
            screenFillPercent = 35,
            strobe = true,
            strobeMode = StrobeMode.BEACON,
            strobeFrequencyTenths = 15,
        )
        assertEquals(
            "2|1|0|2|0|0|35|1|BEACON|15|0",
            FlashlightStateCodec.encodeTorchState(beaconWithFill),
        )
        assertEquals(
            beaconWithFill,
            FlashlightStateCodec.decodeTorchState(FlashlightStateCodec.encodeTorchState(beaconWithFill)),
        )

        val beaconWithTimer = SavedTorchState(
            active = true,
            brightnessLevel = 1,
            timerTotalSeconds = 300,
            timerEndsAtMillis = 123_456_789L,
            strobe = true,
            strobeMode = StrobeMode.BEACON,
            strobeFrequencyTenths = 15,
        )
        assertEquals(
            "2|1|0|1|300|123456789|100|1|BEACON|15|0",
            FlashlightStateCodec.encodeTorchState(beaconWithTimer),
        )
        assertEquals(
            beaconWithTimer,
            FlashlightStateCodec.decodeTorchState(FlashlightStateCodec.encodeTorchState(beaconWithTimer)),
        )

        // 频率编码前按模式吸附；解码时也会吸附非整档频率。
        val unsnapped = SavedTorchState(
            active = true,
            strobe = true,
            strobeMode = StrobeMode.BEACON,
            strobeFrequencyTenths = 13,
        )
        assertEquals(15, FlashlightStateCodec.decodeTorchState(FlashlightStateCodec.encodeTorchState(unsnapped)).strobeFrequencyTenths)
        assertEquals(
            60,
            FlashlightStateCodec.decodeTorchState("1|1|0|2|0|0|100|1|STROBE|55").strobeFrequencyTenths,
        )
    }

    @Test
    fun `sos and strobe stay mutually exclusive and legacy snapshots ignore strobe defaults`() {
        // 未激活或 SOS 激活时不写爆闪尾字段，旧格式保持不变。
        assertEquals(
            "2|0|0|3|0|0|100|0|STROBE|50|0",
            FlashlightStateCodec.encodeTorchState(
                SavedTorchState(
                    active = false,
                    brightnessLevel = 3,
                    strobe = true,
                    strobeMode = StrobeMode.BEACON,
                    strobeFrequencyTenths = 15,
                ),
            ),
        )
        assertEquals(
            "2|1|1|3|0|0|100|0|STROBE|50|0",
            FlashlightStateCodec.encodeTorchState(
                SavedTorchState(active = true, sos = true, brightnessLevel = 3, strobe = true),
            ),
        )
        // 旧 4 字段快照解码出默认的闪频设置。
        val legacy = FlashlightStateCodec.decodeTorchState("1|1|0|3")
        assertEquals(false, legacy.strobe)
        assertEquals(StrobeMode.STROBE, legacy.strobeMode)
        assertEquals(50, legacy.strobeFrequencyTenths)
        // 两者同时为 1 时爆闪优先，SOS 归零。
        val both = FlashlightStateCodec.decodeTorchState("1|1|1|3|0|0|100|1|BEACON|15")
        assertEquals(true, both.strobe)
        assertEquals(false, both.sos)
        assertEquals(StrobeMode.BEACON, both.strobeMode)
        assertEquals(15, both.strobeFrequencyTenths)
        // 关闭状态的爆闪尾字段非法或缺失时忽略。
        assertEquals(
            SavedTorchState(active = false, brightnessLevel = 3),
            FlashlightStateCodec.decodeTorchState("1|0|0|3|0|0|100|1|BEACON|15"),
        )
        listOf(
            "1|1|0|3|0|0|100|0|BEACON|15",
            "1|1|0|3|0|0|100|1|UNKNOWN|15",
            "1|1|0|3|0|0|100|1|BEACON|abc",
            "1|1|0|3|0|0|100|1|BEACON|25",
            "1|1|0|3|0|0|100|1|STROBE|5",
            "1|1|0|3|0|0|100|1|BEACON",
        ).forEach { raw ->
            val state = FlashlightStateCodec.decodeTorchState(raw)
            assertEquals(true, state.active, "raw=$raw")
            assertEquals(false, state.strobe, "raw=$raw")
            assertEquals(StrobeMode.STROBE, state.strobeMode, "raw=$raw")
            assertEquals(50, state.strobeFrequencyTenths, "raw=$raw")
            assertEquals(3, state.brightnessLevel, "raw=$raw")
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
        assertEquals("2|0|1|1000|0|0|100|0|STROBE|50|0", encoded)
        assertEquals(
            SavedTorchState(active = false, sos = false, brightnessLevel = 1_000),
            FlashlightStateCodec.decodeTorchState(encoded),
        )

        // 补光百分比越界会被钳制；0 与默认 100 不同，需要写入第 7 字段保留。
        val clampedLow = FlashlightStateCodec.encodeTorchState(
            SavedTorchState(active = true, brightnessLevel = 2, screenFillPercent = -10),
        )
        assertEquals("2|1|0|2|0|0|0|0|STROBE|50|0", clampedLow)
        assertEquals(0, FlashlightStateCodec.decodeTorchState(clampedLow).screenFillPercent)
    }

    @Test
    fun `v2 settings round trip keeps screen fill source and preset`() {
        val custom = FlashlightSettings(
            themeMode = ThemeMode.SYSTEM,
            sosSpeed = SosSpeed.SLOW,
            autoOffOnExit = true,
            strobeMode = StrobeMode.BEACON,
            strobeFrequencyTenths = 15,
            screenFillEnabled = true,
            screenLightPreset = ScreenLightPreset.BLUE,
        )
        val encoded = FlashlightStateCodec.encodeSettings(custom)
        assertEquals("3|SYSTEM|SLOW|1|BEACON|15|1|BLUE|0", encoded)
        assertEquals(custom, FlashlightStateCodec.decodeSettings(encoded))
        // 所有预设都能往返。
        ScreenLightPreset.entries.forEach { preset ->
            val settings = custom.copy(screenLightPreset = preset)
            assertEquals(settings, FlashlightStateCodec.decodeSettings(FlashlightStateCodec.encodeSettings(settings)))
        }
        // v1 / v2 旧设置快照仍解码为默认关闭屏幕补光与常亮通知、暖色预设。
        val legacy = FlashlightStateCodec.decodeSettings("1|DARK|FAST|1|BEACON|15")
        assertEquals(ThemeMode.DARK, legacy.themeMode)
        assertEquals(false, legacy.screenFillEnabled)
        assertEquals(ScreenLightPreset.WARM, legacy.screenLightPreset)
        assertEquals(false, legacy.steadyNotification)
        val legacyV2 = FlashlightStateCodec.decodeSettings("2|SYSTEM|SLOW|1|BEACON|15|1|BLUE")
        assertEquals(custom, legacyV2)
        assertEquals(false, legacyV2.steadyNotification)
        // v2 / v3 结构损坏、未知预设或非 0/1 常亮通知开关回退默认值。
        listOf(
            "2|DARK|FAST|1|STROBE|50|0",
            "2|DARK|FAST|1|STROBE|50|maybe|WARM",
            "2|DARK|FAST|1|STROBE|50|1|RAINBOW",
            "2|DARK|FAST|1|BEACON|25|0|WARM",
            "3|DARK|FAST|1|STROBE|50|0|WARM",
            "3|DARK|FAST|1|STROBE|50|0|WARM|maybe",
            "3|DARK|FAST|1|STROBE|50|1|RAINBOW|1",
            "3|DARK|FAST|1|BEACON|25|0|WARM|1",
        ).forEach { raw ->
            assertEquals(FlashlightSettings(), FlashlightStateCodec.decodeSettings(raw), "raw=$raw")
        }
    }

    @Test
    fun `v3 settings round trip keeps steady notification toggle`() {
        val custom = FlashlightSettings(
            themeMode = ThemeMode.LIGHT,
            sosSpeed = SosSpeed.FAST,
            autoOffOnExit = true,
            strobeMode = StrobeMode.BEACON,
            strobeFrequencyTenths = 20,
            screenFillEnabled = true,
            screenLightPreset = ScreenLightPreset.RED,
            steadyNotification = true,
        )
        val encoded = FlashlightStateCodec.encodeSettings(custom)
        assertEquals("3|LIGHT|FAST|1|BEACON|20|1|RED|1", encoded)
        assertEquals(custom, FlashlightStateCodec.decodeSettings(encoded))
        assertEquals(
            custom.copy(steadyNotification = false),
            FlashlightStateCodec.decodeSettings("3|LIGHT|FAST|1|BEACON|20|1|RED|0"),
        )
    }

    @Test
    fun `v2 torch state round trip keeps screen fill source and legacy v1 decoder`() {
        val state = SavedTorchState(
            active = true,
            sos = false,
            brightnessLevel = 4,
            screenFillPercent = 55,
            screenFill = true,
        )
        val encoded = FlashlightStateCodec.encodeTorchState(state)
        assertEquals("2|1|0|4|0|0|55|0|STROBE|50|1", encoded)
        assertEquals(state, FlashlightStateCodec.decodeTorchState(encoded))

        // 未激活时屏幕补光标记归一化为 false，避免残留。
        val inactive = SavedTorchState(active = false, brightnessLevel = 4, screenFill = true)
        val inactiveEncoded = FlashlightStateCodec.encodeTorchState(inactive)
        assertEquals("2|0|0|4|0|0|100|0|STROBE|50|0", inactiveEncoded)
        assertEquals(false, FlashlightStateCodec.decodeTorchState(inactiveEncoded).screenFill)

        // 旧 v1 快照的补光百分比与爆闪字段继续生效，screenFill 默认为 false。
        val legacyFill = FlashlightStateCodec.decodeTorchState("1|0|0|3|0|0|80")
        assertEquals(80, legacyFill.screenFillPercent)
        assertEquals(false, legacyFill.screenFill)
        val legacyStrobe = FlashlightStateCodec.decodeTorchState("1|1|0|2|0|0|35|1|BEACON|15")
        assertEquals(true, legacyStrobe.strobe)
        assertEquals(StrobeMode.BEACON, legacyStrobe.strobeMode)
        assertEquals(false, legacyStrobe.screenFill)

        // v2 缺字段、损坏字段与越界补光百分比的降级行为。
        listOf(
            "2|1|0|3|0|0|100|0|STROBE|50",
            "2|yes|0|3|0|0|100|0|STROBE|50|0",
            "2|1|0|abc|0|0|100|0|STROBE|50|0",
        ).forEach { raw ->
            assertEquals(SavedTorchState(), FlashlightStateCodec.decodeTorchState(raw), "raw=$raw")
        }
        val badFill = FlashlightStateCodec.decodeTorchState("2|0|0|3|0|0|150|0|STROBE|50|0")
        assertEquals(100, badFill.screenFillPercent)
        assertEquals(3, badFill.brightnessLevel)
    }
}
