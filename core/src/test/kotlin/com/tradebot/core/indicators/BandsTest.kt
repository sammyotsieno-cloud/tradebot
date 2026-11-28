package com.tradebot.core.indicators

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BandsTest {

    @Test
    fun smaMatchesHandCalculation() {
        val out = Bands.sma(doubleArrayOf(1.0, 2.0, 3.0, 4.0, 5.0), 3)
        assertTrue(out[0].isNaN())
        assertTrue(out[1].isNaN())
        assertEquals(2.0, out[2], 1e-12)
        assertEquals(3.0, out[3], 1e-12)
        assertEquals(4.0, out[4], 1e-12)
    }

    @Test
    fun bollingerOfTwoPointsUsesPopulationStdDev() {
        // values 1 and 3: mean 2, population sd 1 -> bands at 1 and 3 for k = 1
        val b = Bands.bollinger(doubleArrayOf(1.0, 3.0), 2, 1.0)
        assertTrue(b.mid[0].isNaN())
        assertEquals(2.0, b.mid[1], 1e-12)
        assertEquals(3.0, b.upper[1], 1e-12)
        assertEquals(1.0, b.lower[1], 1e-12)
    }

    @Test
    fun bollingerOfConstantSeriesCollapsesToTheMean() {
        val b = Bands.bollinger(DoubleArray(30) { 5.0 }, 20, 2.0)
        for (i in 19 until 30) {
            assertEquals(5.0, b.upper[i], 1e-12)
            assertEquals(5.0, b.lower[i], 1e-12)
        }
    }

    @Test
    fun priorHighAndLowExcludeTheCurrentBar() {
        val v = doubleArrayOf(1.0, 5.0, 3.0, 4.0)
        val hi = Bands.highestPrior(v, 2)
        val lo = Bands.lowestPrior(v, 2)
        assertTrue(hi[0].isNaN() && hi[1].isNaN())
        assertEquals(5.0, hi[2], 1e-12) // max(1, 5)
        assertEquals(5.0, hi[3], 1e-12) // max(5, 3)
        assertEquals(1.0, lo[2], 1e-12) // min(1, 5)
        assertEquals(3.0, lo[3], 1e-12) // min(5, 3)
    }
}
