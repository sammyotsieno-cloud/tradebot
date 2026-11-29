package com.tradebot.core.paper

import com.tradebot.core.model.Candle
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PaperSessionTest {

    private val hour = 3_600_000L

    private fun series(n: Int): List<Candle> {
        val rnd = Random(7)
        var prevClose = 1.0
        return List(n) { i ->
            val c = 1.0 + 0.001 * (0.02 * i + 3.0 * sin(i / 15.0) + rnd.nextDouble(-0.3, 0.3))
            val o = prevClose
            val h = max(o, c) + rnd.nextDouble(0.0, 0.0002)
            val l = min(o, c) - rnd.nextDouble(0.0, 0.0002)
            prevClose = c
            Candle(i * hour, o, h, l, c)
        }
    }

    private val all = series(900)
    private val settings = PaperSettings(
        strategy = "breakout",
        symbols = listOf("EURUSD"),
        interval = "1h",
        spreadPips = 1.0,
        slippagePips = 0.2,
        limits = RiskLimits(100.0, 100.0, 5)
    )

    /** Simulates a clock where candles up to index [k] have closed and candle k+1 is still forming. */
    private fun nowAfter(k: Int) = all[k].time + hour

    @Test
    fun firstUpdateInitialisesThenLaterUpdatesProcessNewBars() {
        val state = PaperState(10_000.0)

        val first = PaperSession.update(state, settings, nowAfter(600)) { all.subList(0, 602) }
        assertEquals(listOf("EURUSD"), first.initialisedSymbols)
        assertEquals(0, first.barsProcessed)
        assertEquals(all[600].time, state.lastBarTime["EURUSD"])

        val second = PaperSession.update(state, settings, nowAfter(899)) { all }
        assertEquals(299, second.barsProcessed)
        assertEquals(all[899].time, state.lastBarTime["EURUSD"])

        val repeat = PaperSession.update(state, settings, nowAfter(899)) { all }
        assertEquals(0, repeat.barsProcessed)
    }

    @Test
    fun aFailedFetchLeavesTheAccountUntouched() {
        val state = PaperState(10_000.0)
        assertFailsWith<IllegalStateException> {
            PaperSession.update(state, settings, nowAfter(600)) { emptyList() }
        }
        assertTrue(state.lastBarTime.isEmpty())
    }

    @Test
    fun unknownStrategyIsRejectedBeforeAnythingHappens() {
        val state = PaperState(10_000.0)
        assertFailsWith<IllegalArgumentException> {
            PaperSession.update(state, settings.copy(strategy = "magic"), nowAfter(600)) { all }
        }
        assertTrue(state.lastBarTime.isEmpty())
    }

    @Test
    fun dollarBasePairsGetAnApproximateConversionRate() {
        val specs = PaperSession.specsFor(mapOf("USDJPY" to listOf(Candle(0, 150.0, 151.0, 149.0, 150.0)), "EURUSD" to all))
        assertEquals(0.01, specs.getValue("USDJPY").pipSize, 0.0)
        assertEquals(1.0 / 150.0, specs.getValue("USDJPY").quoteToAccountRate, 1e-12)
        assertEquals(0.0001, specs.getValue("EURUSD").pipSize, 0.0)
        assertEquals(1.0, specs.getValue("EURUSD").quoteToAccountRate, 0.0)
    }
}
