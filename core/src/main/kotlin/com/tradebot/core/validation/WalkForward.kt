package com.tradebot.core.validation

import com.tradebot.core.backtest.BacktestConfig
import com.tradebot.core.backtest.Backtester
import com.tradebot.core.backtest.Stats
import com.tradebot.core.backtest.StatsCalculator
import com.tradebot.core.model.Candle
import com.tradebot.core.model.InstrumentSpec
import com.tradebot.core.model.Trade
import kotlin.math.max

data class WalkForwardConfig(
    /** Bars used to choose parameters in each fold. */
    val trainBars: Int = 2000,
    /** Bars traded with the chosen parameters, never seen during selection. */
    val testBars: Int = 500,
    /** Minimum trades a candidate needs in the training window. */
    val minTrainTrades: Int = 20,
    /** Reject candidates whose training drawdown exceeds this. */
    val maxTrainDrawdownPct: Double = 30.0,
    /** The best candidate must beat this SQN in training, otherwise the fold stays flat (no edge found). */
    val minTrainScore: Double = 1.0,
    /**
     * When set, the first test window starts at this candle index (training uses the [trainBars] candles
     * before it). Used to evaluate only a locked hold-out region.
     */
    val firstTestStart: Int? = null
) {
    init {
        require(trainBars >= 100) { "trainBars too small" }
        require(testBars >= 20) { "testBars too small" }
        require(firstTestStart == null || firstTestStart >= trainBars) { "firstTestStart must leave room for trainBars" }
    }
}

/** All index ranges are [start, end) into the original candle list. */
data class FoldResult<P>(
    val foldIndex: Int,
    val trainStart: Int,
    val trainEnd: Int,
    val testStart: Int,
    val testEnd: Int,
    /** Parameters chosen on the training window, or null when no edge was found and the fold stayed flat. */
    val params: P?,
    val trainScore: Double,
    val trainStats: Stats?,
    val testStats: Stats?,
    val testTrades: List<Trade>,
    /** Why candidates were kept or rejected on the training window. */
    val diagnostics: OptimizerDiagnostics? = null
)

data class WalkForwardResult<P>(
    val folds: List<FoldResult<P>>,
    val outOfSampleTrades: List<Trade>,
    val outOfSampleStats: Stats,
    val finalEquity: Double,
    /** Share of traded folds that made money out-of-sample. */
    val profitableFoldFraction: Double,
    /** Out-of-sample expectancy divided by in-sample expectancy. Near 1.0 is healthy, near 0 means overfit. NaN if undefined. */
    val efficiency: Double
) {
    val tradedFolds: Int get() = folds.count { it.params != null }
}

/**
 * Rolling walk-forward analysis.
 *
 * For each fold: pick the best candidate on the training window, then trade ONLY the next unseen
 * window with it. Windows then slide forward by testBars. Equity compounds from fold to fold.
 * Only the stitched-together out-of-sample trades are an honest estimate of live performance.
 */
class WalkForward(
    private val spec: InstrumentSpec,
    private val backtestConfig: BacktestConfig,
    private val config: WalkForwardConfig = WalkForwardConfig()
) {
    fun <P> run(candles: List<Candle>, candidates: List<Candidate<P>>): WalkForwardResult<P> {
        require(candidates.isNotEmpty()) { "No candidates to test" }
        val n = candles.size
        val train = config.trainBars
        val test = config.testBars
        require(n >= train + test) { "Need at least ${train + test} candles, got $n" }

        val optimizer = Optimizer(spec, backtestConfig, config.minTrainTrades, config.maxTrainDrawdownPct)

        var equity = backtestConfig.initialEquity
        val folds = ArrayList<FoldResult<P>>()
        val allTrades = ArrayList<Trade>()
        val curve = ArrayList<Double>()

        var start = config.firstTestStart?.let { it - train } ?: 0
        var foldIndex = 0
        while (start + train + test <= n) {
            val trainStart = start
            val trainEnd = start + train
            val testStart = trainEnd
            val testEnd = testStart + test

            val outcome = optimizer.optimizeDetailed(candles.subList(trainStart, trainEnd), candidates)
            val best = outcome.best

            if (best == null || best.score <= config.minTrainScore) {
                folds.add(
                    FoldResult(
                        foldIndex, trainStart, trainEnd, testStart, testEnd,
                        params = null,
                        trainScore = best?.score ?: Double.NaN,
                        trainStats = best?.stats,
                        testStats = null,
                        testTrades = emptyList(),
                        diagnostics = outcome.diagnostics
                    )
                )
                repeat(test) { curve.add(equity) }
            } else {
                val strategy = best.candidate.strategy
                // Indicators need history. Look back into the past (never the future) so the strategy
                // is warmed up and can act from the first bar of the test window.
                val lookbackStart = max(0, testStart - strategy.warmupBars)
                val slice = candles.subList(lookbackStart, testEnd)
                val result = Backtester(spec, backtestConfig.copy(initialEquity = equity)).run(slice, strategy)

                val localTestStart = testStart - lookbackStart
                val trades = result.trades.map {
                    it.copy(entryIndex = it.entryIndex + lookbackStart, exitIndex = it.exitIndex + lookbackStart)
                }
                val foldCurve = result.equityCurve.copyOfRange(localTestStart, result.equityCurve.size)
                val testStats = StatsCalculator.compute(trades, foldCurve, equity)

                folds.add(
                    FoldResult(
                        foldIndex, trainStart, trainEnd, testStart, testEnd,
                        params = best.candidate.params,
                        trainScore = best.score,
                        trainStats = best.stats,
                        testStats = testStats,
                        testTrades = trades,
                        diagnostics = outcome.diagnostics
                    )
                )
                allTrades.addAll(trades)
                for (v in foldCurve) curve.add(v)
                equity = result.finalEquity
            }

            start += test
            foldIndex++
        }

        val oosStats = StatsCalculator.compute(allTrades, curve.toDoubleArray(), backtestConfig.initialEquity)

        val traded = folds.filter { it.testStats != null }
        val profitable = traded.count { (it.testStats?.netProfit ?: 0.0) > 0.0 }
        val profitableFraction = if (traded.isEmpty()) 0.0 else profitable.toDouble() / traded.size

        val inSampleExpectancy = folds.mapNotNull { it.trainStats?.expectancyR }.takeIf { it.isNotEmpty() }?.average()
        val efficiency = if (inSampleExpectancy != null && inSampleExpectancy > 0.0 && allTrades.isNotEmpty()) {
            oosStats.expectancyR / inSampleExpectancy
        } else {
            Double.NaN
        }

        return WalkForwardResult(folds, allTrades, oosStats, equity, profitableFraction, efficiency)
    }
}
