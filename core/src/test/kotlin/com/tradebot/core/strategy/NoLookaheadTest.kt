package com.tradebot.core.strategy

import com.tradebot.core.model.Candle
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Look-ahead bias silently inflates backtest results. This test proves that the signal at bar i
 * is identical whether or not the future bars exist.
 */
class NoLookaheadTest {

    private fun synthetic(n: Int, seed: Int): List<Candle> {
        val rnd = Random(seed)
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
    fun signalsDoNotChangeWhenFutureBarsAreAdded() {
        // adxMin = 0 so the synthetic series produces enough signals to make the test meaningful
        val strategy = TrendPullbackStrategy(TrendPullbackParams(adxMin = 0.0))
        val all = synthetic(2500, seed = 7)
        val prefixSize = 1500

        val full = strategy.prepare(all)
        val prefix = strategy.prepare(all.subList(0, prefixSize))

        var signalCount = 0
        for (i in 0 until prefixSize) {
            val a = full.signalAt(i)
            val b = prefix.signalAt(i)
            assertEquals(a, b, "Signal differs at bar $i: future data leaked into the strategy")
            if (a != null) signalCount++
        }
        assertTrue(signalCount > 0, "Test series produced no signals, so the check proved nothing")
    }
}
