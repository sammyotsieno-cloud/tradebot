package com.tradebot.core.validation

import com.tradebot.core.backtest.BacktestConfig
import com.tradebot.core.backtest.Backtester
import com.tradebot.core.backtest.Stats
import com.tradebot.core.model.Candle
import com.tradebot.core.model.InstrumentSpec
import com.tradebot.core.strategy.Strategy

/** One parameter set ([params]) together with the strategy instance built from it. */
data class Candidate<P>(val params: P, val strategy: Strategy)

data class OptimizationResult<P>(
    val candidate: Candidate<P>,
    val score: Double,
    val stats: Stats
)

/**
 * Brute-force search over a SMALL list of candidates on ONE data window.
 * Candidates with too few trades or too much drawdown are rejected, because a high score
 * built on a handful of trades or a near-wipeout is almost certainly luck.
 */
class Optimizer(
    private val spec: InstrumentSpec,
    private val config: BacktestConfig,
    private val minTrades: Int = 20,
    private val maxDrawdownPct: Double = 30.0
) {
    fun <P> optimize(candles: List<Candle>, candidates: List<Candidate<P>>): OptimizationResult<P>? {
        val backtester = Backtester(spec, config)
        var best: OptimizationResult<P>? = null
        for (candidate in candidates) {
            val result = backtester.run(candles, candidate.strategy)
            val stats = result.stats
            if (stats.totalTrades < minTrades) continue
            if (stats.maxDrawdownPct > maxDrawdownPct) continue
            val score = Objectives.sqn(result.trades)
            val current = best
            if (current == null || score > current.score) {
                best = OptimizationResult(candidate, score, stats)
            }
        }
        return best
    }
}
