package com.tradebot.app

import android.content.Context
import com.tradebot.core.paper.PaperSession
import java.io.File

/**
 * The one place that updates the paper account. The Update button and the background job both call it,
 * and a lock makes sure two updates (or an update and a reset) never touch the file at the same time.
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

    /** Downloads prices and processes new closed bars. Call from a background thread only. */
    fun run(context: Context): Outcome = synchronized(lock) {
        val app = context.applicationContext
        try {
            val settings = AppSettings(app)
            val store = store(app)
            val state = store.load()
            val paperSettings = settings.toPaperSettings()
            val summary = PaperSession.update(state, paperSettings, System.currentTimeMillis()) { symbol ->
                AndroidFeed.fetch(symbol, paperSettings.interval, false)
            }
            store.save(state)
            val started = if (summary.initialisedSymbols.isEmpty()) "" else
                " Started watching ${summary.initialisedSymbols.joinToString(", ")}: trading starts with the next closed bar."
            Outcome(true, "Done. Processed ${summary.barsProcessed} new bar(s), ${summary.newTrades} trade(s) closed.$started")
        } catch (e: Exception) {
            Outcome(false, "Update failed: ${e.message}. Nothing was changed.")
        }
    }
}
