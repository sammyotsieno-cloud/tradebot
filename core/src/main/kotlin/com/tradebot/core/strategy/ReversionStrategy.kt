package com.tradebot.core.strategy

import com.tradebot.core.indicators.Bands
import com.tradebot.core.indicators.Indicators
import com.tradebot.core.model.Candle
import com.tradebot.core.model.Side
import com.tradebot.core.model.Signal

data class ReversionParams(
    val bbPeriod: Int = 20,
    val bbStd: Double = 2.0,
    val rsiPeriod: Int = 14,
    /** Long needs RSI at or below this on the previous bar. Short mirrors it: 100 - rsiOversold. */
    val rsiOversold: Double = 30.0,
    val adxPeriod: Int = 14,
    /** Only trade when ADX is BELOW this value, i.e. the market is ranging, not trending. */
    val adxMax: Double = 25.0,
    val atrPeriod: Int = 14,
    val atrStopMult: Double = 2.0,
    val riskReward: Double = 1.0
) {
    init {
        require(bbPeriod >= 2) { "bbPeriod must be >= 2" }
        require(bbStd > 0.0) { "bbStd must be positive" }
        require(atrStopMult > 0.0 && riskReward > 0.0) { "atrStopMult and riskReward must be positive" }
    }
}

/**
 * Range reversion, only in low-ADX (ranging) markets.
 *
 * LONG: the previous close was BELOW the lower Bollinger band with RSI oversold, and the current
 *       close has come back inside the band (reversal confirmed).
 * SHORT: mirror image at the upper band.
 * Stop = atrStopMult * ATR, target = riskReward * stop.
 */
class ReversionStrategy(val params: ReversionParams = ReversionParams()) : Strategy {

    override val name: String = "Reversion"

    override val warmupBars: Int =
        maxOf(params.bbPeriod, params.rsiPeriod + 1, 2 * params.adxPeriod, params.atrPeriod)

    override fun prepare(candles: List<Candle>): PreparedStrategy {
        val n = candles.size
        val closes = DoubleArray(n) { candles[it].close }
        val bb = Bands.bollinger(closes, params.bbPeriod, params.bbStd)
        val rsiArr = Indicators.rsi(closes, params.rsiPeriod)
        val adxArr = Indicators.adx(candles, params.adxPeriod)
        val atrArr = Indicators.atr(candles, params.atrPeriod)

        return object : PreparedStrategy {
            override fun signalAt(index: Int): Signal? {
                if (index < 1 || index >= n) return null
                val lo = bb.lower[index]
                val up = bb.upper[index]
                val loPrev = bb.lower[index - 1]
                val upPrev = bb.upper[index - 1]
                val rsiPrev = rsiArr[index - 1]
                val adx = adxArr[index]
                val atr = atrArr[index]
                if (lo.isNaN() || up.isNaN() || loPrev.isNaN() || upPrev.isNaN() ||
                    rsiPrev.isNaN() || adx.isNaN() || atr.isNaN()
                ) return null

                if (adx >= params.adxMax) return null
                val stopDist = params.atrStopMult * atr
                if (stopDist <= 0.0) return null
                val tpDist = stopDist * params.riskReward
                val close = closes[index]
                val prevClose = closes[index - 1]

                if (prevClose < loPrev && close >= lo && rsiPrev <= params.rsiOversold) {
                    return Signal(Side.LONG, stopDist, tpDist)
                }
                if (prevClose > upPrev && close <= up && rsiPrev >= 100.0 - params.rsiOversold) {
                    return Signal(Side.SHORT, stopDist, tpDist)
                }
                return null
            }
        }
    }
}
