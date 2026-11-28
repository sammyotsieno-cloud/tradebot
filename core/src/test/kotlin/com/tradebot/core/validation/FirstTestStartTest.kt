package com.tradebot.core.validation

import com.tradebot.core.backtest.BacktestConfig
import com.tradebot.core.model.InstrumentSpec
import com.tradebot.core.model.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class FirstTestStartTest {

    private val spec = InstrumentSpec("TEST", pipSize = 1.0)
    private val bt = BacktestConfig(spreadPips = 0.0, slippagePips = 0.0)
    private val candidates = listOf(
        Candidate("short", PeriodicStrategy(1, Side.SHORT)),
        Candidate("long", PeriodicStrategy(1, Side.LONG))
    )

    @Test
    fun foldsStartAtTheRequestedIndexAndTradeOnlyThere() {
        val cfg = WalkForwardConfig(trainBars = 2000, testBars = 500, minTrainTrades = 5, firstTestStart = 3000)
        val result = WalkForward(spec, bt, cfg).run(risingCandles(5000), candidates)

        assertEquals(4, result.folds.size) // test windows 3000, 3500, 4000, 4500
        assertEquals(1000, result.folds[0].trainStart)
        assertEquals(3000, result.folds[0].testStart)
        assertEquals(5000, result.folds.last().testEnd)
        for (t in result.outOfSampleTrades) {
            assertTrue(t.entryIndex >= 3000, "trade entered at ${t.entryIndex}, before the locked region")
        }
        assertTrue(result.outOfSampleStats.totalTrades > 0)
    }

    @Test
    fun defaultBehaviourIsUnchanged() {
        val cfg = WalkForwardConfig(trainBars = 2000, testBars = 500, minTrainTrades = 5)
        val result = WalkForward(spec, bt, cfg).run(risingCandles(5000), candidates)
        assertEquals(6, result.folds.size)
        assertEquals(0, result.folds[0].trainStart)
    }

    @Test
    fun firstTestStartMustLeaveRoomForTraining() {
        assertFailsWith<IllegalArgumentException> {
            WalkForwardConfig(trainBars = 2000, testBars = 500, firstTestStart = 1500)
        }
    }
}
