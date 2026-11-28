package com.tradebot.core.validation

import com.tradebot.core.backtest.BacktestConfig
import com.tradebot.core.model.InstrumentSpec
import com.tradebot.core.model.Side
import kotlin.test.Test
import kotlin.test.assertEquals

class StrategyGridsTest {

    @Test
    fun breakoutGridHasFortyEightCandidates() {
        assertEquals(48, BreakoutGrid().candidates().size)
    }

    @Test
    fun reversionGridHasThirtyTwoCandidates() {
        assertEquals(32, ReversionGrid().candidates().size)
    }

    @Test
    fun optimizerDiagnosticsAddUp() {
        val spec = InstrumentSpec("TEST", pipSize = 1.0)
        val config = BacktestConfig(spreadPips = 0.0, slippagePips = 0.0)
        val candidates = listOf(
            Candidate("short", PeriodicStrategy(1, Side.SHORT)),
            Candidate("long", PeriodicStrategy(1, Side.LONG))
        )
        val candles = risingCandles(1000)

        val strict = Optimizer(spec, config, minTrades = 100_000, maxDrawdownPct = 100.0)
            .optimizeDetailed(candles, candidates)
        assertEquals(2, strict.diagnostics.tested)
        assertEquals(2, strict.diagnostics.tooFewTrades)
        assertEquals(0, strict.diagnostics.qualified)

        val ddLimited = Optimizer(spec, config, minTrades = 5, maxDrawdownPct = 30.0)
            .optimizeDetailed(candles, candidates)
        assertEquals(1, ddLimited.diagnostics.tooMuchDrawdown)
        assertEquals(1, ddLimited.diagnostics.qualified)
        assertEquals("long", ddLimited.best?.candidate?.params)
        val d = ddLimited.diagnostics
        assertEquals(d.tested, d.tooFewTrades + d.tooMuchDrawdown + d.qualified)
    }
}
