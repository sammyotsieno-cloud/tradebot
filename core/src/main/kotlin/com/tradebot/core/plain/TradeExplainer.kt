package com.tradebot.core.plain

import com.tradebot.core.model.Side
import com.tradebot.core.paper.PaperPosition
import com.tradebot.core.paper.PaperState
import java.util.Locale
import kotlin.math.abs

/** Turns the practice account into short sentences a non-trader can follow. */
object TradeExplainer {

    /** Money rounded to whole dollars, e.g. "$1,234". */
    fun dollars(value: Double): String = "$" + String.format(Locale.US, "%,.0f", abs(value))

    fun price(symbol: String, value: Double): String =
        String.format(Locale.US, if (symbol.contains("JPY")) "%.3f" else "%.5f", value)

    fun plural(count: Int, word: String): String = "$count $word" + if (count == 1) "" else "s"

    /** About how much the trade loses if its safety exit is hit (ignores trading costs). */
    fun lossAtStop(symbol: String, p: PaperPosition): Double = abs(Valuation.floatingPnl(symbol, p, p.stopPrice))

    /** About how much the trade gains if its profit goal is reached (ignores trading costs). */
    fun gainAtGoal(symbol: String, p: PaperPosition): Double = abs(Valuation.floatingPnl(symbol, p, p.targetPrice))

    private fun aheadOrBehind(value: Double): String = when {
        abs(value) < 0.5 -> "about even"
        value > 0.0 -> "about ${dollars(value)} ahead"
        else -> "about ${dollars(value)} behind"
    }

    /** One open trade in plain words. [last] is the latest known price, if any. */
    fun tradeSentence(symbol: String, p: PaperPosition, last: Double?): String {
        val goingDown = p.side == Side.SHORT
        val bet = if (goingDown) "fall" else "rise"
        val against = if (goingDown) "rises" else "falls"
        val toward = if (goingDown) "falls" else "rises"
        val sb = StringBuilder()
        sb.append(PlainText.pair(symbol)).append(": the bot is betting the price will ").append(bet).append(". ")
        sb.append("If it ").append(toward).append(" to ").append(price(symbol, p.targetPrice))
            .append(" (the profit goal), you gain about ").append(dollars(gainAtGoal(symbol, p))).append(". ")
        sb.append("If it ").append(against).append(" to ").append(price(symbol, p.stopPrice))
            .append(" (the safety exit), you lose about ").append(dollars(lossAtStop(symbol, p))).append(".")
        if (last != null) {
            sb.append(" Right now you are ").append(aheadOrBehind(Valuation.floatingPnl(symbol, p, last))).append(".")
        }
        return sb.toString()
    }

    /** The "what is happening right now" box, one paragraph per entry. */
    fun nowSummary(state: PaperState, symbols: List<String>, marketOpen: Boolean, barWord: String): List<String> {
        val out = ArrayList<String>()
        val positions = state.positions
        if (positions.isEmpty() && state.pending.isEmpty()) {
            out += "The bot has no trades open. It looks at the market every $barWord and only trades when its rules see a " +
                "setup, so long quiet stretches are normal."
        } else {
            if (positions.isNotEmpty()) {
                out += "The bot has ${plural(positions.size, "practice trade")} open. Every trade has a safety exit and a " +
                    "profit goal, so it ends by itself without you doing anything."
            }
            for ((symbol, p) in positions) out += tradeSentence(symbol, p, state.lastPrice[symbol])
            if (positions.size > 1) {
                val loss = positions.entries.sumOf { lossAtStop(it.key, it.value) }
                val gain = positions.entries.sumOf { gainAtGoal(it.key, it.value) }
                val now = positions.entries.sumOf { e ->
                    state.lastPrice[e.key]?.let { Valuation.floatingPnl(e.key, e.value, it) } ?: 0.0
                }
                out += "Together: if every safety exit were hit you would lose about ${dollars(loss)}; if every profit goal " +
                    "were reached you would gain about ${dollars(gain)}. Right now you are ${aheadOrBehind(now)}."
            }
            if (state.pending.isNotEmpty()) {
                val names = state.pending.entries.joinToString(", ") {
                    PlainText.pair(it.key) + " (" + (if (it.value.side == Side.LONG) "buy" else "sell") + ")"
                }
                out += "Decided and waiting to start at the next $barWord: $names."
            }
        }
        val idle = symbols.filter { it !in positions && it !in state.pending }
        if (idle.isNotEmpty()) {
            out += "Watching, with no trade: " + idle.joinToString(", ") { PlainText.pair(it) } + "."
        }
        out += "Your balance is ${dollars(state.equity)}. It changes only when a trade closes. Money shown as " +
            "\"about\" for an open trade is not yours yet and moves every $barWord."
        if (!marketOpen) {
            out += "The market is closed right now, so nothing will change until it reopens."
        }
        return out
    }

    /** Words used on the Practice screen and what they mean. */
    val glossary: List<Pair<String, String>> = listOf(
        "Bought / Sold" to "Bought means the bot bets the price will go up. Sold means it bets the price will go down. " +
            "Both are fine in forex, because you can profit from a fall too.",
        "Got in at" to "The price where the practice trade started.",
        "Safety exit" to "A price the bot has chosen in advance. If the market goes against the trade and reaches it, the " +
            "trade closes at a small, planned loss so it cannot grow into a big one. Traders call this a stop loss.",
        "Profit goal" to "The price where the trade closes by itself with a gain. Traders call this a take profit. " +
            "It is set further away than the safety exit, so a win pays about twice what a loss costs.",
        "about +$..." to "What an open trade would be worth if it closed right now. It is an estimate and it changes " +
            "all the time. It only becomes real when the trade closes.",
        "Balance" to "Your fake-money total. It only changes when a trade closes. You started with 10,000 dollars.",
        "Winners" to "The share of closed trades that made money. A low number is not automatically bad, because wins can be " +
            "bigger than losses.",
        "Open for 3 hours" to "How many hourly checks have passed since the trade started. A trade that stays open too long " +
            "is closed automatically."
    )
}
