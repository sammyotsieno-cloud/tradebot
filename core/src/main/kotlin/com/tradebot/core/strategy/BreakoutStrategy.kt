package com.tradebot.core.strategy

import com.tradebot.core.indicators.Bands
import com.tradebot.core.indicators.Indicators
import com.tradebot.core.model.Candle
import com.tradebot.core.model.Side
import com.tradebot.core.model.Signal

data class BreakoutParams(
    /** Bars in the breakout channel (the previous N bars, excluding the current one). */
    val channel: Int = 48,
    val trendEma: Int = 200,
    val adxPeriod: Int = 14,
    /** 0.0 disables the ADX filter. */
    val adxMin: Double = 0.0,
    val atrPeriod: Int = 14,
    val atrStopMult: Double = 2.0,
    val riskReward: Double = 2.0
) {
    init {
        require(channel >= 2) { "channel must be >= 2" }
        require(trendEma >= 2) { "trendEma must be >= 2" }
        require(atrStopMult > 0.0 && riskReward > 0.0) { "atrStopMult and riskReward must be positive" }
    }
}

/**
 * Donchian-style breakout, trading in the direction of the long-term trend.
 *
 * LONG: close breaks above the highest high of the previous [BreakoutParams.channel] bars, close is
 *       above the trend EMA, and the previous bar had NOT already closed above its own channel
 *       (a fresh breakout, not a continuation).
 * SHORT: mirror image.
 * Stop = atrStopMult * ATR, target = riskReward * stop.
 */
class BreakoutStrategy(val params: BreakoutParams = BreakoutParams()) : Strategy {

    override val name: String = "Breakout"

    override val warmupBars: Int =
        maxOf(params.channel + 1, params.trendEma, 2 * params.adxPeriod, params.atrPeriod)

    override fun prepare(candles: List<Candle>): PreparedStrategy {
        val n = candles.size
        val closes = DoubleArray(n) { candles[it].close }
        val highs = DoubleArray(n) { candles[it].high }
        val lows = DoubleArray(n) { candles[it].low }
        val upper = Bands.highestPrior(highs, params.channel)
        val lower = Bands.lowestPrior(lows, params.channel)
        val trend = Indicators.ema(closes, params.trendEma)
        val adxArr = Indicators.adx(candles, params.adxPeriod)
        val atrArr = Indicators.atr(candles, params.atrPeriod)

        return object : PreparedStrategy {
            override fun signalAt(index: Int): Signal? {
                if (index < 1 || index >= n) return null
                val u = upper[index]
                val l = lower[index]
                val uPrev = upper[index - 1]
                val lPrev = lower[index - 1]
                val t = trend[index]
                val atr = atrArr[index]
                if (u.isNaN() || l.isNaN() || t.isNaN() || atr.isNaN()) return null
                if (params.adxMin > 0.0) {
                    val adx = adxArr[index]
                    if (adx.isNaN() || adx < params.adxMin) return null
                }
                val stopDist = params.atrStopMult * atr
                if (stopDist <= 0.0) return null
                val tpDist = stopDist * params.riskReward
                val close = closes[index]
                val prevClose = closes[index - 1]

                val longFresh = uPrev.isNaN() || prevClose <= uPrev
                val shortFresh = lPrev.isNaN() || prevClose >= lPrev

                if (close > u && close > t && longFresh) return Signal(Side.LONG, stopDist, tpDist)
                if (close < l && close < t && shortFresh) return Signal(Side.SHORT, stopDist, tpDist)
                return null
            }
        }
    }
}
