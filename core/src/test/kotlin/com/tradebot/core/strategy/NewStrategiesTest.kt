package com.tradebot.core.strategy

import com.tradebot.core.model.Candle
import com.tradebot.core.model.Side
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NewStrategiesTest {

    private fun candle(i: Int, o: Double, h: Double, l: Double, c: Double) =
        Candle(i * 3_600_000L, o, h, l, c)

    private fun fromCloses(closes: List<Double>): List<Candle> {
        var prev = 100.0
        return closes.mapIndexed { i, c ->
            val o = prev
            prev = c
            candle(i, o, max(o, c) + 0.1, min(o, c) - 0.1, c)
        }
    }

    private fun synthetic(n: Int, seed: Int): List<Candle> {
        val rnd = Random(seed)
        var prevClose = 100.0
        return List(n) { i ->
            val c = 100.0 + 0.02 * i + 3.0 * sin(i / 15.0) + rnd.nextDouble(-0.3, 0.3)
            val o = prevClose
            val h = max(o, c) + rnd.nextDouble(0.0, 0.2)
            val l = min(o, c) - rnd.nextDouble(0.0, 0.2)
            prevClose = c
            candle(i, o, h, l, c)
        }
    }

    @Test
    fun breakoutSignalsLongOnFreshUpsideBreakout() {
        val candles = List(60) { candle(it, 100.0, 100.5, 99.5, 100.0) } +
            candle(60, 100.0, 102.2, 100.0, 102.0) +
            List(5) { candle(61 + it, 102.0, 102.1, 101.9, 102.0) }
        val prepared = BreakoutStrategy(BreakoutParams(channel = 20, trendEma = 50)).prepare(candles)

        for (i in 0 until 60) assertNull(prepared.signalAt(i), "unexpected signal at $i")
        val s = assertNotNull(prepared.signalAt(60))
        assertEquals(Side.LONG, s.side)
        // ATR(14) at bar 60 = (13 * 1.0 + 2.2) / 14, stop = 2.0 * ATR, target = 2.0 * stop
        val atr = (13.0 * 1.0 + 2.2) / 14.0
        assertEquals(2.0 * atr, s.stopDistance, 1e-9)
        assertEquals(4.0 * atr, s.takeProfitDistance, 1e-9)
        // later bars stay inside the new channel, so no continuation signals
        for (i in 61 until 66) assertNull(prepared.signalAt(i), "unexpected signal at $i")
    }

    @Test
    fun reversionSignalsLongWhenPriceReturnsInsideTheLowerBand() {
        val closes = List(60) { if (it % 2 == 0) 100.0 else 100.4 } + listOf(98.0, 99.5, 99.9, 100.0)
        val candles = fromCloses(closes)
        val params = ReversionParams(bbStd = 2.0, rsiOversold = 40.0, adxMax = 100.0)
        val prepared = ReversionStrategy(params).prepare(candles)

        for (i in candles.indices) {
            if (i == 61) continue
            assertNull(prepared.signalAt(i), "unexpected signal at $i")
        }
        val s = assertNotNull(prepared.signalAt(61))
        assertEquals(Side.LONG, s.side)
        assertEquals(1.0 * s.stopDistance, s.takeProfitDistance, 1e-9) // riskReward defaults to 1.0
    }

    private fun assertNoLookahead(strategy: Strategy, minSignals: Int) {
        val all = synthetic(2500, seed = 7)
        val prefixSize = 1500
        val full = strategy.prepare(all)
        val prefix = strategy.prepare(all.subList(0, prefixSize))
        var count = 0
        for (i in 0 until prefixSize) {
            val a = full.signalAt(i)
            val b = prefix.signalAt(i)
            assertEquals(a, b, "${strategy.name}: signal differs at bar $i, future data leaked")
            if (a != null) count++
        }
        assertTrue(count >= minSignals, "${strategy.name}: only $count signals, the check proves too little")
    }

    @Test
    fun breakoutHasNoLookahead() {
        assertNoLookahead(BreakoutStrategy(BreakoutParams(channel = 20, trendEma = 50, adxMin = 0.0)), 20)
    }

    @Test
    fun reversionHasNoLookahead() {
        val params = ReversionParams(bbStd = 1.0, rsiOversold = 45.0, adxMax = 100.0)
        assertNoLookahead(ReversionStrategy(params), 20)
    }
}
