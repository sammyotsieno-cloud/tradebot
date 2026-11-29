package com.tradebot.core.paper

import com.tradebot.core.backtest.BacktestConfig
import com.tradebot.core.model.Candle
import com.tradebot.core.model.ExitReason
import com.tradebot.core.model.InstrumentSpec
import com.tradebot.core.risk.PositionSizer
import com.tradebot.core.strategy.Strategy
import java.time.Instant

/**
 * Step-by-step paper account. It follows EXACTLY the same fill rules as the Backtester
 * (signal at a bar's close, fill at the next open, spread and slippage, stop assumed first when both
 * levels are touched, gaps fill at the gap open). A test replays one history through both and
 * demands identical trades, so the two cannot silently drift apart.
 *
 * Feed it each CLOSED bar in time order with [onBar]; [history] must end with that bar.
 */
class PaperAccount(
    private val state: PaperState,
    private val specs: Map<String, InstrumentSpec>,
    private val config: BacktestConfig,
    private val limits: RiskLimits
) {
    private val guard = RiskGuard(limits)

    private class Exit(val price: Double, val reason: ExitReason)

    fun onBar(symbol: String, strategy: Strategy, history: List<Candle>) {
        require(history.isNotEmpty()) { "history is empty" }
        val spec = specs[symbol] ?: throw IllegalArgumentException("No instrument spec for $symbol")
        val bar = history.last()
        val index = history.lastIndex
        val half = config.spreadPips * spec.pipSize / 2.0
        val slip = config.slippagePips * spec.pipSize

        rollDayIfNeeded(bar.time)

        // 1) Fill the order decided at the previous bar's close.
        val order = state.pending.remove(symbol)
        if (order != null && !state.positions.containsKey(symbol)) {
            val opened = openPosition(spec, order, bar, half, slip)
            if (opened != null) {
                state.positions[symbol] = opened
                event(bar.time, "$symbol OPENED ${opened.side} ${opened.units.toLong()} units at ${opened.entryPrice}, stop ${opened.stopPrice}, target ${opened.targetPrice}")
            } else {
                event(bar.time, "$symbol order skipped (costs too high relative to the stop, or size too small)")
            }
        }

        // 2) Manage the open position on this bar (the entry bar included).
        val pos = state.positions[symbol]
        if (pos != null) {
            val exit = checkExit(pos, bar, half, slip)
            if (exit != null) {
                closePosition(symbol, spec, pos, bar.time, exit)
            } else {
                pos.barsHeld += 1
            }
        }

        state.lastPrice[symbol] = bar.close
        state.lastBarTime[symbol] = bar.time

        // 3) Equity bookkeeping and the kill switch.
        val marked = markedEquity()
        if (marked > state.peakEquity) state.peakEquity = marked
        if (!state.halted && guard.drawdownBreached(marked, state.peakEquity)) {
            state.halted = true
            state.haltReason = "maximum drawdown reached"
            event(bar.time, "KILL SWITCH: maximum drawdown reached, no new entries until you reset")
        }

        // 4) A new signal at this bar's close becomes an order for the next bar's open.
        if (!state.positions.containsKey(symbol) && index >= strategy.warmupBars) {
            val signal = strategy.prepare(history).signalAt(index)
            if (signal != null) {
                val reason = guard.entryBlockedReason(
                    equity = marked,
                    dayStartEquity = state.dayStartEquity,
                    openOrPending = state.positions.size + state.pending.size,
                    halted = state.halted
                )
                if (reason == null) {
                    state.pending[symbol] = PendingOrder(signal.side, signal.stopDistance, signal.takeProfitDistance)
                    event(bar.time, "$symbol signal ${signal.side}: order will fill at the next bar's open")
                } else {
                    event(bar.time, "$symbol signal ${signal.side} IGNORED: $reason")
                }
            }
        }
    }

    private fun rollDayIfNeeded(time: Long) {
        val key = Math.floorDiv(time, 86_400_000L)
        if (key != state.dayKey) {
            state.dayKey = key
            state.dayStartEquity = markedEquity()
        }
    }

    /** Realized equity plus open profit/loss at the last prices, charging half the spread to exit. */
    fun markedEquity(): Double {
        var e = state.equity
        for ((symbol, p) in state.positions) {
            val spec = specs[symbol] ?: continue
            val price = state.lastPrice[symbol] ?: continue
            val half = config.spreadPips * spec.pipSize / 2.0
            val dir = p.side.dir
            e += (price - dir * half - p.entryPrice) * dir * p.units * spec.quoteToAccountRate
        }
        return e
    }

    private fun openPosition(
        spec: InstrumentSpec,
        order: PendingOrder,
        bar: Candle,
        half: Double,
        slip: Double
    ): PaperPosition? {
        val dir = order.side.dir
        val roundTripCost = 2.0 * half + 2.0 * slip
        if (roundTripCost > config.maxCostToStop * order.stopDistance) return null

        val entry = bar.open + dir * (half + slip)
        val units = PositionSizer.units(
            equity = state.equity,
            riskFraction = config.riskPerTrade,
            stopDistance = order.stopDistance,
            price = entry,
            spec = spec,
            maxLeverage = config.maxLeverage
        )
        if (units < 1.0) return null

        return PaperPosition(
            side = order.side,
            entryTime = bar.time,
            entryPrice = entry,
            units = units,
            stopPrice = entry - dir * order.stopDistance,
            targetPrice = entry + dir * order.takeProfitDistance,
            stopDistance = order.stopDistance,
            barsHeld = 0
        )
    }

    private fun checkExit(p: PaperPosition, bar: Candle, half: Double, slip: Double): Exit? {
        val dir = p.side.dir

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

        if (p.barsHeld >= config.maxBarsInTrade) {
            return Exit(bar.close - dir * (half + slip), ExitReason.TIME_STOP)
        }
        return null
    }

    private fun closePosition(symbol: String, spec: InstrumentSpec, p: PaperPosition, time: Long, exit: Exit) {
        val dir = p.side.dir
        val pnl = (exit.price - p.entryPrice) * dir * p.units * spec.quoteToAccountRate
        val risk = p.stopDistance * p.units * spec.quoteToAccountRate
        val trade = PaperTrade(
            symbol = symbol,
            side = p.side,
            entryTime = p.entryTime,
            exitTime = time,
            entryPrice = p.entryPrice,
            exitPrice = exit.price,
            units = p.units,
            pnl = pnl,
            rMultiple = if (risk > 0.0) pnl / risk else 0.0,
            exitReason = exit.reason
        )
        state.equity += pnl
        state.trades.add(trade)
        state.positions.remove(symbol)
        event(time, "$symbol CLOSED ${p.side} by ${exit.reason}: pnl ${"%.2f".format(pnl)} (${"%.2f".format(trade.rMultiple)} R)")
    }

    private fun event(time: Long, text: String) {
        state.events.add("${Instant.ofEpochMilli(time)} $text")
        while (state.events.size > 300) state.events.removeAt(0)
    }
}
