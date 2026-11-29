package com.tradebot.app

import android.content.Context
import com.tradebot.app.ui.signedMoney
import com.tradebot.core.paper.PaperSession
import com.tradebot.core.plain.MarketHours
import com.tradebot.core.plain.PlainText
import java.io.File

/**
 * The one place that updates the practice account. The "Check the market now" button and the background
 * job both call it, and a lock makes sure two updates (or an update and a reset) never touch the file at once.
 */
object PaperUpdater {

    class Outcome(val ok: Boolean, val message: String)

    private val lock = Any()

    fun store(context: Context): PaperStore {
        val app = context.applicationContext
        val settings = AppSettings(app)
        return PaperStore(File(app.filesDir, "paper_state.txt")) { settings.startEquity }
    }

    /** Run [block] while no update is in progress. */
    fun <T> withLock(block: () -> T): T = synchronized(lock) { block() }

    /** Downloads prices and lets the practice account act on new completed bars. Background thread only. */
    fun run(context: Context, auto: Boolean = false): Outcome = synchronized(lock) {
        val app = context.applicationContext
        val settings = AppSettings(app)
        val now = System.currentTimeMillis()
        val outcome = try {
            val store = store(app)
            val state = store.load()
            val tradesBefore = state.trades.size
            val openedBefore = state.positions.mapValues { it.value.entryTime }
            val wasHalted = state.halted
            val paperSettings = settings.toPaperSettings()
            val barWord = if (paperSettings.interval == "1d") "daily bar" else "hourly bar"

            val summary = PaperSession.update(state, paperSettings, now) { symbol ->
                AndroidFeed.fetch(symbol, paperSettings.interval, false)
            }
            store.save(state)

            val news = ArrayList<String>()
            for ((symbol, p) in state.positions) {
                if (openedBefore[symbol] != p.entryTime) {
                    news.add("Opened a practice trade: ${PlainText.side(p.side).lowercase()} ${PlainText.pair(symbol)}")
                }
            }
            for (t in state.trades.drop(tradesBefore)) {
                news.add("Closed ${PlainText.pair(t.symbol)}: ${signedMoney(t.pnl)} (${PlainText.exitReason(t.exitReason).lowercase()})")
            }
            if (state.halted && !wasHalted) {
                news.add("Safety stop: ${state.haltReason}. No new practice trades until you reset the account.")
            }

            val text = StringBuilder()
            if (summary.initialisedSymbols.isNotEmpty()) {
                text.append("Started watching ${summary.initialisedSymbols.joinToString(", ") { PlainText.pair(it) }}. ")
                text.append("Practice trading begins from the next completed $barWord. ")
            }
            if (summary.barsProcessed > 0) {
                text.append("Looked at ${summary.barsProcessed} new $barWord(s). ")
                text.append(if (news.isEmpty()) "No trades were opened or closed." else news.joinToString(". ") + ".")
            } else if (summary.initialisedSymbols.isEmpty()) {
                text.append("No new completed ${barWord}s yet. ")
                if (!MarketHours.status(now).open) text.append("The market is closed, so that is expected. ")
                else text.append("The next one arrives when the current one finishes. ")
            }

            if (auto && settings.notificationsEnabled && news.isNotEmpty()) Notifier.post(app, news.joinToString("\n"))
            Outcome(true, text.toString().trim())
        } catch (e: Exception) {
            Outcome(false, "Could not check the market: ${e.message}. Nothing was changed. Check your internet connection and try again.")
        }
        settings.recordCheck(now, outcome.message, auto)
        outcome
    }
}
