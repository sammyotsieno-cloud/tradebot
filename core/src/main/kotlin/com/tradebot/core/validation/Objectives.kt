package com.tradebot.core.validation

import com.tradebot.core.model.Trade
import kotlin.math.max
import kotlin.math.sqrt

object Objectives {

    /**
     * System Quality Number: mean(R) / stdDev(R) * sqrt(trades).
     * Rewards consistency AND sample size, so a lucky handful of trades cannot score highly.
     * Rough guide: below 1.0 is noise, 1.6 to 2.0 is decent, above 2.5 is strong.
     * Returns 0.0 for fewer than 2 trades.
     */
    fun sqn(trades: List<Trade>): Double {
        val n = trades.size
        if (n < 2) return 0.0
        val mean = trades.sumOf { it.rMultiple } / n
        val variance = trades.sumOf { (it.rMultiple - mean) * (it.rMultiple - mean) } / (n - 1)
        val std = max(sqrt(variance), 1e-6)
        return mean / std * sqrt(n.toDouble())
    }
}
