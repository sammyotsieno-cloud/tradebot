package com.tradebot.core.validation

import com.tradebot.core.strategy.BreakoutParams
import com.tradebot.core.strategy.BreakoutStrategy
import com.tradebot.core.strategy.ReversionParams
import com.tradebot.core.strategy.ReversionStrategy

/** 48 combinations by default. Keep search spaces small: more combinations means more luck. */
data class BreakoutGrid(
    val channel: List<Int> = listOf(24, 48, 96),
    val trendEma: List<Int> = listOf(100, 200),
    val adxMin: List<Double> = listOf(0.0, 20.0),
    val atrStopMult: List<Double> = listOf(2.0, 3.0),
    val riskReward: List<Double> = listOf(2.0, 3.0)
) {
    fun candidates(base: BreakoutParams = BreakoutParams()): List<Candidate<BreakoutParams>> {
        val out = ArrayList<Candidate<BreakoutParams>>()
        for (ch in channel) for (ema in trendEma) for (adx in adxMin) for (stop in atrStopMult) for (rr in riskReward) {
            val p = base.copy(channel = ch, trendEma = ema, adxMin = adx, atrStopMult = stop, riskReward = rr)
            out.add(Candidate(p, BreakoutStrategy(p)))
        }
        return out
    }
}

/** 32 combinations by default. */
data class ReversionGrid(
    val bbStd: List<Double> = listOf(2.0, 2.5),
    val rsiOversold: List<Double> = listOf(30.0, 40.0),
    val adxMax: List<Double> = listOf(20.0, 30.0),
    val atrStopMult: List<Double> = listOf(1.5, 2.5),
    val riskReward: List<Double> = listOf(1.0, 1.5)
) {
    fun candidates(base: ReversionParams = ReversionParams()): List<Candidate<ReversionParams>> {
        val out = ArrayList<Candidate<ReversionParams>>()
        for (std in bbStd) for (rsi in rsiOversold) for (adx in adxMax) for (stop in atrStopMult) for (rr in riskReward) {
            val p = base.copy(bbStd = std, rsiOversold = rsi, adxMax = adx, atrStopMult = stop, riskReward = rr)
            out.add(Candidate(p, ReversionStrategy(p)))
        }
        return out
    }
}
