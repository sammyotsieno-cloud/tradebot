package com.tradebot.core.paper

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RiskGuardTest {

    private val guard = RiskGuard(RiskLimits(maxDailyLossPct = 3.0, maxDrawdownPct = 15.0, maxOpenPositions = 2))

    @Test
    fun allowsEntryWhenEverythingIsFine() {
        assertNull(guard.entryBlockedReason(equity = 10_000.0, dayStartEquity = 10_000.0, openOrPending = 0, halted = false))
    }

    @Test
    fun blocksWhenHalted() {
        assertNotNull(guard.entryBlockedReason(10_000.0, 10_000.0, 0, halted = true))
    }

    @Test
    fun blocksAtTheMaximumNumberOfPositions() {
        assertNull(guard.entryBlockedReason(10_000.0, 10_000.0, 1, false))
        assertNotNull(guard.entryBlockedReason(10_000.0, 10_000.0, 2, false))
    }

    @Test
    fun blocksAfterTheDailyLossLimit() {
        assertNull(guard.entryBlockedReason(9_800.0, 10_000.0, 0, false)) // -2%
        val reason = guard.entryBlockedReason(9_650.0, 10_000.0, 0, false) // -3.5%
        assertNotNull(reason)
        assertTrue(reason.contains("daily"))
    }

    @Test
    fun drawdownBreachIsMeasuredFromTheHighWaterMark() {
        assertFalse(guard.drawdownBreached(equity = 9_000.0, peakEquity = 10_000.0)) // -10%
        assertTrue(guard.drawdownBreached(equity = 8_400.0, peakEquity = 10_000.0)) // -16%
        assertFalse(guard.drawdownBreached(equity = 0.0, peakEquity = 0.0))
    }

    @Test
    fun invalidLimitsAreRejected() {
        assertFailsWith<IllegalArgumentException> { RiskLimits(maxDailyLossPct = 0.0) }
        assertFailsWith<IllegalArgumentException> { RiskLimits(maxOpenPositions = 0) }
        assertEquals(3.0, RiskLimits().maxDailyLossPct, 0.0)
    }
}
