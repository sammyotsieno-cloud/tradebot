package com.tradebot.core.paper

data class RiskLimits(
    /** No new entries for the rest of the UTC day once equity is this far below the day's starting equity. */
    val maxDailyLossPct: Double = 3.0,
    /** Kill switch: once equity falls this far below its peak, trading stays halted until you reset it by hand. */
    val maxDrawdownPct: Double = 15.0,
    /** Open positions plus pending orders, across all instruments. */
    val maxOpenPositions: Int = 3
) {
    init {
        require(maxDailyLossPct > 0.0) { "maxDailyLossPct must be positive" }
        require(maxDrawdownPct > 0.0) { "maxDrawdownPct must be positive" }
        require(maxOpenPositions >= 1) { "maxOpenPositions must be at least 1" }
    }
}

/**
 * The safety rules every order must pass, for paper and (later) live trading alike.
 * Blocking only stops NEW entries. Positions that are already open keep their stop losses.
 */
class RiskGuard(private val limits: RiskLimits) {

    /** Returns the reason a new entry is blocked, or null when it is allowed. */
    fun entryBlockedReason(equity: Double, dayStartEquity: Double, openOrPending: Int, halted: Boolean): String? {
        if (halted) return "trading is halted (kill switch)"
        if (openOrPending >= limits.maxOpenPositions) return "maximum open positions reached"
        if (dayStartEquity > 0.0 && (dayStartEquity - equity) / dayStartEquity * 100.0 >= limits.maxDailyLossPct) {
            return "daily loss limit reached"
        }
        return null
    }

    fun drawdownBreached(equity: Double, peakEquity: Double): Boolean =
        peakEquity > 0.0 && (peakEquity - equity) / peakEquity * 100.0 >= limits.maxDrawdownPct
}
