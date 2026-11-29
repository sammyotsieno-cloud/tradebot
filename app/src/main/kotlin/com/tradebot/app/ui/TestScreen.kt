package com.tradebot.app.ui

import android.app.Activity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import com.tradebot.app.AndroidFeed
import com.tradebot.app.AppSettings
import com.tradebot.core.backtest.BacktestConfig
import com.tradebot.core.data.YahooRequest
import com.tradebot.core.model.InstrumentSpec
import com.tradebot.core.paper.PaperReplay
import com.tradebot.core.paper.PaperReport
import com.tradebot.core.paper.PaperSettings
import com.tradebot.core.plain.PlainText
import com.tradebot.core.plain.Verdict
import com.tradebot.core.plain.VerdictBuilder
import com.tradebot.core.validation.PooledReport
import com.tradebot.core.validation.StrategyCatalog
import com.tradebot.core.validation.WalkForward
import com.tradebot.core.validation.WalkForwardConfig
import com.tradebot.core.validation.WalkForwardReport
import java.util.Locale
import kotlin.concurrent.thread

/** Try a strategy on past prices, without waiting weeks for live results. */
class TestScreen(
    private val activity: Activity,
    private val settings: AppSettings
) : Screen {

    override val title = "Test on past prices"
    override val subtitle = "See how a strategy would have done"

    private val scroll = ScrollView(activity)
    private val column = LinearLayout(activity)
    private val pairSpinner = Spinner(activity)
    private val strategySpinner = Spinner(activity)
    private val dataSpinner = Spinner(activity)
    private val description = activity.caption("")
    private val results = LinearLayout(activity)
    private val testButton: Button
    private val replayButton: Button
    private var synced = false

    override val view: View get() = scroll

    init {
        column.orientation = LinearLayout.VERTICAL
        column.setPadding(activity.dp(16), activity.dp(16), activity.dp(16), activity.dp(24))

        val intro = activity.card()
        intro.addView(activity.heading("Test a strategy on past prices"))
        intro.addView(
            activity.label(
                "This is a fast way to see how a strategy would have done, using real prices from the past. " +
                    "It is much quicker than practice trading, but only a guide. Past results do not promise future ones.",
                14f
            )
        )
        column.addView(intro)

        val form = activity.card()
        form.addView(activity.label("1. Currency pair", 14f, true))
        pairSpinner.adapter = ArrayAdapter(
            activity, android.R.layout.simple_spinner_dropdown_item, PlainText.majorPairs.map { PlainText.pair(it) }
        )
        form.addView(activity.dropdown(pairSpinner))
        form.addView(activity.spacer(10))

        form.addView(activity.label("2. Strategy", 14f, true))
        strategySpinner.adapter = ArrayAdapter(
            activity, android.R.layout.simple_spinner_dropdown_item, StrategyCatalog.names.map { PlainText.strategyTitle(it) }
        )
        form.addView(activity.dropdown(strategySpinner))
        form.addView(description)
        form.addView(activity.spacer(10))

        form.addView(activity.label("3. Price data", 14f, true))
        dataSpinner.adapter = ArrayAdapter(
            activity, android.R.layout.simple_spinner_dropdown_item,
            listOf("Hourly prices (about 2 years)", "Daily prices (about 20 years)")
        )
        form.addView(activity.dropdown(dataSpinner))
        column.addView(form)

        testButton = activity.actionButton("Run the strict test") { runTest() }
        column.addView(testButton)
        column.addView(
            activity.caption(
                "Strict test: the bot picks its settings using older prices, then is graded only on newer prices it has not seen. " +
                    "This is the honest one. It can take a minute or two on a phone."
            )
        )
        column.addView(activity.spacer(14))

        replayButton = activity.actionButton("Replay as practice trading", ButtonKind.SECONDARY) { runReplay() }
        column.addView(replayButton)
        column.addView(
            activity.caption(
                "Replay: starts a fresh practice account about 1000 hours (250 days) ago and feeds it every bar since, exactly like " +
                    "live use. It rehearses the app on real history in seconds. It is not proof that a strategy works."
            )
        )
        column.addView(activity.spacer(14))

        results.orientation = LinearLayout.VERTICAL
        column.addView(results)
        scroll.addView(column)

        strategySpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, position: Int, id: Long) {
                description.text = PlainText.strategyPlain(StrategyCatalog.names[position])
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        description.text = PlainText.strategyPlain(StrategyCatalog.names[0])
    }

    override fun onShow() {
        if (!synced) {
            synced = true
            strategySpinner.setSelection(StrategyCatalog.names.indexOf(settings.strategy).coerceAtLeast(0))
            dataSpinner.setSelection(if (settings.interval == "1d") 1 else 0)
            val first = settings.symbolList().firstOrNull()
            pairSpinner.setSelection(PlainText.majorPairs.indexOf(first).coerceAtLeast(0))
        }
    }

    private fun setBusy(busy: Boolean, text: String?) {
        testButton.isEnabled = !busy
        replayButton.isEnabled = !busy
        results.removeAllViews()
        if (busy && text != null) {
            val c = activity.card()
            c.addView(activity.loadingRow(text))
            results.addView(c)
        }
    }

    private fun runTest() {
        val symbol = PlainText.majorPairs[pairSpinner.selectedItemPosition]
        val strategy = StrategyCatalog.names[strategySpinner.selectedItemPosition]
        val interval = if (dataSpinner.selectedItemPosition == 1) "1d" else "1h"
        val spread = settings.spreadPips
        val slippage = settings.slippagePips
        setBusy(true, "Downloading prices and testing. Please keep the app open...")
        thread {
            val view: View = try {
                strictTest(symbol, strategy, interval, spread, slippage)
            } catch (e: Exception) {
                failure("The test could not finish: ${e.message}")
            }
            activity.runOnUiThread {
                results.removeAllViews()
                results.addView(view)
                testButton.isEnabled = true
                replayButton.isEnabled = true
            }
        }
    }

    private fun runReplay() {
        val symbol = PlainText.majorPairs[pairSpinner.selectedItemPosition]
        val strategy = StrategyCatalog.names[strategySpinner.selectedItemPosition]
        val interval = if (dataSpinner.selectedItemPosition == 1) "1d" else "1h"
        setBusy(true, "Downloading prices and replaying...")
        thread {
            val view: View = try {
                replay(symbol, strategy, interval)
            } catch (e: Exception) {
                failure("The replay could not finish: ${e.message}")
            }
            activity.runOnUiThread {
                results.removeAllViews()
                results.addView(view)
                testButton.isEnabled = true
                replayButton.isEnabled = true
            }
        }
    }

    private fun failure(text: String): View {
        val c = activity.card()
        c.addView(activity.pill("Problem", Palette.negative))
        c.addView(activity.spacer(8))
        c.addView(activity.label(text, 14f))
        return c
    }

    private fun verdictCard(headline: String, verdict: Verdict, extra: List<Pair<String, String>>): LinearLayout {
        val c = activity.pageCard()
        c.addView(activity.heading(headline))
        c.addView(activity.pill(verdict.headline, verdictColor(verdict.level)))
        c.addView(activity.spacer(8))
        c.addView(activity.label(verdict.explanation, 14f))
        c.addView(activity.spacer(10))
        val tiles = ArrayList<Pair<String, String>>()
        tiles.add(verdict.trades.toString() to "Trades")
        tiles.add((if (verdict.trades == 0) "-" else activity.percent(verdict.winRatePct)) to "Winners")
        tiles.add((if (verdict.trades == 0) "-" else signedUnits(verdict.averageR)) to "Average trade*")
        c.addView(activity.statTiles(tiles))
        if (extra.isNotEmpty()) {
            c.addView(activity.spacer(8))
            c.addView(activity.statTiles(extra))
        }
        c.addView(activity.spacer(6))
        c.addView(activity.caption("* In risk units: 1.00 means a trade made as much as it was prepared to lose."))
        return c
    }

    private fun strictTest(symbol: String, strategyName: String, interval: String, spread: Double, slippage: Double): View {
        val now = System.currentTimeMillis()
        val candles = YahooRequest.closedOnly(AndroidFeed.fetch(symbol, interval, true), interval, now)
        if (candles.isEmpty()) return failure("No price history came back for ${PlainText.pair(symbol)}.")

        val train = if (interval == "1h") 5000 else 1500
        val test = if (interval == "1h") 1500 else 500
        val holdStart = (candles.size * 0.8).toInt()
        val research = candles.subList(0, holdStart)
        if (research.size < train + test) {
            return failure(
                "Not enough price history for ${PlainText.pair(symbol)} at this bar size: ${research.size} usable bars, " +
                    "at least ${train + test} are needed. Try the other price data option."
            )
        }

        val pip = if (symbol.contains("JPY")) 0.01 else 0.0001
        val walkForward = WalkForward(
            spec = InstrumentSpec(symbol, pip),
            backtestConfig = BacktestConfig(spreadPips = spread, slippagePips = slippage),
            config = WalkForwardConfig(trainBars = train, testBars = test)
        )
        val result = walkForward.run(research, StrategyCatalog.grid(strategyName))
        val verdict = VerdictBuilder.fromR(result.outOfSampleTrades.map { it.rMultiple }.toDoubleArray())

        val box = LinearLayout(activity)
        box.orientation = LinearLayout.VERTICAL
        val extra = listOf(
            money(10_000.0) to "Started with",
            money(result.finalEquity) to "Ended with",
            (if (result.tradedFolds == 0) "-" else "${result.tradedFolds}/${result.folds.size}") to "Periods traded"
        )
        box.addView(verdictCard("${PlainText.strategyTitle(strategyName)} on ${PlainText.pair(symbol)}", verdict, extra))

        val info = activity.card()
        info.addView(activity.label("What was tested", 15f, true))
        info.addView(
            activity.caption(
                "Prices from ${localTime(research.first().time)} to ${localTime(research.last().time)} (${research.size} bars). " +
                    "The newest ${candles.size - holdStart} bars were kept locked and not used. " +
                    "Trading costs: spread ${settings.spreadPips} pips plus slippage ${settings.slippagePips} pips per trade. " +
                    "\"Periods traded\" counts the test periods in which the bot found settings it trusted enough to trade."
            )
        )
        val raw = PooledReport.format(strategyName, listOf(symbol to result)) + "\n" + WalkForwardReport.format(result)
        info.addView(activity.collapsible("Technical details", activity.mono(raw, 10f)))
        box.addView(info)
        return box
    }

    private fun replay(symbol: String, strategyName: String, interval: String): View {
        val now = System.currentTimeMillis()
        val candles = YahooRequest.closedOnly(AndroidFeed.fetch(symbol, interval, true), interval, now)
        if (candles.isEmpty()) return failure("No price history came back for ${PlainText.pair(symbol)}.")
        val bars = if (interval == "1h") 1000 else 250
        val paperSettings = PaperSettings(
            strategy = strategyName,
            symbols = listOf(symbol),
            interval = interval,
            spreadPips = settings.spreadPips,
            slippagePips = settings.slippagePips,
            limits = settings.toPaperSettings().limits
        )
        val result = PaperReplay.run(mapOf(symbol to candles), paperSettings, settings.startEquity, bars)
        val state = result.state
        val pnl = state.trades.sumOf { it.pnl }
        val verdict = VerdictBuilder.fromR(state.trades.map { it.rMultiple }.toDoubleArray())
        val change = if (settings.startEquity > 0.0) pnl / settings.startEquity * 100.0 else 0.0

        val box = LinearLayout(activity)
        box.orientation = LinearLayout.VERTICAL
        val extra = listOf(
            money(settings.startEquity) to "Started with",
            money(state.equity) to "Ended with",
            String.format(Locale.US, "%+.1f%%", change) to "Change"
        )
        box.addView(verdictCard("Replay: ${PlainText.strategyTitle(strategyName)} on ${PlainText.pair(symbol)}", verdict, extra))

        val info = activity.card()
        info.addView(activity.label("What was replayed", 15f, true))
        info.addView(
            activity.caption(
                "A fresh practice account started on ${localTime(candles[candles.size - bars].time)} and was fed ${result.barsReplayed} bars " +
                    "up to ${localTime(candles.last().time)}. It used the strategy's default settings, your costs and your safety limits. " +
                    (if (state.halted) "The safety limit stopped it: ${state.haltReason}. " else "")
            )
        )
        info.addView(activity.collapsible("Technical details", activity.mono(PaperReport.format(state), 10f)))
        box.addView(info)
        return box
    }
}
