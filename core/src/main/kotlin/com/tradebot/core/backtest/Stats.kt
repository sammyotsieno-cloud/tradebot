package com.tradebot.core.backtest

import com.tradebot.core.model.Trade

data class Stats(
    val totalTrades: Int,
    val wins: Int,
    val losses: Int,
    val winRate: Double,
    val netProfit: Double,
    val returnPct: Double,
    val profitFactor: Double,
    val expectancyR: Double,
    val avgWin: Double,
    val avgLoss: Double,
    val maxDrawdownPct: Double,
    val maxConsecutiveLosses: Int
)

object StatsCalculator {

    fun compute(trades: List<Trade>, equityCurve: DoubleArray, initialEquity: Double): Stats {
        val wins = trades.filter { it.pnl > 0.0 }
        val losses = trades.filter { it.pnl < 0.0 }
        val grossWin = wins.sumOf { it.pnl }
        val grossLoss = -losses.sumOf { it.pnl }
        val net = trades.sumOf { it.pnl }

        val profitFactor = when {
            grossLoss > 0.0 -> grossWin / grossLoss
            grossWin > 0.0 -> Double.POSITIVE_INFINITY
            else -> 0.0
        }

        var peak = initialEquity
        var maxDd = 0.0
        for (e in equityCurve) {
            if (e > peak) peak = e
            if (peak > 0.0) {
                val dd = (peak - e) / peak
                if (dd > maxDd) maxDd = dd
            }
        }

        var streak = 0
        var maxStreak = 0
        for (t in trades) {
            if (t.pnl < 0.0) {
                streak++
                if (streak > maxStreak) maxStreak = streak
            } else {
                streak = 0
            }
        }

        return Stats(
            totalTrades = trades.size,
            wins = wins.size,
            losses = losses.size,
            winRate = if (trades.isEmpty()) 0.0 else wins.size.toDouble() / trades.size,
            netProfit = net,
            returnPct = if (initialEquity > 0.0) net / initialEquity * 100.0 else 0.0,
            profitFactor = profitFactor,
            expectancyR = if (trades.isEmpty()) 0.0 else trades.sumOf { it.rMultiple } / trades.size,
            avgWin = if (wins.isEmpty()) 0.0 else grossWin / wins.size,
            avgLoss = if (losses.isEmpty()) 0.0 else -grossLoss / losses.size,
            maxDrawdownPct = maxDd * 100.0,
            maxConsecutiveLosses = maxStreak
        )
    }
}
