package com.tradebot.core.paper

import com.tradebot.core.backtest.BacktestConfig
import com.tradebot.core.model.InstrumentSpec
import com.tradebot.core.model.Side
import com.tradebot.core.validation.PeriodicStrategy
import com.tradebot.core.validation.risingCandles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PaperRunnerTest {

    private val specs = mapOf("TEST" to InstrumentSpec("TEST", pipSize = 1.0))
    private val config = BacktestConfig(spreadPips = 0.0, slippagePips = 0.0)
    private val limits = RiskLimits(100.0, 100.0, 10)
    private val strategy = PeriodicStrategy(5, Side.LONG)
    private val candles = risingCandles(400)

    private fun run(state: PaperState, upTo: Int) = PaperRunner.process(
        state = state,
        candlesBySymbol = mapOf("TEST" to candles.subList(0, upTo)),
        specs = specs,
        strategy = strategy,
        config = config,
        limits = limits,
        windowBars = 1000
    )

    @Test
    fun firstRunOnlyInitialisesAndNeverTradesHistory() {
        val state = PaperState(10_000.0)
        val summary = run(state, 300)

        assertEquals(listOf("TEST"), summary.initialisedSymbols)
        assertEquals(0, summary.barsProcessed)
        assertTrue(state.trades.isEmpty())
        assertEquals(candles[299].time, state.lastBarTime["TEST"])
    }

    @Test
    fun laterRunsProcessOnlyNewBarsAndAreIdempotent() {
        val state = PaperState(10_000.0)
        run(state, 300)

        val second = run(state, 400)
        assertEquals(100, second.barsProcessed)
        assertTrue(state.trades.isNotEmpty(), "expected trades from the new bars")
        assertEquals(candles[399].time, state.lastBarTime["TEST"])

        val tradesAfterSecond = state.trades.size
        val equityAfterSecond = state.equity
        val third = run(state, 400)
        assertEquals(0, third.barsProcessed)
        assertEquals(tradesAfterSecond, state.trades.size)
        assertEquals(equityAfterSecond, state.equity, 0.0)
    }

    @Test
    fun stateSurvivesSavingAndLoadingBetweenRuns() {
        val state = PaperState(10_000.0)
        run(state, 300)
        val reloaded = PaperStateCodec.decode(PaperStateCodec.encode(state))

        val summary = run(reloaded, 400)
        assertEquals(100, summary.barsProcessed)
        assertTrue(reloaded.trades.isNotEmpty())
    }
}
