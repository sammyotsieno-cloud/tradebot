package com.tradebot.core.indicators

import com.tradebot.core.model.Candle
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IndicatorsTest {

    private fun candle(i: Int, o: Double, h: Double, l: Double, c: Double) =
        Candle(i * 3_600_000L, o, h, l, c)

    @Test
    fun emaMatchesHandCalculation() {
        // period 3: seed = mean(1,2,3) = 2; alpha = 0.5 -> 3.0, 4.0
        val out = Indicators.ema(doubleArrayOf(1.0, 2.0, 3.0, 4.0, 5.0), 3)
        assertTrue(out[0].isNaN())
        assertTrue(out[1].isNaN())
        assertEquals(2.0, out[2], 1e-12)
        assertEquals(3.0, out[3], 1e-12)
        assertEquals(4.0, out[4], 1e-12)
    }

    @Test
    fun emaOfConstantSeriesIsConstant() {
        val out = Indicators.ema(DoubleArray(50) { 7.5 }, 10)
        for (i in 9 until 50) assertEquals(7.5, out[i], 1e-12)
    }

    @Test
    fun rsiOfRisingSeriesIs100() {
        val closes = DoubleArray(30) { (it + 1).toDouble() }
        val out = Indicators.rsi(closes, 14)
        for (i in 0 until 14) assertTrue(out[i].isNaN())
        assertEquals(100.0, out[14], 1e-9)
        assertEquals(100.0, out[29], 1e-9)
    }

    @Test
    fun rsiOfFallingSeriesIs0() {
        val closes = DoubleArray(30) { (30 - it).toDouble() }
        val out = Indicators.rsi(closes, 14)
        assertEquals(0.0, out[14], 1e-9)
        assertEquals(0.0, out[29], 1e-9)
    }

    @Test
    fun atrOfConstantRangeEqualsRange() {
        // high-low = 2 on every bar, close constant -> true range = 2 everywhere
        val candles = List(40) { candle(it, 100.0, 101.0, 99.0, 100.0) }
        val out = Indicators.atr(candles, 14)
        for (i in 0 until 13) assertTrue(out[i].isNaN())
        for (i in 13 until 40) assertEquals(2.0, out[i], 1e-12)
    }

    @Test
    fun adxNeedsWarmupAndStaysInRange() {
        val rnd = Random(42)
        var price = 100.0
        val candles = List(300) { i ->
            val o = price
            val c = o + rnd.nextDouble(-1.0, 1.0)
            price = c
            candle(i, o, maxOf(o, c) + rnd.nextDouble(0.0, 0.5), minOf(o, c) - rnd.nextDouble(0.0, 0.5), c)
        }
        val out = Indicators.adx(candles, 14)
        for (i in 0 until 27) assertTrue(out[i].isNaN(), "index $i should be NaN")
        for (i in 27 until 300) {
            assertTrue(!out[i].isNaN(), "index $i should be valid")
            assertTrue(out[i] in 0.0..100.0, "ADX out of range at $i: ${out[i]}")
        }
    }

    @Test
    fun adxIsMaximalForSteadyTrend() {
        // close = i, high = i + 0.5, low = i - 0.5 -> +DM always 1, -DM always 0 -> DX = 100
        val candles = List(100) { i ->
            candle(i, i - 1.0, i + 0.5, i - 0.5, i.toDouble())
        }
        val out = Indicators.adx(candles, 14)
        assertTrue(out[99] > 99.0, "ADX was ${out[99]}")
    }
}
