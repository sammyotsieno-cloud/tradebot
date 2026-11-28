package com.tradebot.core.backtest

import com.tradebot.core.model.Candle
import com.tradebot.core.model.ExitReason
import com.tradebot.core.model.InstrumentSpec
import com.tradebot.core.model.Side
import com.tradebot.core.model.Signal
import com.tradebot.core.strategy.PreparedStrategy
import com.tradebot.core.strategy.Strategy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BacktesterTest {

    /** Emits exactly one signal, at bar [at]. */
    private class OneShot(
        private val at: Int,
        private val side: Side = Side.LONG,
        private val stop: Double = 1.0,
        private val tp: Double = 2.0
    ) : Strategy {
        override val name = "OneShot"
        override val warmupBars = 0
        override fun prepare(candles: List<Candle>) = object : PreparedStrategy {
            override fun signalAt(index: Int): Signal? =
                if (index == at) Signal(side, stop, tp) else null
        }
    }

    private fun bar(i: Int, o: Double, h: Double, l: Double, c: Double) =
        Candle(i * 3_600_000L, o, h, l, c)

    private fun flat(i: Int, p: Double = 100.0) = bar(i, p, p, p, p)

    /** Bars 0..6 flat at 100 (signal at 5, fill at open of 6), then [bar7], then a flat bar 8. */
    private fun scenario(bar7: Candle): List<Candle> =
        (0..6).map { flat(it) } + bar7 + flat(8, bar7.close)

    private val zeroCost = BacktestConfig(
        initialEquity = 10_000.0,
        riskPerTrade = 0.01,
        spreadPips = 0.0,
        slippagePips = 0.0
    )
    private val spec = InstrumentSpec("TEST", pipSize = 1.0)

    @Test
    fun longStopLossLosesExactlyOneR() {
        val candles = scenario(bar(7, 100.0, 100.0, 98.5, 99.0))
        val r = Backtester(spec, zeroCost).run(candles, OneShot(at = 5))
        assertEquals(1, r.trades.size)
        val t = r.trades[0]
        assertEquals(ExitReason.STOP_LOSS, t.exitReason)
        assertEquals(6, t.entryIndex)
        assertEquals(100.0, t.units, 1e-9)
        assertEquals(-100.0, t.pnl, 1e-6)
        assertEquals(-1.0, t.rMultiple, 1e-9)
        assertEquals(9_900.0, r.finalEquity, 1e-6)
        assertEquals(9_900.0, r.equityCurve.last(), 1e-6)
    }

    @Test
    fun longTakeProfitWinsTwoR() {
        val candles = scenario(bar(7, 100.0, 102.5, 99.5, 102.0))
        val r = Backtester(spec, zeroCost).run(candles, OneShot(at = 5))
        val t = r.trades.single()
        assertEquals(ExitReason.TAKE_PROFIT, t.exitReason)
        assertEquals(200.0, t.pnl, 1e-6)
        assertEquals(2.0, t.rMultiple, 1e-9)
    }

    @Test
    fun stopWinsWhenBothLevelsTouchedInSameBar() {
        val candles = scenario(bar(7, 100.0, 103.0, 98.0, 100.0))
        val r = Backtester(spec, zeroCost).run(candles, OneShot(at = 5))
        assertEquals(ExitReason.STOP_LOSS, r.trades.single().exitReason)
        assertEquals(-100.0, r.trades.single().pnl, 1e-6)
    }

    @Test
    fun gapThroughStopFillsAtGapOpen() {
        val candles = scenario(bar(7, 98.0, 98.5, 97.5, 98.0))
        val r = Backtester(spec, zeroCost).run(candles, OneShot(at = 5))
        val t = r.trades.single()
        assertEquals(98.0, t.exitPrice, 1e-9)
        assertEquals(-200.0, t.pnl, 1e-6)
        assertEquals(-2.0, t.rMultiple, 1e-9)
    }

    @Test
    fun shortTakeProfitMirrorsLong() {
        val candles = scenario(bar(7, 100.0, 100.5, 97.5, 98.0))
        val r = Backtester(spec, zeroCost).run(candles, OneShot(at = 5, side = Side.SHORT))
        val t = r.trades.single()
        assertEquals(ExitReason.TAKE_PROFIT, t.exitReason)
        assertEquals(200.0, t.pnl, 1e-6)
    }

    @Test
    fun spreadIsChargedOnEntryAndExit() {
        // pip 0.1, spread 2 pips = 0.2 -> half = 0.1. Entry 100.1, stop level 99.1, exit fill 99.0.
        val costSpec = InstrumentSpec("TEST", pipSize = 0.1)
        val cfg = zeroCost.copy(spreadPips = 2.0)
        val candles = scenario(bar(7, 100.0, 100.0, 98.5, 99.0))
        val t = Backtester(costSpec, cfg).run(candles, OneShot(at = 5)).trades.single()
        assertEquals(100.1, t.entryPrice, 1e-9)
        assertEquals(99.0, t.exitPrice, 1e-9)
        assertEquals(-110.0, t.pnl, 1e-6)
    }

    @Test
    fun signalIsSkippedWhenCostsEatTheStop() {
        val costSpec = InstrumentSpec("TEST", pipSize = 0.1)
        val cfg = zeroCost.copy(spreadPips = 10.0) // spread = 1.0 -> 100% of a 1.0 stop
        val candles = scenario(bar(7, 100.0, 100.0, 98.5, 99.0))
        val r = Backtester(costSpec, cfg).run(candles, OneShot(at = 5))
        assertTrue(r.trades.isEmpty())
    }

    @Test
    fun signalOnFinalBarNeverTrades() {
        val candles = (0..9).map { flat(it) }
        val r = Backtester(spec, zeroCost).run(candles, OneShot(at = 9))
        assertTrue(r.trades.isEmpty())
    }

    @Test
    fun openPositionIsClosedAtEndOfData() {
        val candles = (0..7).map { flat(it) }
        val t = Backtester(spec, zeroCost).run(candles, OneShot(at = 5)).trades.single()
        assertEquals(ExitReason.END_OF_DATA, t.exitReason)
        assertEquals(7, t.exitIndex)
        assertEquals(0.0, t.pnl, 1e-9)
    }

    @Test
    fun timeStopClosesStaleTrades() {
        val candles = (0..12).map { flat(it) }
        val cfg = zeroCost.copy(maxBarsInTrade = 2)
        val t = Backtester(spec, cfg).run(candles, OneShot(at = 5)).trades.single()
        assertEquals(ExitReason.TIME_STOP, t.exitReason)
        assertEquals(8, t.exitIndex) // entered at 6, held 2 bars
    }
}
