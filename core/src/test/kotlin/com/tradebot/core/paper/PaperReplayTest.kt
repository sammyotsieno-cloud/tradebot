package com.tradebot.core.paper

import com.tradebot.core.model.Candle
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PaperReplayTest {

    private val hour = 3_600_000L

    private fun series(n: Int): List<Candle> {
        val rnd = Random(11)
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

    private fun nowAfter(k: Int) = all[k].time + hour

    @Test
    fun replayMatchesRunningTheLiveUpdateOneBarAtATime() {
        val replay = PaperReplay.run(mapOf("EURUSD" to all), settings, 10_000.0, 300)
        assertEquals(300, replay.barsReplayed)

        val live = PaperState(10_000.0)
        PaperSession.update(live, settings, nowAfter(599)) { all.subList(0, 601) }
        assertEquals(all[599].time, live.lastBarTime["EURUSD"])
        for (k in 600..899) {
            PaperSession.update(live, settings, nowAfter(k)) { all.subList(0, minOf(k + 2, all.size)) }
        }

        assertEquals(live.trades, replay.state.trades)
        assertEquals(live.equity, replay.state.equity, 1e-9)
        assertEquals(live.positions, replay.state.positions)
        assertEquals(live.lastBarTime, replay.state.lastBarTime)
        assertEquals(all[899].time, replay.state.lastBarTime["EURUSD"])
    }

    @Test
    fun tooLittleHistoryIsRejected() {
        assertFailsWith<IllegalArgumentException> {
            PaperReplay.run(mapOf("EURUSD" to all), settings, 10_000.0, 890)
        }
    }

    @Test
    fun missingSymbolIsRejected() {
        assertFailsWith<IllegalArgumentException> {
            PaperReplay.run(mapOf("GBPUSD" to all), settings, 10_000.0, 300)
        }
    }
}
