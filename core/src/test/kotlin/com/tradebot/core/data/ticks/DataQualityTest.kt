package com.tradebot.core.data.ticks

import com.tradebot.core.model.Candle
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DataQualityTest {

    private val hour = 3_600_000L
    private val friday20 = 1_704_484_800_000L // 2024-01-05 20:00 UTC
    private val sunday22 = 1_704_664_800_000L // 2024-01-07 22:00 UTC
    private val monday14 = 1_704_722_400_000L // 2024-01-08 14:00 UTC

    private fun bar(time: Long, ticks: Int = 10, flat: Boolean = false): ImportedBar {
        val high = if (flat) 1.1 else 1.1002
        val low = if (flat) 1.1 else 1.0998
        return ImportedBar(time, 1.1, high, low, 1.1, ticks, ticks * 0.0001, 0.0003, time, time + 1)
    }

    @Test
    fun findsGapsButNotWeekends() {
        val bars = ArrayList<ImportedBar>()
        bars.add(bar(friday20, flat = true))
        bars.add(bar(friday20 + hour))
        for (k in 0..12) bars.add(bar(sunday22 + k * hour, ticks = if (k == 3) 3 else 10))
        bars.add(bar(monday14)) // 11:00, 12:00 and 13:00 are missing after Monday 10:00

        val r = DataQuality.analyze(bars, Timeframe.H1, 0.0001)
        assertEquals(16, r.bars)
        assertEquals(1, r.weekendGaps)
        assertEquals(1, r.gaps.size)
        assertEquals(3L, r.gaps[0].missingBars)
        assertEquals(3L, r.missingBars)
        assertEquals(1, r.flatBars)
        assertEquals(1, r.thinBars)
        assertTrue(r.hasSpread)
        assertEquals(1.0, r.spreadMeanPips, 1e-6)
        assertEquals(1.0, r.spreadMedianPips, 1e-6)
        assertNotNull(r.hourlyMeanPips)
        assertEquals(1.0, r.hourlyMeanPips!![22], 1e-6)
    }

    @Test
    fun plainCandlesHaveNoSpreadInformation() {
        val bars = listOf(ImportedBar(friday20, 1.1, 1.2, 1.0, 1.1, 0, 0.0, 0.0, friday20, friday20))
        val r = DataQuality.analyze(bars, Timeframe.H1, 0.0001)
        assertEquals(false, r.hasSpread)
        assertNull(r.hourlyMeanPips)
        assertTrue(DataQuality.format("x.csv", Timeframe.H1, r).contains("no spread information"))
    }

    @Test
    fun reportTextMentionsSuggestedCosts() {
        val bars = (0..30).map { bar(sunday22 + it * hour) }
        val text = DataQuality.format("EURUSD_h1.csv", Timeframe.H1, DataQuality.analyze(bars, Timeframe.H1, 0.0001))
        assertTrue(text.contains("--spread 1.0"))
        assertTrue(text.contains("Verdict"))
    }

    @Test
    fun comparisonFindsAClockShift() {
        val closes = DoubleArray(200) { 1.1 + 0.0001 * ((it * 7919) % 100) / 10.0 }
        val a = List(200) { Candle(it * hour, closes[it], closes[it], closes[it], closes[it]) }
        // B holds A's value one hour later.
        val b = List(200) { Candle((it + 1) * hour, closes[it], closes[it], closes[it], closes[it]) }
        val r = CandleCompare.compare(a, b, 0.0001, hour)!!
        assertEquals(1, r.bestShiftBars)
        assertEquals(0.0, r.meanAbsPips, 1e-6)
        assertEquals(1.0, r.returnCorrelation, 1e-9)
    }

    @Test
    fun comparisonMeasuresBias() {
        // Jumpy, unpredictable prices (seeded), so only the true alignment matches the planted 2 pip offset.
        val rnd = Random(5)
        val closes = DoubleArray(200) { 1.1 + 0.001 * rnd.nextDouble() }
        val a = List(200) { Candle(it * hour, closes[it], closes[it], closes[it], closes[it]) }
        val b = List(200) { Candle(it * hour, closes[it] + 0.0002, closes[it] + 0.0002, closes[it] + 0.0002, closes[it] + 0.0002) }
        val r = CandleCompare.compare(a, b, 0.0001, hour)!!
        assertEquals(0, r.bestShiftBars)
        assertEquals(2.0, r.meanAbsPips, 1e-6)
        assertEquals(-2.0, r.biasPips, 1e-6)
    }

    @Test
    fun comparisonNeedsOverlap() {
        val a = List(10) { Candle(it * hour, 1.0, 1.0, 1.0, 1.0) }
        assertNull(CandleCompare.compare(a, a, 0.0001, hour))
    }
}
