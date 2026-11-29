package com.tradebot.app.ui

import android.app.Activity
import android.text.InputType
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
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
import com.tradebot.core.validation.PooledReport
import com.tradebot.core.validation.StrategyCatalog
import com.tradebot.core.validation.WalkForward
import com.tradebot.core.validation.WalkForwardConfig
import com.tradebot.core.validation.WalkForwardReport
import kotlin.concurrent.thread

/** Honest walk-forward research on one symbol: parameters are chosen on past data and tested on unseen data. */
class BacktestScreen(
    private val activity: Activity,
    private val settings: AppSettings
) : Screen {

    private val scroll = ScrollView(activity)
    private val column = LinearLayout(activity)
    private val symbolInput = EditText(activity)
    private val strategySpinner = Spinner(activity)
    private val intervalSpinner = Spinner(activity)
    private val output = activity.mono("Choose settings and tap Run.")
    private val description = activity.label("", 12f, color = Palette.muted)
    private val runButton: Button
    private val replayButton: Button
    private var synced = false

    override val view: View get() = scroll

    init {
        column.orientation = LinearLayout.VERTICAL
        column.setPadding(activity.dp(16), activity.dp(16), activity.dp(16), activity.dp(16))

        val form = activity.card()
        form.addView(activity.label("Research backtest", 16f, true))
        form.addView(
            activity.label(
                "Downloads price history, picks settings on past data and tests them on data it has not seen " +
                    "(walk-forward). The newest 20% of the history stays locked and is not used here.",
                12f, color = Palette.muted
            )
        )
        form.addView(activity.spacer(8))

        form.addView(activity.label("Symbol", 13f, color = Palette.muted))
        symbolInput.setText("EURUSD")
        symbolInput.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        symbolInput.setSingleLine(true)
        form.addView(symbolInput)

        form.addView(activity.label("Strategy", 13f, color = Palette.muted))
        strategySpinner.adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, StrategyCatalog.names)
        form.addView(strategySpinner)
        form.addView(description)

        form.addView(activity.label("Bar size", 13f, color = Palette.muted))
        intervalSpinner.adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, listOf("1h", "1d"))
        form.addView(intervalSpinner)
        column.addView(form)

        runButton = activity.actionButton("Run backtest") { run() }
        column.addView(runButton)
        replayButton = activity.actionButton("Replay as paper trading") { replay() }
        column.addView(replayButton)
        column.addView(
            activity.label(
                "Replay starts a fresh fake account about 1000 hourly bars (250 daily) ago and feeds it every bar since, " +
                    "using the strategy's default settings, your costs and your risk limits. It rehearses the paper engine " +
                    "on real history. It is not proof that a strategy works.",
                12f, color = Palette.muted
            )
        )
        column.addView(activity.spacer(12))

        val outCard = activity.card()
        outCard.addView(output)
        column.addView(outCard)

        scroll.addView(column)
        updateDescription()
        strategySpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, v: View?, position: Int, id: Long) {
                updateDescription()
            }

            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
        }
    }

    private fun updateDescription() {
        val name = strategySpinner.selectedItem as? String ?: return
        description.text = StrategyCatalog.description(name)
    }

    override fun onShow() {
        if (!synced) {
            synced = true
            strategySpinner.setSelection(StrategyCatalog.names.indexOf(settings.strategy).coerceAtLeast(0))
            intervalSpinner.setSelection(if (settings.interval == "1d") 1 else 0)
            updateDescription()
        }
    }

    private fun run() {
        val symbol = symbolInput.text.toString().trim().uppercase()
        if (symbol.isEmpty()) {
            output.text = "Enter a symbol such as EURUSD."
            return
        }
        val strategyName = strategySpinner.selectedItem as String
        val interval = intervalSpinner.selectedItem as String
        val spread = settings.spreadPips
        val slippage = settings.slippagePips

        runButton.isEnabled = false
        replayButton.isEnabled = false
        output.text = "Downloading history and testing. This can take a minute on a phone..."
        thread {
            val text = try {
                backtest(symbol, strategyName, interval, spread, slippage)
            } catch (e: Exception) {
                "Backtest failed: ${e.message}"
            }
            activity.runOnUiThread {
                output.text = text
                runButton.isEnabled = true
                replayButton.isEnabled = true
            }
        }
    }

    private fun replay() {
        val symbol = symbolInput.text.toString().trim().uppercase()
        if (symbol.isEmpty()) {
            output.text = "Enter a symbol such as EURUSD."
            return
        }
        val strategyName = strategySpinner.selectedItem as String
        val interval = intervalSpinner.selectedItem as String
        runButton.isEnabled = false
        replayButton.isEnabled = false
        output.text = "Downloading history and replaying..."
        thread {
            val text = try {
                replayText(symbol, strategyName, interval)
            } catch (e: Exception) {
                "Replay failed: ${e.message}"
            }
            activity.runOnUiThread {
                output.text = text
                runButton.isEnabled = true
                replayButton.isEnabled = true
            }
        }
    }

    private fun replayText(symbol: String, strategyName: String, interval: String): String {
        val now = System.currentTimeMillis()
        val candles = YahooRequest.closedOnly(AndroidFeed.fetch(symbol, interval, true), interval, now)
        if (candles.isEmpty()) return "No price history was returned for $symbol."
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
        val first = candles[candles.size - bars]
        val header = StringBuilder()
        header.appendLine("REPLAY: $strategyName on $symbol, $interval bars")
        header.appendLine("Started with ${money(settings.startEquity)} fake money before ${utcTime(first.time)}")
        header.appendLine("Replayed ${result.barsReplayed} bars up to ${utcTime(candles.last().time)}")
        header.appendLine("Costs: spread ${settings.spreadPips} + slippage ${settings.slippagePips} pips")
        header.appendLine("This rehearses the machinery. It is not evidence of an edge.")
        header.appendLine()
        return header.toString() + PaperReport.format(result.state)
    }

    private fun backtest(symbol: String, strategyName: String, interval: String, spread: Double, slippage: Double): String {
        val now = System.currentTimeMillis()
        val candles = YahooRequest.closedOnly(AndroidFeed.fetch(symbol, interval, true), interval, now)
        if (candles.isEmpty()) return "No price history was returned for $symbol."

        val train = if (interval == "1h") 5000 else 1500
        val test = if (interval == "1h") 1500 else 500
        val holdStart = (candles.size * 0.8).toInt()
        val research = candles.subList(0, holdStart)
        if (research.size < train + test) {
            return "Not enough history for $symbol on $interval bars: ${research.size} usable bars, " +
                "need at least ${train + test}. Try the other bar size."
        }

        val pip = if (symbol.contains("JPY")) 0.01 else 0.0001
        val walkForward = WalkForward(
            spec = InstrumentSpec(symbol, pip),
            backtestConfig = BacktestConfig(spreadPips = spread, slippagePips = slippage),
            config = WalkForwardConfig(trainBars = train, testBars = test)
        )
        val result = walkForward.run(research, StrategyCatalog.grid(strategyName))

        val header = StringBuilder()
        header.appendLine("$strategyName on $symbol, $interval bars")
        header.appendLine("History: ${utcTime(candles.first().time)} to ${utcTime(candles.last().time)} (${candles.size} bars)")
        header.appendLine("Research part: ${research.size} bars. Newest ${candles.size - holdStart} bars stay locked.")
        header.appendLine("Costs: spread $spread pips + slippage $slippage pips (change in Settings)")
        header.appendLine()
        return header.toString() + PooledReport.format(strategyName, listOf(symbol to result)) +
            "\n" + WalkForwardReport.format(result)
    }
}
