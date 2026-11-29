package com.tradebot.app.ui

import android.app.Activity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import com.tradebot.app.AndroidFeed
import com.tradebot.app.AppSettings
import com.tradebot.app.PaperStore
import com.tradebot.core.paper.PaperSession
import com.tradebot.core.paper.PaperState
import java.util.Locale
import kotlin.concurrent.thread

/** Shows the fake-money account and lets the user fetch prices and process new bars. */
class PaperScreen(
    private val activity: Activity,
    private val settings: AppSettings,
    private val store: PaperStore
) : Screen {

    private val scroll = ScrollView(activity)
    private val column = LinearLayout(activity)
    private var busy = false
    private var message = "Tap \"Update now\" to download prices and process any new bars."

    override val view: View get() = scroll

    init {
        column.orientation = LinearLayout.VERTICAL
        column.setPadding(activity.dp(16), activity.dp(16), activity.dp(16), activity.dp(16))
        scroll.addView(column)
    }

    override fun onShow() {
        render()
    }

    private fun render() {
        column.removeAllViews()

        val state: PaperState = try {
            store.load()
        } catch (e: Exception) {
            val c = activity.card()
            c.addView(activity.label("The saved paper account could not be read", 16f, true, Palette.negative))
            c.addView(activity.label(e.message ?: "Unknown error", 12f, color = Palette.muted))
            c.addView(activity.label("Open Settings and tap \"Reset paper account\" to start again.", 13f))
            column.addView(c)
            return
        }

        val closedPnl = state.trades.sumOf { it.pnl }
        val initial = state.equity - closedPnl

        // --- status ---
        val status = activity.card()
        status.addView(activity.label("Paper account (fake money)", 13f, color = Palette.muted))
        status.addView(activity.label(money(state.equity), 32f, true))
        val pct = if (initial > 0.0) closedPnl / initial * 100.0 else 0.0
        status.addView(
            activity.label(
                "Closed P/L ${signedMoney(closedPnl)} (${String.format(Locale.US, "%+.1f", pct)}%)",
                14f,
                color = if (closedPnl >= 0.0) Palette.positive else Palette.negative
            )
        )
        status.addView(activity.spacer(6))
        if (state.halted) {
            status.addView(
                activity.label(
                    "KILL SWITCH ACTIVE: ${state.haltReason}. No new entries until you reset the account in Settings.",
                    13f, true, Palette.negative
                )
            )
        } else {
            status.addView(activity.label("Trading enabled", 13f, color = Palette.positive))
        }
        status.addView(
            activity.label(
                "Strategy: ${settings.strategy}, ${settings.interval} bars, ${settings.symbolList().joinToString(", ")}",
                12f, color = Palette.muted
            )
        )
        val latest = state.lastBarTime.values.maxOrNull()
        status.addView(
            activity.label(
                if (latest != null) "Latest bar processed: ${utcTime(latest)}" else "Not started yet",
                12f, color = Palette.muted
            )
        )
        column.addView(status)

        // --- update ---
        val button = activity.actionButton(if (busy) "Updating..." else "Update now") { update() }
        button.isEnabled = !busy
        column.addView(button)
        val msg = activity.card()
        msg.addView(activity.label(message, 13f))
        column.addView(msg)

        // --- chart ---
        val chartCard = activity.card()
        chartCard.addView(activity.label("Equity after each closed trade", 13f, color = Palette.muted))
        val chart = EquityChartView(activity)
        chart.layoutParams = LinearLayout.LayoutParams(MATCH, activity.dp(160))
        val points = DoubleArray(state.trades.size + 1)
        var running = initial
        points[0] = running
        state.trades.forEachIndexed { i, t ->
            running += t.pnl
            points[i + 1] = running
        }
        chart.setPoints(if (state.trades.isEmpty()) DoubleArray(0) else points)
        chartCard.addView(chart)
        column.addView(chartCard)

        // --- open positions ---
        val posCard = activity.card()
        posCard.addView(activity.label("Open positions", 15f, true))
        if (state.positions.isEmpty() && state.pending.isEmpty()) {
            posCard.addView(activity.label("None", 13f, color = Palette.muted))
        }
        for ((symbol, p) in state.positions) {
            posCard.addView(
                activity.label(
                    String.format(
                        Locale.US, "%s %s, %d units\nentry %.5f   stop %.5f   target %.5f\nheld %d bars",
                        symbol, p.side, p.units.toLong(), p.entryPrice, p.stopPrice, p.targetPrice, p.barsHeld
                    ),
                    13f
                )
            )
            posCard.addView(activity.spacer(6))
        }
        for ((symbol, o) in state.pending) {
            posCard.addView(activity.label("$symbol ${o.side}: order waiting for the next bar", 13f, color = Palette.warning))
        }
        column.addView(posCard)

        // --- trades ---
        val tradeCard = activity.card()
        tradeCard.addView(activity.label("Closed trades", 15f, true))
        if (state.trades.isEmpty()) {
            tradeCard.addView(activity.label("None yet", 13f, color = Palette.muted))
        } else {
            val wins = state.trades.count { it.pnl > 0.0 }
            val expectancy = state.trades.sumOf { it.rMultiple } / state.trades.size
            tradeCard.addView(
                activity.label(
                    String.format(
                        Locale.US, "%d trades, %d wins (%.0f%%), average %.2f R",
                        state.trades.size, wins, wins * 100.0 / state.trades.size, expectancy
                    ),
                    13f, color = Palette.muted
                )
            )
            for (t in state.trades.takeLast(8).reversed()) {
                tradeCard.addView(
                    activity.label(
                        String.format(
                            Locale.US, "%s %s  %+.2f R  %s  %s",
                            t.symbol, t.side, t.rMultiple, t.exitReason, utcTime(t.exitTime)
                        ),
                        12f,
                        color = if (t.pnl >= 0.0) Palette.positive else Palette.negative
                    )
                )
            }
        }
        column.addView(tradeCard)

        // --- events ---
        val eventCard = activity.card()
        eventCard.addView(activity.label("Recent activity", 15f, true))
        if (state.events.isEmpty()) {
            eventCard.addView(activity.label("Nothing yet", 13f, color = Palette.muted))
        } else {
            eventCard.addView(activity.mono(state.events.takeLast(10).reversed().joinToString("\n\n"), 10f))
        }
        column.addView(eventCard)

        column.addView(
            activity.label(
                "Paper trading uses indicative prices and fake money. Nothing here can place a real order. " +
                    "No strategy in this app has shown a proven edge.",
                12f, color = Palette.muted
            )
        )
    }

    private fun update() {
        if (busy) return
        busy = true
        message = "Updating..."
        render()
        thread {
            val result: String = try {
                val state = store.load()
                val paperSettings = settings.toPaperSettings()
                val summary = PaperSession.update(state, paperSettings, System.currentTimeMillis()) { symbol ->
                    AndroidFeed.fetch(symbol, paperSettings.interval, false)
                }
                store.save(state)
                val started = if (summary.initialisedSymbols.isEmpty()) "" else
                    " Started watching ${summary.initialisedSymbols.joinToString(", ")}: trading starts with the next closed bar."
                "Done. Processed ${summary.barsProcessed} new bar(s), ${summary.newTrades} trade(s) closed.$started"
            } catch (e: Exception) {
                "Update failed: ${e.message}. Nothing was changed."
            }
            activity.runOnUiThread {
                busy = false
                message = result
                render()
            }
        }
    }
}
