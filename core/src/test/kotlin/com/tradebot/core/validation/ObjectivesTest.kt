package com.tradebot.core.validation

import com.tradebot.core.model.ExitReason
import com.tradebot.core.model.Side
import com.tradebot.core.model.Trade
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ObjectivesTest {

    private fun trade(r: Double) = Trade(
        side = Side.LONG, entryIndex = 0, exitIndex = 1, entryTime = 0, exitTime = 1,
        entryPrice = 100.0, exitPrice = 100.0, units = 1.0, pnl = r, rMultiple = r,
        exitReason = ExitReason.TAKE_PROFIT
    )

    @Test
    fun sqnMatchesHandCalculation() {
        // R = 2, 0, 2, 0 -> mean 1, sample std sqrt(4/3), sqn = 1 / 1.1547 * 2 = 1.7321
        val value = Objectives.sqn(listOf(trade(2.0), trade(0.0), trade(2.0), trade(0.0)))
        assertEquals(1.7320508, value, 1e-4)
    }

    @Test
    fun sqnIsZeroForBreakEvenAndForTooFewTrades() {
        assertEquals(0.0, Objectives.sqn(listOf(trade(1.0), trade(-1.0))), 1e-9)
        assertEquals(0.0, Objectives.sqn(listOf(trade(5.0))), 1e-12)
        assertEquals(0.0, Objectives.sqn(emptyList()), 1e-12)
    }

    @Test
    fun sqnIsHugeForPerfectlyConsistentWinsAndNegativeForConsistentLosses() {
        assertTrue(Objectives.sqn(listOf(trade(2.0), trade(2.0), trade(2.0))) > 1000.0)
        assertTrue(Objectives.sqn(listOf(trade(-1.0), trade(-1.0), trade(-1.0))) < -1000.0)
    }
}
