package com.tradebot.core.strategy

import com.tradebot.core.indicators.Indicators
import com.tradebot.core.model.Candle
import com.tradebot.core.model.Side
import com.tradebot.core.model.Signal

/** Strategy output for one bar. MUST only use candles[0..index] (no look-ahead). */
interface PreparedStrategy {
    fun signalAt(index: Int): Signal?
}

interface Strategy {
    val name: String

    /** Bars needed before the first signal can be trusted. */
    val warmupBars: Int

    /** Precompute indicators once for a candle series. */
    fun prepare(candles: List<Candle>): PreparedStrategy
}

data class TrendPullbackParams(
    val emaFast: Int = 50,
    val emaSlow: Int = 200,
    val adxPeriod: Int = 14,
    val adxMin: Double = 20.0,
    val rsiPeriod: Int = 14,
    val rsiLongTrigger: Double = 40.0,
    val rsiShortTrigger: Double = 60.0,
    val atrPeriod: Int = 14,
    val atrStopMult: Double = 1.5,
    val riskReward: Double = 2.0
) {
    init {
        require(emaFast < emaSlow) { "emaFast must be < emaSlow" }
        require(atrStopMult > 0.0) { "atrStopMult must be positive" }
        require(riskReward > 0.0) { "riskReward must be positive" }
    }
}

/**
 * Trend-pullback swing strategy intended for H1-H4.
 *
 * LONG: EMA fast > EMA slow, close > EMA slow, ADX >= adxMin, and RSI crosses back UP through
 *       rsiLongTrigger (a pullback inside an uptrend has just ended).
 * SHORT: mirror image.
 * Stop = atrStopMult * ATR, target = riskReward * stop.
 */
class TrendPullbackStrategy(val params: TrendPullbackParams = TrendPullbackParams()) : Strategy {

    override val name: String = "TrendPullback"

    override val warmupBars: Int =
        maxOf(params.emaSlow, 2 * params.adxPeriod, params.rsiPeriod + 1, params.atrPeriod)

    override fun prepare(candles: List<Candle>): PreparedStrategy {
        val closes = DoubleArray(candles.size) { candles[it].close }
        val fast = Indicators.ema(closes, params.emaFast)
        val slow = Indicators.ema(closes, params.emaSlow)
        val rsiArr = Indicators.rsi(closes, params.rsiPeriod)
        val adxArr = Indicators.adx(candles, params.adxPeriod)
        val atrArr = Indicators.atr(candles, params.atrPeriod)

        return object : PreparedStrategy {
            override fun signalAt(index: Int): Signal? {
                if (index < 1 || index >= candles.size) return null
                val f = fast[index]
                val s = slow[index]
                val r = rsiArr[index]
                val prevR = rsiArr[index - 1]
                val adx = adxArr[index]
                val atr = atrArr[index]
                if (f.isNaN() || s.isNaN() || r.isNaN() || prevR.isNaN() || adx.isNaN() || atr.isNaN()) return null

                if (adx < params.adxMin) return null
                val stopDist = params.atrStopMult * atr
                if (stopDist <= 0.0) return null
                val tpDist = stopDist * params.riskReward
                val close = closes[index]

                val uptrend = f > s && close > s
                val downtrend = f < s && close < s

                if (uptrend && prevR < params.rsiLongTrigger && r >= params.rsiLongTrigger) {
                    return Signal(Side.LONG, stopDist, tpDist)
                }
                if (downtrend && prevR > params.rsiShortTrigger && r <= params.rsiShortTrigger) {
                    return Signal(Side.SHORT, stopDist, tpDist)
                }
                return null
            }
        }
    }
}
