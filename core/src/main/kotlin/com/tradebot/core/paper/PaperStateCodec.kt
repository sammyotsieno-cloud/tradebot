package com.tradebot.core.paper

import com.tradebot.core.model.ExitReason
import com.tradebot.core.model.Side

/** Saves and loads [PaperState] as a plain text file (no extra libraries needed). */
object PaperStateCodec {

    private const val HEADER = "tradebot-paper-v1"

    fun encode(s: PaperState): String {
        val sb = StringBuilder()
        sb.append(HEADER).append('\n')
        sb.append("equity=").append(s.equity).append('\n')
        sb.append("peak=").append(s.peakEquity).append('\n')
        sb.append("dayKey=").append(s.dayKey).append('\n')
        sb.append("dayStart=").append(s.dayStartEquity).append('\n')
        sb.append("halted=").append(s.halted).append('\n')
        sb.append("haltReason=").append(clean(s.haltReason)).append('\n')
        for ((k, v) in s.lastBarTime) sb.append("last|").append(k).append('|').append(v).append('\n')
        for ((k, v) in s.lastPrice) sb.append("price|").append(k).append('|').append(v).append('\n')
        for ((k, p) in s.positions) {
            sb.append("pos|").append(k).append('|').append(p.side.name).append('|').append(p.entryTime).append('|')
                .append(p.entryPrice).append('|').append(p.units).append('|').append(p.stopPrice).append('|')
                .append(p.targetPrice).append('|').append(p.stopDistance).append('|').append(p.barsHeld).append('\n')
        }
        for ((k, o) in s.pending) {
            sb.append("pend|").append(k).append('|').append(o.side.name).append('|')
                .append(o.stopDistance).append('|').append(o.takeProfitDistance).append('\n')
        }
        for (t in s.trades) {
            sb.append("trade|").append(t.symbol).append('|').append(t.side.name).append('|').append(t.entryTime).append('|')
                .append(t.exitTime).append('|').append(t.entryPrice).append('|').append(t.exitPrice).append('|')
                .append(t.units).append('|').append(t.pnl).append('|').append(t.rMultiple).append('|')
                .append(t.exitReason.name).append('\n')
        }
        for (e in s.events) sb.append("event|").append(clean(e)).append('\n')
        return sb.toString()
    }

    fun decode(text: String): PaperState {
        val lines = text.lines().filter { it.isNotBlank() }
        require(lines.isNotEmpty() && lines[0] == HEADER) { "Not a TradeBot paper state file" }

        var equity = Double.NaN
        var peak = Double.NaN
        var dayKey = -1L
        var dayStart = Double.NaN
        var halted = false
        var haltReason = ""
        val state = PaperState(equity = 0.0)

        for (line in lines.drop(1)) {
            try {
                when {
                    line.startsWith("equity=") -> equity = line.substringAfter('=').toDouble()
                    line.startsWith("peak=") -> peak = line.substringAfter('=').toDouble()
                    line.startsWith("dayKey=") -> dayKey = line.substringAfter('=').toLong()
                    line.startsWith("dayStart=") -> dayStart = line.substringAfter('=').toDouble()
                    line.startsWith("halted=") -> halted = line.substringAfter('=').toBoolean()
                    line.startsWith("haltReason=") -> haltReason = line.substringAfter('=')
                    line.startsWith("last|") -> {
                        val p = line.split('|')
                        state.lastBarTime[p[1]] = p[2].toLong()
                    }
                    line.startsWith("price|") -> {
                        val p = line.split('|')
                        state.lastPrice[p[1]] = p[2].toDouble()
                    }
                    line.startsWith("pos|") -> {
                        val p = line.split('|')
                        state.positions[p[1]] = PaperPosition(
                            side = Side.valueOf(p[2]), entryTime = p[3].toLong(), entryPrice = p[4].toDouble(),
                            units = p[5].toDouble(), stopPrice = p[6].toDouble(), targetPrice = p[7].toDouble(),
                            stopDistance = p[8].toDouble(), barsHeld = p[9].toInt()
                        )
                    }
                    line.startsWith("pend|") -> {
                        val p = line.split('|')
                        state.pending[p[1]] = PendingOrder(Side.valueOf(p[2]), p[3].toDouble(), p[4].toDouble())
                    }
                    line.startsWith("trade|") -> {
                        val p = line.split('|')
                        state.trades.add(
                            PaperTrade(
                                symbol = p[1], side = Side.valueOf(p[2]), entryTime = p[3].toLong(), exitTime = p[4].toLong(),
                                entryPrice = p[5].toDouble(), exitPrice = p[6].toDouble(), units = p[7].toDouble(),
                                pnl = p[8].toDouble(), rMultiple = p[9].toDouble(), exitReason = ExitReason.valueOf(p[10])
                            )
                        )
                    }
                    line.startsWith("event|") -> state.events.add(line.substring(6))
                    else -> throw IllegalArgumentException("Unknown line")
                }
            } catch (e: Exception) {
                throw IllegalArgumentException("Bad line in paper state file: $line", e)
            }
        }
        require(!equity.isNaN() && !peak.isNaN() && !dayStart.isNaN()) { "Paper state file is missing equity fields" }
        state.equity = equity
        state.peakEquity = peak
        state.dayKey = dayKey
        state.dayStartEquity = dayStart
        state.halted = halted
        state.haltReason = haltReason
        return state
    }

    private fun clean(s: String): String = s.replace('|', '/').replace('\n', ' ').replace('\r', ' ')
}
