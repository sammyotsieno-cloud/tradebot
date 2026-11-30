package com.tradebot.core.observe

import com.tradebot.core.model.Candle
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WeekdayRuleTest {

    private val hour = 3_600_000L
    private val pip = 0.0001

    /** Monday 2024-01-01 00:00 UTC. */
    private val start = 1_704_067_200_000L

    private class Lcg(var state: Long) {
        fun centered(): Double {
            state = state * 6364136223846793005L + 1442695040888963407L
            return (state ushr 33).toDouble() / 2147483648.0 * 2.0 - 1.0
        }
    }

    /** Hourly candles for 500 days. Bar i belongs to day i / 24, and day 0 is a Monday. [drift] adds pips per hour on that weekday (1 = Monday). */
    private fun series(seed: Long, driftDay: Int, driftPipsPerHour: Double): List<Candle> {
        val rng = Lcg(seed)
        var price = 1.1
        return List(500 * 24) { i ->
            val dow = (i / 24) % 7 + 1
            val mv = rng.centered() * 5.0 + if (dow == driftDay) driftPipsPerHour else 0.0
            val o = price
            val c = o + mv * pip
            price = c
            Candle(start + i * hour, o, max(o, c) + 0.5 * pip, min(o, c) - 0.5 * pip, c)
        }
    }

    @Test
    fun aRealMondayEffectPassesAllFourChecks() {
        val r = WeekdayRule.run(series(11L, 1, 0.3), pip, 1, true, 1.3)
        assertEquals("Monday", r.dayName)
        assertTrue(r.trades in 65..75, "trades ${r.trades}")
        assertTrue(r.meanPips > 4.0 && r.meanPips < 10.0, "mean ${r.meanPips}")
        assertTrue(r.beatsCost && r.reliable && r.everyYearPositive && r.beatsOtherDays)
        assertTrue(r.passed)
        assertEquals(listOf(2024, 2025), r.byYear.map { it.year })
    }

    @Test
    fun noEffectFailsAndSellingTheSameEffectFails() {
        val none = WeekdayRule.run(series(21L, 1, 0.0), pip, 1, true, 1.3)
        assertFalse(none.passed)
        val wrongWay = WeekdayRule.run(series(11L, 1, 0.3), pip, 1, false, 1.3)
        assertTrue(wrongWay.meanPips < 0.0)
        assertFalse(wrongWay.passed)
    }

    @Test
    fun anEffectSmallerThanTheCostFails() {
        // 0.05 pips an hour is 1.2 pips a day, below the 1.3 pip cost.
        val r = WeekdayRule.run(series(11L, 1, 0.05), pip, 1, true, 1.3)
        assertFalse(r.beatsCost)
        assertFalse(r.passed)
    }

    @Test
    fun badInputsAreRejected() {
        val data = series(5L, 1, 0.0)
        assertFailsWith<IllegalArgumentException> { WeekdayRule.run(data, pip, 6, true, 1.3) }
        assertFailsWith<IllegalArgumentException> { WeekdayRule.run(data.take(24 * 20), pip, 1, true, 1.3) }
    }

    @Test
    fun theReportStatesTheRuleAndTheVerdict() {
        val r = WeekdayRule.run(series(11L, 1, 0.3), pip, 1, true, 1.3)
        val text = WeekdayRule.format("TEST.csv", 12000, "2024-01-01", "2025-05-14", r, 2.0)
        assertTrue(text.contains("PRE-REGISTERED RULE TEST: TEST.csv"))
        assertTrue(text.contains("BUY at the start of every Monday"))
        assertTrue(text.contains("[PASS] the average beats the trading cost"))
        assertTrue(text.contains("PASSED."))
        val failed = WeekdayRule.format("TEST.csv", 12000, "2024-01-01", "2025-05-14", WeekdayRule.run(series(21L, 1, 0.0), pip, 1, true, 1.3), 2.0)
        assertTrue(failed.contains("FAILED."))
    }
}
