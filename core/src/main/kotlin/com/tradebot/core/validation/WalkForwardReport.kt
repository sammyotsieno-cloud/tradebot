package com.tradebot.core.validation

import java.util.Locale

object WalkForwardReport {

    fun format(r: WalkForwardResult<*>): String {
        val sb = StringBuilder()
        val s = r.outOfSampleStats

        sb.appendLine("WALK-FORWARD RESULT (out-of-sample only)")
        sb.appendLine("Folds: ${r.folds.size}, traded: ${r.tradedFolds}, flat (no edge found): ${r.folds.size - r.tradedFolds}")
        sb.appendLine(String.format(Locale.US, "Trades: %d  Win rate: %.1f%%", s.totalTrades, s.winRate * 100.0))
        sb.appendLine(String.format(Locale.US, "Profit factor: %.2f  Expectancy: %.2f R", s.profitFactor, s.expectancyR))
        sb.appendLine(String.format(Locale.US, "Net profit: %.2f  Return: %.1f%%", s.netProfit, s.returnPct))
        sb.appendLine(String.format(Locale.US, "Max drawdown: %.1f%%  Max losing streak: %d", s.maxDrawdownPct, s.maxConsecutiveLosses))
        sb.appendLine(String.format(Locale.US, "Profitable folds: %.0f%%", r.profitableFoldFraction * 100.0))
        sb.appendLine(
            if (r.efficiency.isNaN()) "Efficiency (OOS/IS expectancy): n/a"
            else String.format(Locale.US, "Efficiency (OOS/IS expectancy): %.2f", r.efficiency)
        )
        sb.appendLine()
        sb.appendLine("PER FOLD")
        for (f in r.folds) {
            val range = "train ${f.trainStart}-${f.trainEnd}, test ${f.testStart}-${f.testEnd}"
            val ts = f.testStats
            if (f.params == null || ts == null) {
                val score = if (f.trainScore.isNaN()) "none" else String.format(Locale.US, "%.2f", f.trainScore)
                sb.appendLine("#${f.foldIndex} $range: FLAT (best train score $score)")
                val d = f.diagnostics
                if (d != null) {
                    sb.appendLine(
                        "    tested ${d.tested}: too few trades ${d.tooFewTrades}, too much drawdown ${d.tooMuchDrawdown}, " +
                            "qualified ${d.qualified} (best qualified score must beat the minimum to trade)"
                    )
                }
            } else {
                sb.appendLine(
                    String.format(
                        Locale.US, "#%d %s: trainScore %.2f, test trades %d, expectancy %.2f R, net %.2f",
                        f.foldIndex, range, f.trainScore, ts.totalTrades, ts.expectancyR, ts.netProfit
                    )
                )
                sb.appendLine("    params: ${f.params}")
            }
        }
        sb.appendLine()
        sb.appendLine("Read this carefully: few folds, few trades, or efficiency far below 1.0 mean the result is not trustworthy.")
        return sb.toString()
    }
}
