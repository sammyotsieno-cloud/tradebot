package com.tradebot.core.observe

import com.tradebot.core.model.Candle
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class MarketObserverTest {

    private val hour = 3_600_000L
    private val pip = 0.0001

    /** Monday 2024-01-01 00:00 UTC. Every series starts here, so bar i has hour-of-day i % 24. */
    private val start = 1_704_067_200_000L

    /** A tiny fixed random generator, so the tests give the same numbers on every machine. */
    private class Lcg(var state: Long) {
        fun centered(): Double {
            state = state * 6364136223846793005L + 1442695040888963407L
            return (state ushr 33).toDouble() / 2147483648.0 * 2.0 - 1.0
        }
    }

    /** Builds hourly candles whose move in pips comes from [move] (bar number, hour of day, previous move, noise). */
    private fun series(n: Int, seed: Long, move: (Int, Int, Double, Double) -> Double): List<Candle> {
        val rng = Lcg(seed)
        var price = 1.1
        var prev = 0.0
        return List(n) { i ->
            val noise = rng.centered() * 5.0
            val mv = move(i, i % 24, prev, noise)
            val o = price
            val c = o + mv * pip
            val hi = max(o, c) + 0.5 * pip
            val lo = min(o, c) - 0.5 * pip
            price = c
            prev = mv
            Candle(start + i * hour, o, hi, lo, c)
        }
    }

    @Test
    fun aPlantedHourIsFoundAndRolloverHoursAreLeftOut() {
        val candles = series(4800, 7L) { _, h, _, noise -> noise + if (h == 14) 3.0 else 0.0 }
        val r = MarketObserver.observe(candles, pip, 1.3)
        val hit = r.worthALook.first { it.name == "14:00 UTC bars" }
        assertTrue(hit.meaning.startsWith("Buy"))
        assertTrue(hit.edgePips > 2.0 && hit.edgePips < 4.0)
        assertTrue(hit.bothHalvesAgree)
        assertEquals(setOf(21, 22), r.rolloverHours)
        assertTrue(r.findings.none { it.name.startsWith("21:00") || it.name.startsWith("22:00") })
    }

    @Test
    fun pureNoiseHasNothingWorthALook() {
        val candles = series(6000, 99L) { _, _, _, noise -> noise }
        val r = MarketObserver.observe(candles, pip, 1.3)
        assertTrue(r.findings.size >= 20, "many patterns should have been tested, got ${r.findings.size}")
        assertTrue(r.worthALook.isEmpty(), "found: " + r.worthALook.joinToString { it.name })
    }

    @Test
    fun continuingMovesAreDetected() {
        val candles = series(5000, 3L) { _, _, prev, noise -> 0.5 * prev + noise }
        val r = MarketObserver.observe(candles, pip, 1.3)
        val f = r.findings.first { it.group == "Follow-through" && it.name == "1-hour moves" }
        assertTrue(f.meaning.contains("same direction"))
        assertTrue(f.tStat > 3.0)
        assertTrue(f.bothHalvesAgree)
    }

    @Test
    fun tooFewCandlesAreRejected() {
        val candles = series(100, 1L) { _, _, _, noise -> noise }
        assertFailsWith<IllegalArgumentException> { MarketObserver.observe(candles, pip, 1.3) }
    }

    @Test
    fun theReportIsWrittenInPlainWords() {
        val candles = series(3000, 5L) { _, _, _, noise -> noise }
        val r = MarketObserver.observe(candles, pip, 1.3)
        val text = ObservationFormat.format("TEST.csv", r, 20.0)
        assertTrue(text.contains("MARKET OBSERVATION: TEST.csv"))
        assertTrue(text.contains("WORTH A CLOSER LOOK"))
        assertTrue(text.contains("VERDICT"))
        assertTrue(text.contains("1-hour bars"))
        assertEquals("1-hour", MarketObserver.duration(hour))
        assertEquals("4-hour", MarketObserver.duration(4 * hour))
        assertEquals("1-day", MarketObserver.duration(24 * hour))
    }
}
