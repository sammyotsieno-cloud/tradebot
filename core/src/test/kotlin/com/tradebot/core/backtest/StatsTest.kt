package com.tradebot.core.backtest

import com.tradebot.core.model.ExitReason
import com.tradebot.core.model.Side
import com.tradebot.core.model.Trade
import kotlin.test.Test
import kotlin.test.assertEquals

class StatsTest {

    private fun trade(pnl: Double, r: Double) = Trade(
        side = Side.LONG, entryIndex = 0, exitIndex = 1, entryTime = 0, exitTime = 1,
        entryPrice = 100.0, exitPrice = 100.0, units = 1.0, pnl = pnl, rMultiple = r,
        exitReason = ExitReason.TAKE_PROFIT
    )

    @Test
    fun computesCoreMetrics() {
        val trades = listOf(trade(200.0, 2.0), trade(-100.0, -1.0), trade(-100.0, -1.0))
        val s = StatsCalculator.compute(trades, doubleArrayOf(10_200.0, 10_100.0, 10_000.0), 10_000.0)
        assertEquals(3, s.totalTrades)
        assertEquals(1, s.wins)
        assertEquals(2, s.losses)
        assertEquals(1.0 / 3.0, s.winRate, 1e-12)
        assertEquals(0.0, s.netProfit, 1e-9)
        assertEquals(1.0, s.profitFactor, 1e-12)
        assertEquals(0.0, s.expectancyR, 1e-12)
        assertEquals(200.0, s.avgWin, 1e-9)
        assertEquals(-100.0, s.avgLoss, 1e-9)
        assertEquals(2, s.maxConsecutiveLosses)
    }

    @Test
    fun maxDrawdownIsPeakToTrough() {
        val s = StatsCalculator.compute(emptyList(), doubleArrayOf(100.0, 110.0, 99.0, 105.0), 100.0)
        assertEquals(10.0, s.maxDrawdownPct, 1e-9) // (110 - 99) / 110
    }

    @Test
    fun noLossesGivesInfiniteProfitFactor() {
        val s = StatsCalculator.compute(listOf(trade(50.0, 1.0)), doubleArrayOf(10_050.0), 10_000.0)
        assertEquals(Double.POSITIVE_INFINITY, s.profitFactor)
    }
}
