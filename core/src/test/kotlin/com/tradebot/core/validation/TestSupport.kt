package com.tradebot.core.validation

import com.tradebot.core.model.Candle
import com.tradebot.core.model.Side
import com.tradebot.core.model.Signal
import com.tradebot.core.strategy.PreparedStrategy
import com.tradebot.core.strategy.Strategy

/** Emits a signal on every bar whose index is a multiple of [every]. Stop 1.0, target 2.0. */
class PeriodicStrategy(private val every: Int, private val side: Side) : Strategy {
    override val name = "Periodic"
    override val warmupBars = 0
    override fun prepare(candles: List<Candle>) = object : PreparedStrategy {
        override fun signalAt(index: Int): Signal? =
            if (index % every == 0) Signal(side, 1.0, 2.0) else null
    }
}

/**
 * Steadily rising market (+0.5 per bar, tiny wicks).
 * Longs hit their 2.0 target (+2R). Shorts get stopped out (-1R). Fully predictable by design.
 */
fun risingCandles(n: Int, step: Double = 0.5): List<Candle> {
    var prev = 100.0
    return List(n) { i ->
        val c = 100.0 + step * (i + 1)
        val o = prev
        prev = c
        Candle(i * 3_600_000L, o, c + 0.1, o - 0.1, c)
    }
}
