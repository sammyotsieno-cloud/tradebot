package com.tradebot.cli

import com.tradebot.core.model.Candle
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Synthetic price series for sanity checks. Never use these to judge a real strategy. */
object DemoData {

    /** Drifting sine wave with noise: contains a learnable pattern, so the strategy should find an edge. */
    fun trending(n: Int): List<Candle> {
        val rnd = Random(7)
        var prevClose = 1.0
        return List(n) { i ->
            val c = 1.0 + 0.001 * (0.02 * i + 3.0 * sin(i / 15.0) + rnd.nextDouble(-0.3, 0.3))
            val o = prevClose
            val h = max(o, c) + rnd.nextDouble(0.0, 0.0002)
            val l = min(o, c) - rnd.nextDouble(0.0, 0.0002)
            prevClose = c
            Candle(i * 3_600_000L, o, h, l, c)
        }
    }

    /**
     * Pure random walk: there is NOTHING to learn here. A trustworthy pipeline must NOT show a
     * profitable out-of-sample result on this data. If it does, something is leaking or lucky.
     */
    fun randomWalk(n: Int): List<Candle> {
        val rnd = Random(11)
        var prevClose = 1.0
        return List(n) { i ->
            val c = prevClose + rnd.nextDouble(-0.0008, 0.0008)
            val o = prevClose
            val h = max(o, c) + rnd.nextDouble(0.0, 0.0003)
            val l = min(o, c) - rnd.nextDouble(0.0, 0.0003)
            prevClose = c
            Candle(i * 3_600_000L, o, h, l, c)
        }
    }
}
