package com.tradebot.core.validation

import com.tradebot.core.strategy.TrendPullbackParams
import com.tradebot.core.strategy.TrendPullbackStrategy

/**
 * A deliberately SMALL search space (64 combinations by default). The more combinations you try,
 * the more likely the "best" one is just luck, so only widen this if you have a good reason.
 * The short RSI trigger always mirrors the long one (100 - long).
 */
data class TrendPullbackGrid(
    val emaFast: List<Int> = listOf(30, 50),
    val emaSlow: List<Int> = listOf(150, 200),
    val adxMin: List<Double> = listOf(15.0, 25.0),
    val rsiLongTrigger: List<Double> = listOf(35.0, 45.0),
    val atrStopMult: List<Double> = listOf(1.5, 2.0),
    val riskReward: List<Double> = listOf(1.5, 2.5)
) {
    fun candidates(base: TrendPullbackParams = TrendPullbackParams()): List<Candidate<TrendPullbackParams>> {
        val out = ArrayList<Candidate<TrendPullbackParams>>()
        for (fast in emaFast) for (slow in emaSlow) {
            if (fast >= slow) continue
            for (adx in adxMin) for (rsi in rsiLongTrigger) for (stop in atrStopMult) for (rr in riskReward) {
                val params = base.copy(
                    emaFast = fast,
                    emaSlow = slow,
                    adxMin = adx,
                    rsiLongTrigger = rsi,
                    rsiShortTrigger = 100.0 - rsi,
                    atrStopMult = stop,
                    riskReward = rr
                )
                out.add(Candidate(params, TrendPullbackStrategy(params)))
            }
        }
        return out
    }
}
