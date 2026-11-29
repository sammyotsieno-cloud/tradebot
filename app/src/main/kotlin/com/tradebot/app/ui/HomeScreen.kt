package com.tradebot.app.ui

import android.app.Activity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import com.tradebot.app.AppSettings
import com.tradebot.app.PaperStore
import com.tradebot.app.PaperUpdater
import com.tradebot.core.paper.PaperState
import com.tradebot.core.plain.PlainText
import com.tradebot.core.plain.VerdictBuilder
import java.util.Locale
import kotlin.concurrent.thread

/** The first screen: what is happening right now, in plain words, and what to do next. */
class HomeScreen(
    private val activity: Activity,
    private val settings: AppSettings,
    private val store: PaperStore,
    private val go: (Int) -> Unit
) : Screen {

    override val title: String
        get() {
            val name = settings.userName.trim()
            return greeting(System.currentTimeMillis()) + if (name.isEmpty()) "" else ", $name"
        }

    override val subtitle: String get() = localDate(System.currentTimeMillis())

    private val scroll = ScrollView(activity)
    private val column = LinearLayout(activity)
    private var busy = false
    private var message: String? = null
    private var messageOk = true

    override val view: View get() = scroll

    init {
        column.orientation = LinearLayout.VERTICAL
        column.setPadding(activity.dp(16), activity.dp(16), activity.dp(16), activity.dp(24))
        scroll.addView(column)
    }

    override fun onShow() {
        render()
    }

    private fun render() {
        column.removeAllViews()
        val now = System.currentTimeMillis()

        val state: PaperState = try {
            store.load()
        } catch (e: Exception) {
            val c = activity.card()
            c.addView(activity.heading("The practice account file is damaged"))
            c.addView(activity.label("It could not be read (${e.message}). Open Settings and tap \"Reset practice account\" to start fresh.", 14f))
            c.addView(activity.spacer(8))
            c.addView(activity.actionButton("Open Settings") { go(Tab.SETTINGS) })
            column.addView(c)
            return
        }

        val status = statusInfo(state, settings, now)
        val closedPnl = state.trades.sumOf { it.pnl }
        val initial = state.equity - closedPnl
        val pct = if (initial > 0.0) closedPnl / initial * 100.0 else 0.0

        // --- hero ---
        val hero = activity.pageCard()
        val top = activity.row()
        top.addView(activity.heading("Practice balance", 22f), LinearLayout.LayoutParams(0, WRAP, 1f))
        top.addView(activity.pill(status.label, status.color))
        hero.addView(top)
        hero.addView(activity.bigNumber(money(state.equity)))
        val resultColor = if (closedPnl >= 0.0) Palette.positive else Palette.negative
        val arrow = if (closedPnl >= 0.0) "\u25B2 " else "\u25BC "
        hero.addView(
            activity.label(
                arrow + signedMoney(closedPnl) + " (" + String.format(Locale.US, "%+.1f", pct) + "%) since you started",
                14f, true, resultColor
            )
        )
        hero.addView(activity.spacer(10))
        hero.addView(activity.label(status.sentence, 14f))
        hero.addView(activity.spacer(6))
        hero.addView(activity.caption("Practice money only. Nothing here can place a real order."))
        column.addView(hero)

        // --- check now ---
        val button = activity.actionButton(if (busy) "Checking..." else "Check the market now") { check() }
        button.isEnabled = !busy
        column.addView(button)
        if (busy) {
            column.addView(activity.loadingRow("Downloading the latest prices..."))
        }
        val last = settings.lastCheckMs
        if (message != null) {
            val n = activity.note(message ?: "", if (messageOk) Palette.accent else Palette.negative)
            column.addView(n)
        } else if (last != 0L) {
            val who = if (settings.lastCheckAuto) "automatically" else "by you"
            column.addView(activity.caption("Last checked $who ${timeAgo(last, now)}. ${settings.lastCheckResult}"))
            column.addView(activity.spacer(10))
        }

        // --- checklist ---
        val pairs = settings.symbolList().joinToString(", ") { PlainText.pair(it) }
        val checklist = activity.pageCard()
        checklist.addView(activity.heading("Getting started"))
        checklist.addView(
            activity.stepRow(
                true, "Choose what to practice with",
                "$pairs, using the ${PlainText.strategyTitle(settings.strategy)} strategy.", "Change"
            ) { go(Tab.SETTINGS) }
        )
        checklist.addView(
            activity.stepRow(
                state.lastBarTime.isNotEmpty(), "Run your first check",
                "Tap \"Check the market now\" above.", null, null
            )
        )
        checklist.addView(
            activity.stepRow(
                settings.backgroundUpdates, "Turn on automatic checking",
                "So the bot keeps working while the app is closed.", "Turn on"
            ) { go(Tab.SETTINGS) }
        )
        val count = state.trades.size
        checklist.addView(
            activity.stepRow(
                count >= VerdictBuilder.MIN_TRADES, "Collect ${VerdictBuilder.MIN_TRADES} practice trades",
                "$count of ${VerdictBuilder.MIN_TRADES} so far. Results mean little before that.", null, null
            )
        )
        checklist.addView(activity.progressBar(count * 100 / VerdictBuilder.MIN_TRADES))
        column.addView(checklist)

        // --- verdict ---
        val verdict = VerdictBuilder.fromR(state.trades.map { it.rMultiple }.toDoubleArray())
        val vCard = activity.pageCard()
        vCard.addView(activity.heading("Is this strategy any good?"))
        vCard.addView(activity.pill(verdict.headline, verdictColor(verdict.level)))
        vCard.addView(activity.spacer(8))
        vCard.addView(activity.label(verdict.explanation, 14f))
        if (verdict.trades > 0) {
            vCard.addView(activity.spacer(10))
            vCard.addView(
                activity.statTiles(
                    listOf(
                        verdict.trades.toString() to "Trades",
                        activity.percent(verdict.winRatePct) to "Winners",
                        signedUnits(verdict.averageR) to "Average trade*"
                    )
                )
            )
            vCard.addView(activity.spacer(6))
            vCard.addView(activity.caption("* Measured in risk units: 1.00 means a trade made as much as it was prepared to lose."))
        }
        vCard.addView(activity.divider())
        vCard.addView(
            activity.caption(
                "Earlier tests of all three built-in strategies on years of past prices did not find one that reliably made money " +
                    "after trading costs. Practice trading is how we check that with live prices before risking anything."
            )
        )
        column.addView(vCard)

        // --- live trading ---
        val live = activity.card()
        val liveTop = activity.row()
        liveTop.addView(activity.heading("Real-money trading"), LinearLayout.LayoutParams(0, WRAP, 1f))
        liveTop.addView(activity.pill("Not connected", Palette.muted))
        live.addView(liveTop)
        live.addView(
            activity.label(
                "This app cannot place real orders, on purpose. Real trading will only be added after a strategy proves itself " +
                    "on practice trades, and then only with your approval and safety limits.",
                14f
            )
        )
        live.addView(activity.spacer(8))
        live.addView(activity.smallButtonFull("Read how that will work") { go(Tab.HELP) })
        column.addView(live)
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
                messageOk = outcome.ok
                render()
            }
        }
    }
}
