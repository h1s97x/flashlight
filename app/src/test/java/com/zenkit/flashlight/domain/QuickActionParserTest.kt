package com.zenkit.flashlight.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class QuickActionParserTest {
    @Test
    fun `direct actions map to quick actions`() {
        assertEquals(QuickAction.Toggle, QuickActionParser.parse(QuickActionParser.ACTION_TOGGLE))
        assertEquals(QuickAction.TurnOn, QuickActionParser.parse(QuickActionParser.ACTION_ON))
        assertEquals(QuickAction.TurnOff, QuickActionParser.parse(QuickActionParser.ACTION_OFF))
        assertEquals(QuickAction.ToggleSos, QuickActionParser.parse(QuickActionParser.ACTION_SOS))
        assertEquals(QuickAction.ToggleStrobe, QuickActionParser.parse(QuickActionParser.ACTION_STROBE))
        assertEquals(QuickAction.Toggle, QuickActionParser.parse(QuickActionParser.ACTION_WIDGET_TOGGLE))
        assertEquals(QuickAction.ToggleSos, QuickActionParser.parse(QuickActionParser.ACTION_WIDGET_SOS))
    }

    @Test
    fun `generic quick command is trimmed and case insensitive`() {
        assertEquals(
            QuickAction.Toggle,
            QuickActionParser.parse(QuickActionParser.ACTION_QUICK, command = " Toggle "),
        )
        assertEquals(
            QuickAction.TurnOn,
            QuickActionParser.parse(QuickActionParser.ACTION_QUICK, command = "ON"),
        )
        assertEquals(
            QuickAction.TurnOff,
            QuickActionParser.parse(QuickActionParser.ACTION_QUICK, command = "off"),
        )
        assertEquals(
            QuickAction.ToggleSos,
            QuickActionParser.parse(QuickActionParser.ACTION_QUICK, command = "Sos"),
        )
        assertEquals(
            QuickAction.ToggleStrobe,
            QuickActionParser.parse(QuickActionParser.ACTION_QUICK, command = " STROBE "),
        )
        assertEquals(
            QuickAction.SetTimer(15),
            QuickActionParser.parse(
                QuickActionParser.ACTION_QUICK,
                command = "timer",
                timerMinutes = 15,
            ),
        )
        assertEquals(
            QuickAction.SetBrightnessPercent(60),
            QuickActionParser.parse(
                QuickActionParser.ACTION_QUICK,
                command = "brightness",
                brightnessPercent = 60,
            ),
        )
    }

    @Test
    fun `timer and brightness actions validate ranges and required extras`() {
        assertEquals(
            QuickAction.SetTimer(0),
            QuickActionParser.parse(QuickActionParser.ACTION_TIMER, timerMinutes = 0),
        )
        assertEquals(
            QuickAction.SetTimer(30),
            QuickActionParser.parse(QuickActionParser.ACTION_TIMER, timerMinutes = 30),
        )
        assertNull(QuickActionParser.parse(QuickActionParser.ACTION_TIMER))
        assertNull(QuickActionParser.parse(QuickActionParser.ACTION_TIMER, timerMinutes = -1))
        assertNull(QuickActionParser.parse(QuickActionParser.ACTION_TIMER, timerMinutes = 31))

        assertEquals(
            QuickAction.SetBrightnessPercent(0),
            QuickActionParser.parse(QuickActionParser.ACTION_BRIGHTNESS, brightnessPercent = 0),
        )
        assertEquals(
            QuickAction.SetBrightnessPercent(100),
            QuickActionParser.parse(QuickActionParser.ACTION_BRIGHTNESS, brightnessPercent = 100),
        )
        assertNull(QuickActionParser.parse(QuickActionParser.ACTION_BRIGHTNESS))
        assertNull(QuickActionParser.parse(QuickActionParser.ACTION_BRIGHTNESS, brightnessPercent = -5))
        assertNull(QuickActionParser.parse(QuickActionParser.ACTION_BRIGHTNESS, brightnessPercent = 101))
    }

    @Test
    fun `unknown or missing action returns null`() {
        assertNull(QuickActionParser.parse(null))
        assertNull(QuickActionParser.parse("com.zenkit.flashlight.action.UNKNOWN"))
        assertNull(QuickActionParser.parse(QuickActionParser.ACTION_QUICK))
        assertNull(QuickActionParser.parse(QuickActionParser.ACTION_QUICK, command = "beacon"))
        assertNull(QuickActionParser.parse(QuickActionParser.ACTION_TIMER.replace("TIMER", "timer")))
    }
}
