package com.tradebot.core.plain

import com.tradebot.core.model.ExitReason
import com.tradebot.core.model.Side
import com.tradebot.core.paper.PaperPosition
import java.time.Instant
import java.time.ZoneOffset

/** Everyday wording for things the engine knows by technical names. */
object PlainText {

    /** Pairs offered in the app. The engine itself accepts any pair the price source knows. */
    val majorPairs: List<String> = listOf("EURUSD", "GBPUSD", "USDJPY", "AUDUSD", "USDCAD", "USDCHF", "NZDUSD", "EURGBP")

    /** EURUSD becomes EUR/USD. */
    fun pair(symbol: String): String =
        if (symbol.length == 6) symbol.substring(0, 3) + "/" + symbol.substring(3) else symbol

    fun strategyTitle(name: String): String = when (name) {
        "trend" -> "Trend pullback"
        "breakout" -> "Breakout"
        "reversion" -> "Range reversion"
        else -> name
    }

    fun strategyPlain(name: String): String = when (name) {
        "trend" -> "Buys small dips when the price is trending up and sells small bounces when it is trending down."
        "breakout" -> "Waits for the price to break out of its recent range, and only trades in the direction of the bigger trend."
        "reversion" -> "Bets that a stretched price snaps back to normal, and only when the market is moving sideways."
        else -> ""
    }

    fun side(side: Side): String = if (side == Side.LONG) "Bought" else "Sold"

    fun sideMeaning(side: Side): String =
        if (side == Side.LONG) "betting the price goes up" else "betting the price goes down"

    fun exitReason(reason: ExitReason): String = when (reason) {
        ExitReason.STOP_LOSS -> "Safety exit hit"
        ExitReason.TAKE_PROFIT -> "Profit goal reached"
        ExitReason.TIME_STOP -> "Closed after being open too long"
        ExitReason.END_OF_DATA -> "Closed at the end of the data"
    }
}

data class MarketStatus(val open: Boolean, val nextChangeMs: Long)

/**
 * Approximate forex weekly hours: closed from Friday 22:00 UTC until Sunday 22:00 UTC.
 * Brokers differ by an hour or so and in daylight saving time, so treat this as a guide.
 */
object MarketHours {

    private const val FRIDAY_CLOSE = (4 * 24 + 22) * 60
    private const val SUNDAY_OPEN = (6 * 24 + 22) * 60
    private const val WEEK = 7 * 24 * 60

    fun status(nowMs: Long): MarketStatus {
        val t = Instant.ofEpochMilli(nowMs).atZone(ZoneOffset.UTC)
        val now = ((t.dayOfWeek.value - 1) * 24 + t.hour) * 60 + t.minute
        val open = now < FRIDAY_CLOSE || now >= SUNDAY_OPEN
        val target = when {
            !open -> SUNDAY_OPEN
            now < FRIDAY_CLOSE -> FRIDAY_CLOSE
            else -> FRIDAY_CLOSE + WEEK
        }
        val startOfMinute = t.withSecond(0).withNano(0).toInstant().toEpochMilli()
        return MarketStatus(open, startOfMinute + (target - now) * 60_000L)
    }
}

/** Rough money value of an open practice trade. Approximate: ignores the cost already paid on entry. */
object Valuation {

    fun floatingPnl(symbol: String, position: PaperPosition, lastPrice: Double): Double {
        val rate = if (symbol.startsWith("USD") && lastPrice > 0.0) 1.0 / lastPrice else 1.0
        return (lastPrice - position.entryPrice) * position.side.dir * position.units * rate
    }
}
