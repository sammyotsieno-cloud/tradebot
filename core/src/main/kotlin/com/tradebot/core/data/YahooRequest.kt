package com.tradebot.core.data

import com.tradebot.core.model.Candle

/** Builds price-history requests for Yahoo's chart endpoint. Shared by the command line and the Android app. */
object YahooRequest {

    fun intervalMs(interval: String): Long = when (interval) {
        "1h" -> 3_600_000L
        "1d" -> 86_400_000L
        else -> throw IllegalArgumentException("Unknown interval '$interval'. Use 1h or 1d.")
    }

    /**
     * @param longHistory true for as much history as the source gives (research), false for a short recent
     *        window (enough for indicator warm-up when paper trading).
     */
    fun url(symbol: String, interval: String, nowMs: Long, longHistory: Boolean): String {
        intervalMs(interval) // validates the interval
        val nowSec = nowMs / 1000L
        val fromSec = when {
            interval == "1h" && longHistory -> nowSec - 729L * 86_400L
            interval == "1h" -> nowSec - 60L * 86_400L
            longHistory -> 946_684_800L // 1 January 2000
            else -> nowSec - 1100L * 86_400L
        }
        return "https://query1.finance.yahoo.com/v8/finance/chart/${symbol}=X?interval=$interval&period1=$fromSec&period2=$nowSec"
    }

    /** Drops the bar that is still forming. A bar is closed once its open time plus one interval has passed. */
    fun closedOnly(candles: List<Candle>, interval: String, nowMs: Long): List<Candle> {
        val length = intervalMs(interval)
        return candles.filter { it.time + length <= nowMs }
    }
}
