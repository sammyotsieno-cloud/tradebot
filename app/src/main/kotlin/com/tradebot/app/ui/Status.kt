package com.tradebot.app.ui

import android.content.Context
import com.tradebot.app.AppSettings
import com.tradebot.core.paper.PaperState
import com.tradebot.core.plain.MarketHours
import com.tradebot.core.plain.PlainText
import com.tradebot.core.plain.VerdictLevel

/** A short label, its colour, and a plain-language sentence about what the bot is doing right now. */
class StatusInfo(val label: String, val color: Int, val sentence: String)

fun statusInfo(state: PaperState, settings: AppSettings, now: Long): StatusInfo {
    val market = MarketHours.status(now)
    val pairs = settings.symbolList().joinToString(", ") { PlainText.pair(it) }
    val bar = if (settings.interval == "1d") "day" else "hour"
    return when {
        state.halted -> StatusInfo(
            "Stopped by safety limit", Palette.negative,
            "The safety limit stopped trading: ${state.haltReason}. Nothing new will be opened until you reset the practice account in Settings."
        )
        state.lastBarTime.isEmpty() -> StatusInfo(
            "Not started", Palette.muted,
            "Tap \"Check the market now\" to start. The first check only records the latest price. The bot starts trading from the next completed $bar."
        )
        !market.open -> StatusInfo(
            "Market closed", Palette.warning,
            "The forex market is closed for the weekend. It reopens around ${localTime(market.nextChangeMs)}. " +
                "Nothing happens until then, and that is normal."
        )
        else -> StatusInfo(
            "Watching the market", Palette.positive,
            "The bot is watching $pairs. Each new $bar it checks its rules and only trades when it sees a setup. " +
                "Many ${bar}s pass with no trade, and that is normal."
        )
    }
}

fun verdictColor(level: VerdictLevel): Int = when (level) {
    VerdictLevel.PROMISING -> Palette.positive
    VerdictLevel.LOSING -> Palette.negative
    VerdictLevel.UNPROVEN, VerdictLevel.TOO_FEW -> Palette.warning
    VerdictLevel.NO_TRADES -> Palette.muted
}

/** "+0.12" style number for results measured in risk units. */
fun signedUnits(value: Double): String = String.format(java.util.Locale.US, "%+.2f", value)

fun Context.percent(value: Double): String = String.format(java.util.Locale.US, "%.0f%%", value)
