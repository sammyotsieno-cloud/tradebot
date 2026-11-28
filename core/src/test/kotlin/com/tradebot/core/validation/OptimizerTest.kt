package com.tradebot.core.validation

import com.tradebot.core.backtest.BacktestConfig
import com.tradebot.core.model.InstrumentSpec
import com.tradebot.core.model.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class OptimizerTest {

    private val spec = InstrumentSpec("TEST", pipSize = 1.0)
    private val config = BacktestConfig(spreadPips = 0.0, slippagePips = 0.0)
    private val candidates = listOf(
        Candidate("short", PeriodicStrategy(1, Side.SHORT)),
        Candidate("long", PeriodicStrategy(1, Side.LONG))
    )

    @Test
    fun picksTheCandidateThatActuallyWins() {
        val best = Optimizer(spec, config, minTrades = 5, maxDrawdownPct = 100.0)
            .optimize(risingCandles(1000), candidates)
        assertNotNull(best)
        assertEquals("long", best.candidate.params)
    }

    @Test
    fun rejectsCandidatesWithTooFewTrades() {
        val best = Optimizer(spec, config, minTrades = 100_000, maxDrawdownPct = 100.0)
            .optimize(risingCandles(1000), candidates)
        assertNull(best)
    }

    @Test
    fun rejectsCandidatesWithTooMuchDrawdown() {
        // Only the losing short candidate is offered; it bleeds more than 30%
        val onlyShort = listOf(Candidate("short", PeriodicStrategy(1, Side.SHORT)))
        val best = Optimizer(spec, config, minTrades = 5, maxDrawdownPct = 30.0)
            .optimize(risingCandles(1000), onlyShort)
        assertNull(best)
    }
}
