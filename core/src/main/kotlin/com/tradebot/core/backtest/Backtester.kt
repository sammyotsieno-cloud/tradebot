package com.tradebot.core.backtest

import com.tradebot.core.model.Candle
import com.tradebot.core.model.ExitReason
import com.tradebot.core.model.InstrumentSpec
import com.tradebot.core.model.Side
import com.tradebot.core.model.Signal
import com.tradebot.core.model.Trade
import com.tradebot.core.risk.PositionSizer
import com.tradebot.core.strategy.Strategy

data class BacktestConfig(
    val initialEquity: Double = 10_000.0,
    /** Fraction of equity risked per trade, e.g. 0.01 = 1%. */
    val riskPerTrade: Double = 0.01,
    val spreadPips: Double = 1.0,
    /** Extra adverse slippage per market order (entries, stop-outs, time stops). */
    val slippagePips: Double = 0.2,
    val maxLeverage: Double = 20.0,
    /** Close a trade after this many bars if neither stop nor target was hit. */
    val maxBarsInTrade: Int = 100,
    /** Skip a signal when round-trip cost exceeds this fraction of the stop distance. */
    val maxCostToStop: Double = 0.25
) {
    init {
        require(initialEquity > 0.0)
        require(riskPerTrade in 0.0..0.2) { "riskPerTrade should be a fraction like 0.01" }
        require(spreadPips >= 0.0 && slippagePips >= 0.0)
        require(maxBarsInTrade >= 1)
    }
}

data class BacktestResult(
    val trades: List<Trade>,
    val equityCurve: DoubleArray,
    val stats: Stats,
    val finalEquity: Double
)

/**
 * Bar-based backtester with deliberately pessimistic assumptions:
 *  - Signals are generated at the CLOSE of bar i and filled at the OPEN of bar i+1.
 *  - Prices are mids; longs pay half the spread on the way in and out, shorts likewise.
 *  - If stop and target are both touched in the same bar, the STOP is assumed to hit first.
 *  - Gaps through the stop fill at the gap open, not at the stop price.
 *  - One position per instrument at a time.
 */
class Backtester(
    private val spec: InstrumentSpec,
    private val config: BacktestConfig = BacktestConfig()
) {
    private val half = config.spreadPips * spec.pipSize / 2.0
    private val slip = config.slippagePips * spec.pipSize

    private class OpenPosition(
        val side: Side,
        val entryIndex: Int,
        val entryTime: Long,
        val entryPrice: Double,
        val units: Double,
        val stopPrice: Double,
        val targetPrice: Double,
        val stopDistance: Double
    )

    private class Exit(val price: Double, val reason: ExitReason)

    fun run(candles: List<Candle>, strategy: Strategy): BacktestResult {
        require(candles.isNotEmpty()) { "No candles" }
        val n = candles.size
        val prepared = strategy.prepare(candles)

        var equity = config.initialEquity
        val curve = DoubleArray(n)
        val trades = ArrayList<Trade>()
        var pending: Signal? = null
        var pos: OpenPosition? = null

        for (i in 0 until n) {
            val bar = candles[i]

            // 1) Fill the order created on the previous bar's close.
            val order = pending
            pending = null
            if (order != null && pos == null) {
                pos = openPosition(order, bar, i, equity)
            }

            // 2) Manage the open position on this bar (entry bar included).
            val cur = pos
            if (cur != null) {
                val exit = checkExit(cur, bar, i)
                if (exit != null) {
                    val t = closeTrade(cur, i, bar.time, exit)
                    equity += t.pnl
                    trades.add(t)
                    pos = null
                }
            }

            // 3) Mark to market at the close (conservative: pay half spread to exit).
            val open = pos
            curve[i] = if (open != null) {
                val dir = open.side.dir
                val markPrice = bar.close - dir * half
                equity + (markPrice - open.entryPrice) * dir * open.units * spec.quoteToAccountRate
            } else {
                equity
            }

            // 4) New signal at this bar's close (filled next bar). Never on the final bar.
            if (pos == null && i < n - 1 && i >= strategy.warmupBars) {
                pending = prepared.signalAt(i)
            }
        }

        // Close anything still open at the final close.
        val last = pos
        if (last != null) {
            val bar = candles[n - 1]
            val dir = last.side.dir
            val t = closeTrade(last, n - 1, bar.time, Exit(bar.close - dir * (half + slip), ExitReason.END_OF_DATA))
            equity += t.pnl
            trades.add(t)
            curve[n - 1] = equity
        }

        val stats = StatsCalculator.compute(trades, curve, config.initialEquity)
        return BacktestResult(trades, curve, stats, equity)
    }

    private fun openPosition(signal: Signal, bar: Candle, index: Int, equity: Double): OpenPosition? {
        val dir = signal.side.dir
        val roundTripCost = 2.0 * half + 2.0 * slip
        if (roundTripCost > config.maxCostToStop * signal.stopDistance) return null

        val entry = bar.open + dir * (half + slip)
        val units = PositionSizer.units(
            equity = equity,
            riskFraction = config.riskPerTrade,
            stopDistance = signal.stopDistance,
            price = entry,
            spec = spec,
            maxLeverage = config.maxLeverage
        )
        if (units < 1.0) return null

        return OpenPosition(
            side = signal.side,
            entryIndex = index,
            entryTime = bar.time,
            entryPrice = entry,
            units = units,
            stopPrice = entry - dir * signal.stopDistance,
            targetPrice = entry + dir * signal.takeProfitDistance,
            stopDistance = signal.stopDistance
        )
    }

    private fun checkExit(p: OpenPosition, bar: Candle, index: Int): Exit? {
        val dir = p.side.dir

        // Stop first (pessimistic when both levels are touched in one bar).
        val stopMid: Double? = if (dir == 1) {
            when {
                bar.open <= p.stopPrice -> bar.open
                bar.low <= p.stopPrice -> p.stopPrice
                else -> null
            }
        } else {
            when {
                bar.open >= p.stopPrice -> bar.open
                bar.high >= p.stopPrice -> p.stopPrice
                else -> null
            }
        }
        if (stopMid != null) return Exit(stopMid - dir * (half + slip), ExitReason.STOP_LOSS)

        val targetMid: Double? = if (dir == 1) {
            when {
                bar.open >= p.targetPrice -> bar.open
                bar.high >= p.targetPrice -> p.targetPrice
                else -> null
            }
        } else {
            when {
                bar.open <= p.targetPrice -> bar.open
                bar.low <= p.targetPrice -> p.targetPrice
                else -> null
            }
        }
        if (targetMid != null) return Exit(targetMid - dir * half, ExitReason.TAKE_PROFIT)

        if (index - p.entryIndex >= config.maxBarsInTrade) {
            return Exit(bar.close - dir * (half + slip), ExitReason.TIME_STOP)
        }
        return null
    }

    private fun closeTrade(p: OpenPosition, exitIndex: Int, exitTime: Long, exit: Exit): Trade {
        val dir = p.side.dir
        val pnl = (exit.price - p.entryPrice) * dir * p.units * spec.quoteToAccountRate
        val riskAmount = p.stopDistance * p.units * spec.quoteToAccountRate
        return Trade(
            side = p.side,
            entryIndex = p.entryIndex,
            exitIndex = exitIndex,
            entryTime = p.entryTime,
            exitTime = exitTime,
            entryPrice = p.entryPrice,
            exitPrice = exit.price,
            units = p.units,
            pnl = pnl,
            rMultiple = if (riskAmount > 0.0) pnl / riskAmount else 0.0,
            exitReason = exit.reason
        )
    }
}
