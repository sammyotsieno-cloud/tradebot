package com.tradebot.core.validation

import com.tradebot.core.strategy.BreakoutStrategy
import com.tradebot.core.strategy.ReversionStrategy
import com.tradebot.core.strategy.Strategy
import com.tradebot.core.strategy.TrendPullbackStrategy

/** One place that knows every strategy by name, so the command line and the app stay in step. */
object StrategyCatalog {

    val names: List<String> = listOf("trend", "breakout", "reversion")

    fun defaultStrategy(name: String): Strategy = when (name) {
        "trend" -> TrendPullbackStrategy()
        "breakout" -> BreakoutStrategy()
        "reversion" -> ReversionStrategy()
        else -> throw IllegalArgumentException("Unknown strategy '$name'. Use trend, breakout or reversion.")
    }

    fun grid(name: String): List<Candidate<Any>> = when (name) {
        "trend" -> TrendPullbackGrid().candidates().map { Candidate<Any>(it.params, it.strategy) }
        "breakout" -> BreakoutGrid().candidates().map { Candidate<Any>(it.params, it.strategy) }
        "reversion" -> ReversionGrid().candidates().map { Candidate<Any>(it.params, it.strategy) }
        else -> throw IllegalArgumentException("Unknown strategy '$name'. Use trend, breakout or reversion.")
    }

    fun description(name: String): String = when (name) {
        "trend" -> "Trend pullback: buys dips in an uptrend and sells rallies in a downtrend."
        "breakout" -> "Breakout: trades a break of the recent high or low, in the direction of the long-term trend."
        "reversion" -> "Range reversion: fades stretched moves, only when the market is not trending."
        else -> ""
    }
}
