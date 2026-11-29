package com.tradebot.core.paper

import com.tradebot.core.model.ExitReason
import com.tradebot.core.model.Side

/** An open paper position. [barsHeld] counts bars since entry (0 on the entry bar). */
data class PaperPosition(
    val side: Side,
    val entryTime: Long,
    val entryPrice: Double,
    val units: Double,
    val stopPrice: Double,
    val targetPrice: Double,
    val stopDistance: Double,
    var barsHeld: Int
)

/** A market order that was decided at a bar close and will be filled at the NEXT bar's open. */
data class PendingOrder(
    val side: Side,
    val stopDistance: Double,
    val takeProfitDistance: Double
)

data class PaperTrade(
    val symbol: String,
    val side: Side,
    val entryTime: Long,
    val exitTime: Long,
    val entryPrice: Double,
    val exitPrice: Double,
    val units: Double,
    val pnl: Double,
    val rMultiple: Double,
    val exitReason: ExitReason
)

/** Everything the paper account needs to resume later. Saved to and loaded from a text file. */
class PaperState(
    var equity: Double,
    var peakEquity: Double = equity,
    var dayKey: Long = -1L,
    var dayStartEquity: Double = equity,
    var halted: Boolean = false,
    var haltReason: String = "",
    val lastBarTime: MutableMap<String, Long> = LinkedHashMap(),
    val lastPrice: MutableMap<String, Double> = LinkedHashMap(),
    val positions: MutableMap<String, PaperPosition> = LinkedHashMap(),
    val pending: MutableMap<String, PendingOrder> = LinkedHashMap(),
    val trades: MutableList<PaperTrade> = ArrayList(),
    val events: MutableList<String> = ArrayList()
)
