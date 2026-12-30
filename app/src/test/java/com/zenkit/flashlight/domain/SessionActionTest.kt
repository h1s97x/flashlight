package com.zenkit.flashlight.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SessionActionTest {
    @Test
    fun `session actions map to unique intent actions and parse back`() {
        assertEquals(
            SessionAction.entries.size,
            SessionAction.entries.map { it.intentAction }.toSet().size,
        )
        SessionAction.entries.forEach { action ->
            assertEquals(action, SessionAction.fromIntentAction(action.intentAction))
        }
        assertEquals(SessionAction.STOP, SessionAction.fromIntentAction("com.zenkit.flashlight.action.STOP_SESSION"))
        assertNull(SessionAction.fromIntentAction(null))
        assertNull(SessionAction.fromIntentAction(""))
        assertNull(SessionAction.fromIntentAction("com.zenkit.flashlight.action.UNKNOWN"))
    }

    @Test
    fun `timer cycle walks through presets and clears unknown values`() {
        assertEquals(5, SessionControl.nextTimerMinutes(0))
        assertEquals(15, SessionControl.nextTimerMinutes(5 * 60))
        assertEquals(30, SessionControl.nextTimerMinutes(15 * 60))
        assertEquals(0, SessionControl.nextTimerMinutes(30 * 60))
        // 非预设残留时长直接回到取消态。
        assertEquals(0, SessionControl.nextTimerMinutes(10 * 60))
        assertEquals(0, SessionControl.nextTimerMinutes(-60))
    }
}
