package com.tradebot.core.validation

import java.util.Locale

/** Combines the out-of-sample trades of several instruments into one verdict. */
object PooledReport {

    fun format(strategyName: String, results: List<Pair<String, WalkForwardResult<*>>>): String {
        val sb = StringBuilder()
        sb.appendLine("POOLED OUT-OF-SAMPLE RESULT: $strategyName across ${results.size} instrument(s)")
        sb.appendLine()
        sb.appendLine(String.format(Locale.US, "%-10s %6s %8s %8s %8s %8s", "Pair", "Trades", "Expect.R", "PF", "MaxDD%", "TradedF"))
        for ((name, r) in results) {
            val s = r.outOfSampleStats
            sb.appendLine(
                String.format(
                    Locale.US, "%-10s %6d %8.2f %8.2f %8.1f %5d/%d",
                    name, s.totalTrades, s.expectancyR, s.profitFactor, s.maxDrawdownPct, r.tradedFolds, r.folds.size
                )
            )
        }

        val rs = results.flatMap { it.second.outOfSampleTrades }.map { it.rMultiple }.toDoubleArray()
        sb.appendLine()
        if (rs.isEmpty()) {
            sb.appendLine("No out-of-sample trades at all: no edge was found on any instrument.")
            return sb.toString()
        }

        val wins = rs.filter { it > 0.0 }
        val losses = rs.filter { it < 0.0 }
        val grossLoss = -losses.sum()
        val pf = if (grossLoss > 0.0) wins.sum() / grossLoss else Double.POSITIVE_INFINITY
        sb.appendLine(
            String.format(
                Locale.US, "Pooled: %d trades, win rate %.1f%%, profit factor %.2f, expectancy %.3f R",
                rs.size, wins.size * 100.0 / rs.size, pf, rs.average()
            )
        )

        val bs = Bootstrap.expectancy(rs)
        if (bs == null) {
            sb.appendLine("Too few trades for a confidence interval.")
        } else {
            sb.appendLine(
                String.format(
                    Locale.US, "%.0f%% confidence interval for expectancy: %.3f R to %.3f R",
                    bs.confidence * 100.0, bs.lowerR, bs.upperR
                )
            )
            sb.appendLine(
                String.format(
                    Locale.US, "Chance the true expectancy is zero or negative (bootstrap): %.1f%%", bs.probNotPositive * 100.0
                )
            )
            val verdict = when {
                rs.size < 100 -> "TOO FEW TRADES: fewer than 100 out-of-sample trades, so treat this as inconclusive."
                bs.lowerR > 0.0 -> "The interval is above zero. Promising, but it does NOT account for having tried several strategies and pairs. Confirm on new data before trusting it."
                bs.upperR < 0.0 -> "The interval is below zero: this strategy loses money on this data."
                else -> "The interval includes zero: no demonstrated edge."
            }
            sb.appendLine(verdict)
        }
        sb.appendLine()
        sb.appendLine("Caution: every extra strategy, pair or setting you try makes a lucky result more likely.")
        return sb.toString()
    }
}
