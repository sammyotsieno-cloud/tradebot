package com.tradebot.app.ui

import android.app.Activity
import android.graphics.Color
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import com.tradebot.app.AppSettings
import com.tradebot.app.PaperStore
import com.tradebot.app.PaperUpdater
import com.tradebot.core.model.Side
import com.tradebot.core.paper.PaperState
import com.tradebot.core.paper.PaperReport
import com.tradebot.core.plain.MarketHours
import com.tradebot.core.plain.PlainText
import com.tradebot.core.plain.TradeExplainer
import com.tradebot.core.plain.Valuation
import java.util.Locale
import kotlin.concurrent.thread

/** The practice account in detail: balance chart, open trades and the history of closed trades. */
class PracticeScreen(
    private val activity: Activity,
    private val settings: AppSettings,
    private val store: PaperStore
) : Screen {

    override val title = "Practice account"
    override val subtitle = "Your fake-money account, trade by trade"

    private val scroll = ScrollView(activity)
    private val column = LinearLayout(activity)
    private var busy = false
    private var message: String? = null

    override val view: View get() = scroll

    init {
        column.orientation = LinearLayout.VERTICAL
        column.setPadding(activity.dp(16), activity.dp(16), activity.dp(16), activity.dp(24))
        scroll.addView(column)
    }

    override fun onShow() {
        render()
    }

    private fun priceText(symbol: String, price: Double): String =
        String.format(Locale.US, if (symbol.contains("JPY")) "%.3f" else "%.5f", price)

    private fun render() {
        column.removeAllViews()
        val now = System.currentTimeMillis()

        val state: PaperState = try {
            store.load()
        } catch (e: Exception) {
            val c = activity.card()
            c.addView(activity.heading("The practice account file is damaged"))
            c.addView(activity.label("It could not be read (${e.message}). Open Settings and tap \"Reset practice account\".", 14f))
            column.addView(c)
            return
        }

        val closedPnl = state.trades.sumOf { it.pnl }
        val initial = state.equity - closedPnl
        val status = statusInfo(state, settings, now)

        val barWord = if (settings.interval == "1d") "day" else "hour"

        // --- what is happening right now, in plain words ---
        val nowCard = activity.pageCard()
        nowCard.addView(activity.heading("What's happening right now"))
        val summary = TradeExplainer.nowSummary(state, settings.symbolList(), MarketHours.status(now).open, barWord)
        summary.forEachIndexed { i, line ->
            if (i > 0) nowCard.addView(activity.spacer(8))
            nowCard.addView(activity.label(line, 15f))
        }
        nowCard.addView(activity.spacer(6))
        val words = LinearLayout(activity)
        words.orientation = LinearLayout.VERTICAL
        for ((term, meaning) in TradeExplainer.glossary) {
            words.addView(activity.label(term, 14f, true, Palette.accent))
            words.addView(activity.caption(meaning))
            words.addView(activity.spacer(6))
        }
        nowCard.addView(activity.collapsible("What do these words mean?", words))
        column.addView(nowCard)

        // --- balance ---
        val balance = activity.pageCard()
        val top = activity.row()
        top.addView(activity.heading("Balance"), LinearLayout.LayoutParams(0, WRAP, 1f))
        top.addView(activity.pill(status.label, status.color))
        balance.addView(top)
        val chart = EquityChartView(activity)
        chart.layoutParams = LinearLayout.LayoutParams(MATCH, activity.dp(170))
        val points = DoubleArray(state.trades.size + 1)
        var running = initial
        points[0] = running
        state.trades.forEachIndexed { i, t ->
            running += t.pnl
            points[i + 1] = running
        }
        chart.setPoints(if (state.trades.isEmpty()) DoubleArray(0) else points)
        balance.addView(chart)
        balance.addView(activity.spacer(10))
        val wins = state.trades.count { it.pnl > 0.0 }
        balance.addView(
            activity.statTiles(
                listOf(
                    money(state.equity) to "Balance",
                    signedMoney(closedPnl) to "Result so far",
                    (if (state.trades.isEmpty()) "-" else activity.percent(wins * 100.0 / state.trades.size)) to "Winners"
                )
            )
        )
        balance.addView(activity.spacer(8))
        balance.addView(activity.caption("Only closed trades change the balance. Open trades are shown below with their current estimate."))
        column.addView(balance)

        // --- check ---
        val button = activity.actionButton(if (busy) "Checking..." else "Check the market now") { check() }
        button.isEnabled = !busy
        column.addView(button)
        if (busy) column.addView(activity.loadingRow("Downloading the latest prices..."))
        message?.let { column.addView(activity.note(it)) }

        // --- open trades ---
        val open = activity.card()
        open.addView(activity.heading("Open trades"))
        if (state.positions.isEmpty() && state.pending.isEmpty()) {
            open.addView(activity.caption("None right now. The bot only opens a trade when its rules see a setup."))
        }
        for ((symbol, p) in state.positions) {
            val last = state.lastPrice[symbol]
            val floating = if (last != null) Valuation.floatingPnl(symbol, p, last) else 0.0
            val head = activity.row()
            head.addView(
                activity.label("${PlainText.pair(symbol)}  ·  ${PlainText.side(p.side)}", 16f, true),
                LinearLayout.LayoutParams(0, WRAP, 1f)
            )
            head.addView(
                activity.label(
                    "about " + signedMoney(floating), 15f, true,
                    if (floating >= 0.0) Palette.positive else Palette.negative
                )
            )
            open.addView(head)
            open.addView(activity.caption("${PlainText.sideMeaning(p.side).replaceFirstChar { it.uppercase() }}. Opened ${localTime(p.entryTime)}, open for ${TradeExplainer.plural(p.barsHeld, barWord)}."))
            open.addView(
                activity.caption(
                    "Got in at ${priceText(symbol, p.entryPrice)}.  Safety exit at ${priceText(symbol, p.stopPrice)}.  " +
                        "Profit goal at ${priceText(symbol, p.targetPrice)}."
                )
            )
            open.addView(
                activity.caption(
                    "Risking about ${TradeExplainer.dollars(TradeExplainer.lossAtStop(symbol, p))} to try to make about " +
                        "${TradeExplainer.dollars(TradeExplainer.gainAtGoal(symbol, p))}."
                )
            )
            open.addView(activity.divider())
        }
        for ((symbol, o) in state.pending) {
            val what = if (o.side == Side.LONG) "buy" else "sell"
            open.addView(activity.label("${PlainText.pair(symbol)}: the bot decided to $what and will do so at the start of the next $barWord.", 14f, false, Palette.warning))
        }
        column.addView(open)

        // --- closed trades ---
        val closed = activity.card()
        closed.addView(activity.heading("Closed trades"))
        if (state.trades.isEmpty()) {
            closed.addView(activity.caption("None yet. When a trade ends, it appears here with how it ended."))
        } else {
            closed.addView(activity.caption("Newest first. Showing the last 20 of ${state.trades.size}."))
            closed.addView(activity.spacer(6))
            for (t in state.trades.takeLast(20).reversed()) {
                val line = activity.row()
                val left = LinearLayout(activity)
                left.orientation = LinearLayout.VERTICAL
                left.addView(activity.label("${PlainText.pair(t.symbol)}  ·  ${PlainText.side(t.side)}", 15f, true))
                left.addView(activity.caption("${PlainText.exitReason(t.exitReason)}  ·  ${localTime(t.exitTime)}"))
                line.addView(left, LinearLayout.LayoutParams(0, WRAP, 1f))
                line.addView(
                    activity.label(signedMoney(t.pnl), 16f, true, if (t.pnl >= 0.0) Palette.positive else Palette.negative)
                )
                line.setPadding(0, activity.dp(6), 0, activity.dp(6))
                closed.addView(line)
            }
        }
        column.addView(closed)

        // --- details ---
        val details = activity.mono(PaperReport.format(state), 10f)
        val box = activity.card()
        box.addView(activity.collapsible("Technical log (for the curious)", details))
        column.addView(box)
    }

    private fun check() {
        if (busy) return
        busy = true
        message = null
        render()
        thread {
            val outcome = PaperUpdater.run(activity)
            activity.runOnUiThread {
                busy = false
                message = outcome.message
                render()
            }
        }
    }
}
