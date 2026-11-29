package com.tradebot.core.paper

import com.tradebot.core.backtest.BacktestConfig
import com.tradebot.core.backtest.Backtester
import com.tradebot.core.model.Candle
import com.tradebot.core.model.ExitReason
import com.tradebot.core.model.InstrumentSpec
import com.tradebot.core.model.Side
import com.tradebot.core.strategy.BreakoutParams
import com.tradebot.core.strategy.BreakoutStrategy
import com.tradebot.core.validation.PeriodicStrategy
import com.tradebot.core.validation.risingCandles
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PaperAccountTest {

    private fun synthetic(n: Int): List<Candle> {
        val rnd = Random(7)
        var prevClose = 100.0
        return List(n) { i ->
            val c = 100.0 + 0.02 * i + 3.0 * sin(i / 15.0) + rnd.nextDouble(-0.3, 0.3)
            val o = prevClose
            val h = max(o, c) + rnd.nextDouble(0.0, 0.2)
            val l = min(o, c) - rnd.nextDouble(0.0, 0.2)
            prevClose = c
            Candle(i * 3_600_000L, o, h, l, c)
        }
    }

    /** The most important test of the paper engine: it must trade exactly like the backtester. */
    @Test
    fun paperEngineReproducesTheBacktestExactly() {
        val candles = synthetic(1500)
        val spec = InstrumentSpec("TEST", pipSize = 0.01)
        val config = BacktestConfig()
        val strategy = BreakoutStrategy(BreakoutParams(channel = 20, trendEma = 50, adxMin = 0.0))

        val backtest = Backtester(spec, config).run(candles, strategy)
        val expected = backtest.trades.filter { it.exitReason != ExitReason.END_OF_DATA }
        assertTrue(expected.size >= 10, "only ${expected.size} backtest trades, the comparison proves too little")

        val state = PaperState(config.initialEquity)
        val account = PaperAccount(state, mapOf("TEST" to spec), config, RiskLimits(100.0, 100.0, 10))
        for (i in candles.indices) {
            account.onBar("TEST", strategy, candles.subList(0, i + 1))
        }

        assertEquals(expected.size, state.trades.size)
        for (k in expected.indices) {
            val e = expected[k]
            val a = state.trades[k]
            assertEquals(e.side, a.side, "trade $k side")
            assertEquals(e.entryTime, a.entryTime, "trade $k entry time")
            assertEquals(e.exitTime, a.exitTime, "trade $k exit time")
            assertEquals(e.exitReason, a.exitReason, "trade $k exit reason")
            assertEquals(e.entryPrice, a.entryPrice, 1e-9, "trade $k entry price")
            assertEquals(e.exitPrice, a.exitPrice, 1e-9, "trade $k exit price")
            assertEquals(e.units, a.units, 1e-9, "trade $k units")
            assertEquals(e.pnl, a.pnl, 1e-6, "trade $k pnl")
        }
        val closedAtEndOfData = backtest.trades.filter { it.exitReason == ExitReason.END_OF_DATA }.sumOf { it.pnl }
        assertEquals(backtest.finalEquity - closedAtEndOfData, state.equity, 1e-6)
    }

    @Test
    fun killSwitchHaltsTradingAfterALargeDrawdown() {
        val spec = InstrumentSpec("TEST", pipSize = 1.0)
        val config = BacktestConfig(spreadPips = 0.0, slippagePips = 0.0)
        val candles = risingCandles(300)
        val strategy = PeriodicStrategy(1, Side.SHORT) // shorting a steady rise loses every time
        val state = PaperState(config.initialEquity)
        val account = PaperAccount(state, mapOf("TEST" to spec), config, RiskLimits(100.0, 2.0, 3))

        for (i in candles.indices) account.onBar("TEST", strategy, candles.subList(0, i + 1))

        assertTrue(state.halted, "the kill switch should have tripped")
        assertTrue(state.haltReason.isNotEmpty())
        assertTrue(state.trades.isNotEmpty())
        assertTrue(state.trades.size <= 4, "trading continued after the kill switch: ${state.trades.size} trades")
        assertTrue(state.pending.isEmpty(), "no new orders may be placed once halted")
    }

    @Test
    fun dailyLossLimitIgnoresSignalsForTheRestOfTheDay() {
        val spec = InstrumentSpec("TEST", pipSize = 1.0)
        val config = BacktestConfig(spreadPips = 0.0, slippagePips = 0.0)
        val candles = risingCandles(300)
        val strategy = PeriodicStrategy(1, Side.SHORT)
        val state = PaperState(config.initialEquity)
        val account = PaperAccount(state, mapOf("TEST" to spec), config, RiskLimits(0.5, 100.0, 3))

        for (i in candles.indices) account.onBar("TEST", strategy, candles.subList(0, i + 1))

        assertTrue(state.trades.isNotEmpty())
        assertTrue(state.events.any { it.contains("daily loss limit") }, "expected a daily-loss event")
        assertTrue(!state.halted, "a daily limit is not the permanent kill switch")
    }
}
