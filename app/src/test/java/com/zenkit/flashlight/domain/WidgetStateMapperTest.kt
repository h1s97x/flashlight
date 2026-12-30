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
    fun `widget layout switches to wide at threshold width`() {
        assertEquals(WidgetLayout.SMALL, WidgetStateMapper.layoutFor(0))
        assertEquals(WidgetLayout.SMALL, WidgetStateMapper.layoutFor(179))
        assertEquals(WidgetLayout.WIDE, WidgetStateMapper.layoutFor(180))
        assertEquals(WidgetLayout.WIDE, WidgetStateMapper.layoutFor(260))
    }
}
