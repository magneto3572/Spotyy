package com.magneto.spotyy.review

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.TimeUnit

class ReviewNudgeTest {

    private val day = TimeUnit.DAYS.toMillis(1)
    private val t0 = 1_800_000_000_000L

    @Test
    fun `not before 7 days of use`() {
        assertFalse(ReviewNudgeService.shouldShow(t0, t0, alreadyShown = false, hasListened = true))
        assertFalse(ReviewNudgeService.shouldShow(t0, t0 + 3 * day, alreadyShown = false, hasListened = true))
        assertFalse(ReviewNudgeService.shouldShow(t0, t0 + 7 * day - 1, alreadyShown = false, hasListened = true))
    }

    @Test
    fun `shows from day 7`() {
        assertTrue(ReviewNudgeService.shouldShow(t0, t0 + 7 * day, alreadyShown = false, hasListened = true))
        assertTrue(ReviewNudgeService.shouldShow(t0, t0 + 30 * day, alreadyShown = false, hasListened = true))
    }

    @Test
    fun `never again once shown or dismissed`() {
        assertFalse(ReviewNudgeService.shouldShow(t0, t0 + 30 * day, alreadyShown = true, hasListened = true))
    }

    @Test
    fun `waits until the user has actually played music through Spotyy`() {
        assertFalse(ReviewNudgeService.shouldShow(t0, t0 + 30 * day, alreadyShown = false, hasListened = false))
    }

    @Test
    fun `no first-use date means no prompt`() {
        assertFalse(ReviewNudgeService.shouldShow(null, t0, alreadyShown = false, hasListened = true))
    }

    @Test
    fun `review link points at Spotyy's Marketplace reviews page`() {
        assertEquals("https://plugins.jetbrains.com/plugin/27332-spotyy/reviews", ReviewNudgeService.MARKETPLACE_REVIEW_URL)
    }
}
