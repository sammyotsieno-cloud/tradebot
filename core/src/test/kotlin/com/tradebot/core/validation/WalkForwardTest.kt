package com.tradebot.core.validation

import com.tradebot.core.backtest.BacktestConfig
import com.tradebot.core.model.Candle
import com.tradebot.core.model.InstrumentSpec
import com.tradebot.core.model.Side
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WalkForwardTest {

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

    @Test
    fun foldBoundariesNeverOverlapAndTradesStayInsideTheTestWindow() {
        val spec = InstrumentSpec("TEST", pipSize = 1.0)
        val bt = BacktestConfig(spreadPips = 0.0, slippagePips = 0.0)
        val cfg = WalkForwardConfig(trainBars = 2000, testBars = 500, minTrainTrades = 5, minTrainScore = 1.0)
        val candidates = listOf(
            Candidate("short", PeriodicStrategy(1, Side.SHORT)),
            Candidate("long", PeriodicStrategy(1, Side.LONG))
        )

        val result = WalkForward(spec, bt, cfg).run(risingCandles(5000), candidates)

        assertEquals(6, result.folds.size)
        assertEquals(0, result.folds[0].trainStart)
        assertEquals(2000, result.folds[0].trainEnd)
        assertEquals(2000, result.folds[0].testStart)
        assertEquals(2500, result.folds[0].testEnd)
        assertEquals(5000, result.folds.last().testEnd)

        var tradeCount = 0
        for (f in result.folds) {
            assertEquals(f.trainEnd, f.testStart, "train and test windows must touch but never overlap")
            assertEquals("long", f.params)
            for (t in f.testTrades) {
                assertTrue(t.entryIndex >= f.testStart, "entry ${t.entryIndex} before test window ${f.testStart}")
                assertTrue(t.exitIndex <= f.testEnd - 1, "exit ${t.exitIndex} after test window ${f.testEnd}")
            }
            tradeCount += f.testTrades.size
        }
        assertEquals(tradeCount, result.outOfSampleStats.totalTrades)
        assertTrue(result.outOfSampleStats.expectancyR > 1.9, "expectancy was ${result.outOfSampleStats.expectancyR}")
        assertEquals(1.0, result.profitableFoldFraction, 1e-12)
    }

    @Test
    fun foldStaysFlatWhenNothingBeatsTheScoreThreshold() {
        val spec = InstrumentSpec("TEST", pipSize = 1.0)
        val bt = BacktestConfig(spreadPips = 0.0, slippagePips = 0.0)
        val cfg = WalkForwardConfig(trainBars = 2000, testBars = 500, minTrainTrades = 5)
        val onlyShort = listOf(Candidate("short", PeriodicStrategy(1, Side.SHORT)))

        val result = WalkForward(spec, bt, cfg).run(risingCandles(3000), onlyShort)

        assertEquals(2, result.folds.size)
        assertEquals(0, result.tradedFolds)
        assertEquals(0, result.outOfSampleStats.totalTrades)
        assertEquals(bt.initialEquity, result.finalEquity, 1e-9)
    }

    /**
     * The strongest leakage check: adding future data must not change any earlier fold.
     * If parameter choice or trading for fold k ever peeked past its own window, this fails.
     */
    @Test
    fun earlierFoldsAreIdenticalWhenFutureDataIsAdded() {
        val spec = InstrumentSpec("TEST", pipSize = 0.01)
        val bt = BacktestConfig()
        val cfg = WalkForwardConfig(
            trainBars = 1500, testBars = 500,
            minTrainTrades = 3, maxTrainDrawdownPct = 100.0, minTrainScore = -1_000_000.0
        )
        val candidates = TrendPullbackGrid().candidates()
        val all = synthetic(6000)

        val full = WalkForward(spec, bt, cfg).run(all, candidates)
        val prefix = WalkForward(spec, bt, cfg).run(all.subList(0, 4500), candidates)

        assertEquals(6, prefix.folds.size)
        assertTrue(prefix.tradedFolds > 0, "prefix run never traded, so the check proves nothing")
        for (i in prefix.folds.indices) {
            val a = prefix.folds[i]
            val b = full.folds[i]
            assertEquals(a.params, b.params, "fold $i chose different parameters once future data existed")
            // boxed comparison on purpose: it treats NaN (a flat fold) as equal to NaN
            assertEquals<Double>(a.trainScore, b.trainScore, "fold $i train score changed")
            assertEquals(a.testTrades, b.testTrades, "fold $i test trades changed")
        }
    }
}
