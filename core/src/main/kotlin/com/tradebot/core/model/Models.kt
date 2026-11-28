package com.tradebot.core.model

enum class Side(val dir: Int) {
    LONG(1),
    SHORT(-1)
}

/** One OHLC bar. [time] is the bar OPEN time in epoch milliseconds (UTC). Prices are treated as mid prices. */
data class Candle(
    val time: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double = 0.0
) {
    init {
        require(high >= low) { "Candle high < low at time=$time" }
    }
}

/**
 * @param pipSize price size of one pip (0.0001 for most pairs, 0.01 for JPY pairs)
 * @param quoteToAccountRate how many account-currency units one quote-currency unit is worth.
 *        1.0 when the account currency equals the quote currency. For other pairs the live module
 *        must supply the current conversion rate; for backtests it is a fixed approximation.
 */
data class InstrumentSpec(
    val symbol: String,
    val pipSize: Double,
    val quoteToAccountRate: Double = 1.0
) {
    init {
        require(pipSize > 0.0) { "pipSize must be positive" }
        require(quoteToAccountRate > 0.0) { "quoteToAccountRate must be positive" }
    }
}

/** A trade request produced by a strategy at the CLOSE of a bar. Distances are in price units. */
data class Signal(
    val side: Side,
    val stopDistance: Double,
    val takeProfitDistance: Double
) {
    init {
        require(stopDistance > 0.0) { "stopDistance must be positive" }
        require(takeProfitDistance > 0.0) { "takeProfitDistance must be positive" }
    }
}

enum class ExitReason { STOP_LOSS, TAKE_PROFIT, TIME_STOP, END_OF_DATA }

data class Trade(
    val side: Side,
    val entryIndex: Int,
    val exitIndex: Int,
    val entryTime: Long,
    val exitTime: Long,
    val entryPrice: Double,
    val exitPrice: Double,
    val units: Double,
    val pnl: Double,
    val rMultiple: Double,
    val exitReason: ExitReason
)
