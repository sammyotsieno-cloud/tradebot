package com.tradebot.core.paper

import java.time.Instant
import java.util.Locale

object PaperReport {

    fun format(state: PaperState): String {
        val sb = StringBuilder()
        sb.appendLine("PAPER TRADING STATUS (fake money, indicative prices)")
        sb.appendLine(String.format(Locale.US, "Realized equity: %.2f   Peak: %.2f", state.equity, state.peakEquity))
        sb.appendLine(
            if (state.halted) "KILL SWITCH ACTIVE: ${state.haltReason}. No new entries until the state is reset."
            else "Trading enabled"
        )

        sb.appendLine()
        sb.appendLine("Watching: " + (if (state.lastBarTime.isEmpty()) "nothing yet" else state.lastBarTime.entries.joinToString(", ") { "${it.key} (last bar ${Instant.ofEpochMilli(it.value)})" }))

        sb.appendLine()
        if (state.positions.isEmpty()) {
            sb.appendLine("Open positions: none")
        } else {
            sb.appendLine("Open positions:")
            for ((symbol, p) in state.positions) {
                sb.appendLine(
                    String.format(
                        Locale.US, "  %s %s %d units, entry %.5f, stop %.5f, target %.5f, held %d bars, last price %s",
                        symbol, p.side, p.units.toLong(), p.entryPrice, p.stopPrice, p.targetPrice, p.barsHeld,
                        state.lastPrice[symbol]?.let { String.format(Locale.US, "%.5f", it) } ?: "n/a"
                    )
                )
            }
        }
        if (state.pending.isNotEmpty()) {
            sb.appendLine("Orders waiting for the next bar: " + state.pending.entries.joinToString(", ") { "${it.key} ${it.value.side}" })
        }

        sb.appendLine()
        val trades = state.trades
        if (trades.isEmpty()) {
            sb.appendLine("Closed trades: none yet")
        } else {
            val wins = trades.count { it.pnl > 0.0 }
            sb.appendLine(
                String.format(
                    Locale.US, "Closed trades: %d, wins %d (%.0f%%), expectancy %.2f R, net %.2f",
                    trades.size, wins, wins * 100.0 / trades.size, trades.sumOf { it.rMultiple } / trades.size, trades.sumOf { it.pnl }
                )
            )
            sb.appendLine("Last trades:")
            for (t in trades.takeLast(8)) {
                sb.appendLine(
                    String.format(
                        Locale.US, "  %s %s %s -> %s %s, %.2f R",
                        t.symbol, t.side, Instant.ofEpochMilli(t.entryTime), Instant.ofEpochMilli(t.exitTime), t.exitReason, t.rMultiple
                    )
                )
            }
        }

        sb.appendLine()
        sb.appendLine("Recent events:")
        for (e in state.events.takeLast(10)) sb.appendLine("  $e")
        sb.appendLine()
        sb.appendLine("Remember: paper results use indicative prices and no real order book. Real trading will differ.")
        return sb.toString()
    }
}
