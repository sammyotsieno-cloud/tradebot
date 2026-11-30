package com.tradebot.core.data.ticks

import kotlin.test.Test
import kotlin.test.assertEquals

class TickAggregatorTest {

    private val t0 = 1_704_189_600_000L // 2024-01-02 10:00 UTC
    private val hour = 3_600_000L

    @Test
    fun buildsMidPriceCandlesWithSpread() {
        val agg = TickAggregator(Timeframe.H1)
        agg.add(t0 + 1000, 1.1000, 1.1002)
        agg.add(t0 + 2000, 1.1010, 1.1012)
        agg.add(t0 + 3000, 1.0990, 1.0992)
        agg.add(t0 + 4000, 1.1004, 1.1006)
        agg.add(t0 + hour + 1, 1.1005, 1.1007)
        val bars = agg.finish()

        assertEquals(2, bars.size)
        val b = bars[0]
        assertEquals(t0, b.time)
        assertEquals(1.1001, b.open, 1e-9)
        assertEquals(1.1011, b.high, 1e-9)
        assertEquals(1.0991, b.low, 1e-9)
        assertEquals(1.1005, b.close, 1e-9)
        assertEquals(4, b.ticks)
        assertEquals(0.0002, b.avgSpread, 1e-9)
        assertEquals(t0 + 1000, b.firstTick)
        assertEquals(t0 + 4000, b.lastTick)
        assertEquals(t0 + hour, bars[1].time)
        assertEquals(1, bars[1].ticks)
    }

    @Test
    fun badTicksAreCountedAndDropped() {
        val agg = TickAggregator(Timeframe.H1)
        agg.add(t0 + 1000, 1.1000, 1.1002)
        agg.add(t0 + 2000, 1.2000, 1.1000)      // bid above ask
        agg.add(t0 + 3000, 0.0, 1.1000)         // zero price
        agg.add(t0 + hour + 1000, 1.1000, 1.1002)
        agg.add(t0 + 5000, 1.1000, 1.1002)      // belongs to an hour that is already finished
        val bars = agg.finish()
        assertEquals(1, agg.crossed.toInt())
        assertEquals(1, agg.invalid.toInt())
        assertEquals(1, agg.late.toInt())
        assertEquals(2, bars.size)
        assertEquals(1, bars[0].ticks)
    }

    @Test
    fun smallDisorderInsideACandleStillGivesTheRightOpenAndClose() {
        val agg = TickAggregator(Timeframe.H1)
        agg.add(t0 + 5000, 1.1010, 1.1012)
        agg.add(t0 + 500, 1.1000, 1.1002) // earlier tick arrives late
        val b = agg.finish().single()
        assertEquals(1.1001, b.open, 1e-9)
        assertEquals(1.1011, b.close, 1e-9)
        assertEquals(t0 + 500, b.firstTick)
        assertEquals(t0 + 5000, b.lastTick)
    }

    @Test
    fun fourHourCandlesAlignToUtc() {
        val agg = TickAggregator(Timeframe.H4)
        agg.add(1_704_153_600_000L + 5 * hour + 30 * 60_000L, 1.1, 1.1002) // 05:30 UTC
        assertEquals(1_704_168_000_000L, agg.finish().single().time)      // 04:00 UTC
    }

    @Test
    fun dailyCandlesStartAtFiveInTheAfternoonNewYork() {
        // Winter: 17:00 New York is 22:00 UTC.
        val winter = TickAggregator(Timeframe.D1)
        winter.add(1_704_232_799_000L, 1.1, 1.1002) // 2024-01-02 21:59:59 UTC
        winter.add(1_704_232_800_000L, 1.1, 1.1002) // 2024-01-02 22:00:00 UTC
        val w = winter.finish()
        assertEquals(listOf(1_704_146_400_000L, 1_704_232_800_000L), w.map { it.time })

        // Summer: 17:00 New York is 21:00 UTC.
        val summer = TickAggregator(Timeframe.D1)
        summer.add(1_719_953_999_000L, 1.1, 1.1002) // 2024-07-02 20:59:59 UTC
        summer.add(1_719_954_000_000L, 1.1, 1.1002) // 2024-07-02 21:00:00 UTC
        val s = summer.finish()
        assertEquals(listOf(1_719_867_600_000L, 1_719_954_000_000L), s.map { it.time })
    }

    @Test
    fun ticksOfTheSameDayShareOneDailyCandle() {
        val agg = TickAggregator(Timeframe.D1)
        agg.add(t0, 1.1, 1.1002)
        agg.add(t0 + 5 * hour, 1.2, 1.2002)
        assertEquals(1, agg.finish().size)
    }

    @Test
    fun bigJumpsAreCountedButKept() {
        val agg = TickAggregator(Timeframe.H1)
        agg.add(t0 + 1000, 1.1000, 1.1002)
        agg.add(t0 + 2000, 1.1100, 1.1102) // about 0.9 percent
        val b = agg.finish().single()
        assertEquals(1, agg.jumps.toInt())
        assertEquals(2, b.ticks)
    }
}
