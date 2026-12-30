package com.zenkit.flashlight.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class WidgetStateMapperTest {
    @Test
    fun `widget state prioritizes availability then sos then steady on`() {
        assertEquals(
            WidgetState.UNAVAILABLE,
            WidgetStateMapper.stateFor(
                hasFlash = false,
                torchAvailable = true,
                isOn = true,
                isSos = true,
            ),
        )
        assertEquals(
            WidgetState.UNAVAILABLE,
            WidgetStateMapper.stateFor(
                hasFlash = true,
                torchAvailable = false,
                isOn = true,
                isSos = false,
            ),
        )
        assertEquals(
            WidgetState.SOS,
            WidgetStateMapper.stateFor(
                hasFlash = true,
                torchAvailable = true,
                isOn = true,
                isSos = true,
            ),
        )
        assertEquals(
            WidgetState.ON,
            WidgetStateMapper.stateFor(
                hasFlash = true,
                torchAvailable = true,
                isOn = true,
                isSos = false,
            ),
        )
        assertEquals(
            WidgetState.OFF,
            WidgetStateMapper.stateFor(
                hasFlash = true,
                torchAvailable = true,
                isOn = false,
                isSos = false,
            ),
        )
    }

    @Test
    fun `widget state maps strobe and beacon while keeping unavailable and sos priority`() {
        assertEquals(
            WidgetState.STROBE,
            WidgetStateMapper.stateFor(
                hasFlash = true,
                torchAvailable = true,
                isOn = true,
                isSos = false,
                isStrobe = true,
                strobeMode = StrobeMode.STROBE,
            ),
        )
        assertEquals(
            WidgetState.BEACON,
            WidgetStateMapper.stateFor(
                hasFlash = true,
                torchAvailable = true,
                isOn = true,
                isSos = false,
                isStrobe = true,
                strobeMode = StrobeMode.BEACON,
            ),
        )
        // 未开启照明或不可用时，即使 isStrobe 为 true 也不显示闪烁态。
        assertEquals(
            WidgetState.OFF,
            WidgetStateMapper.stateFor(
                hasFlash = true,
                torchAvailable = true,
                isOn = false,
                isSos = false,
                isStrobe = true,
                strobeMode = StrobeMode.BEACON,
            ),
        )
        assertEquals(
            WidgetState.UNAVAILABLE,
            WidgetStateMapper.stateFor(
                hasFlash = true,
                torchAvailable = false,
                isOn = true,
                isSos = false,
                isStrobe = true,
                strobeMode = StrobeMode.STROBE,
            ),
        )
        assertEquals(
            WidgetState.SOS,
            WidgetStateMapper.stateFor(
                hasFlash = true,
                torchAvailable = true,
                isOn = true,
                isSos = true,
                isStrobe = true,
                strobeMode = StrobeMode.STROBE,
            ),
        )
    }

    @Test
    fun `widget state treats screen only fill as available`() {
        assertEquals(
            WidgetState.OFF,
            WidgetStateMapper.stateFor(
                hasFlash = false,
                torchAvailable = false,
                isOn = false,
                isSos = false,
                screenOnly = true,
            ),
        )
        assertEquals(
            WidgetState.ON,
            WidgetStateMapper.stateFor(
                hasFlash = false,
                torchAvailable = false,
                isOn = true,
                isSos = false,
                screenOnly = true,
            ),
        )
        assertEquals(
            WidgetState.SOS,
            WidgetStateMapper.stateFor(
                hasFlash = true,
                torchAvailable = false,
                isOn = true,
                isSos = true,
                screenOnly = true,
            ),
        )
    }

    @Test
    fun `widget layout switches to wide at threshold width`() {
        assertEquals(WidgetLayout.SMALL, WidgetStateMapper.layoutFor(0))
        assertEquals(WidgetLayout.SMALL, WidgetStateMapper.layoutFor(179))
        assertEquals(WidgetLayout.WIDE, WidgetStateMapper.layoutFor(180))
        assertEquals(WidgetLayout.WIDE, WidgetStateMapper.layoutFor(260))
    }
}
