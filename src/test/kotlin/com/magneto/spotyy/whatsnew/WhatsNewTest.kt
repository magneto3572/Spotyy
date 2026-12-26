package com.magneto.spotyy.whatsnew

import org.junit.Assert.*
import org.junit.Test

class WhatsNewTest {

    @Test
    fun `shown once after an update`() {
        assertTrue(WhatsNewService.shouldShow(lastSeenVersion = null, currentVersion = "0.0.8", existingUser = true))
        assertTrue(WhatsNewService.shouldShow("0.0.7", "0.0.8", existingUser = true))
        assertFalse(WhatsNewService.shouldShow("0.0.8", "0.0.8", existingUser = true))
    }

    @Test
    fun `fresh installs and empty notes stay quiet`() {
        assertFalse(WhatsNewService.shouldShow(null, "0.0.8", existingUser = false))
        assertFalse(WhatsNewService.shouldShow("0.0.7", "0.0.8", existingUser = true, notes = ""))
        assertFalse(WhatsNewService.shouldShow("0.0.7", null, existingUser = true))
    }

    @Test
    fun `text is the requested english copy`() {
        assertEquals("Spotyy updated", WhatsNewService.TITLE)
        assertEquals("New: synced lyrics in 11 scripts, dancing mascots, song history and a How to Use guide.", WhatsNewService.NOTES)
    }
}
