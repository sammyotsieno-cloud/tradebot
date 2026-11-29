package com.tradebot.app.ui

import android.app.Activity
import android.app.AlertDialog
import android.text.InputType
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.Toast
import com.tradebot.app.AppSettings
import com.tradebot.app.BackgroundScheduler
import com.tradebot.app.PaperUpdater
import com.tradebot.app.PaperStore
import com.tradebot.core.validation.StrategyCatalog
import java.util.Locale

/** Paper-trading choices, costs, risk limits and the account reset. Live trading is not available. */
class SettingsScreen(
    private val activity: Activity,
    private val settings: AppSettings,
    private val store: PaperStore
) : Screen {

    private val scroll = ScrollView(activity)
    private val column = LinearLayout(activity)

    private val strategySpinner = Spinner(activity)
    private val intervalSpinner = Spinner(activity)
    private val symbolsInput = EditText(activity)
    private val spreadInput = EditText(activity)
    private val slippageInput = EditText(activity)
    private val dailyLossInput = EditText(activity)
    private val drawdownInput = EditText(activity)
    private val maxOpenInput = EditText(activity)
    private val equityInput = EditText(activity)
    private val backgroundSwitch = Switch(activity)

    override val view: View get() = scroll

    init {
        column.orientation = LinearLayout.VERTICAL
        column.setPadding(activity.dp(16), activity.dp(16), activity.dp(16), activity.dp(16))
        scroll.addView(column)

        val trading = activity.card()
        trading.addView(activity.label("Paper trading", 16f, true))
        trading.addView(activity.label("Strategy", 13f, color = Palette.muted))
        strategySpinner.adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, StrategyCatalog.names)
        trading.addView(strategySpinner)
        trading.addView(activity.label("Bar size", 13f, color = Palette.muted))
        intervalSpinner.adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, listOf("1h", "1d"))
        trading.addView(intervalSpinner)
        trading.addView(activity.label("Symbols, separated by commas (keep it to a few)", 13f, color = Palette.muted))
        symbolsInput.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        symbolsInput.setSingleLine(true)
        trading.addView(symbolsInput)
        trading.addView(activity.label("Starting fake equity (used when the account is created or reset)", 13f, color = Palette.muted))
        number(equityInput, false)
        trading.addView(equityInput)
        backgroundSwitch.text = "Update automatically in the background"
        trading.addView(activity.spacer(8))
        trading.addView(backgroundSwitch)
        trading.addView(
            activity.label(
                "Android chooses the exact time (about hourly for 1h bars, about every 6 hours for daily bars) and may " +
                    "be late when the phone is idle or in battery saver. Late updates still process every bar in order, so " +
                    "they change when you see a trade, not which trades happen.",
                12f, color = Palette.muted
            )
        )
        column.addView(trading)

        val costs = activity.card()
        costs.addView(activity.label("Costs", 16f, true))
        costs.addView(
            activity.label(
                "Use your broker's real all-in cost per trade, in pips. Optimistic costs make results look better than they will be.",
                12f, color = Palette.muted
            )
        )
        costs.addView(activity.label("Spread (pips)", 13f, color = Palette.muted))
        number(spreadInput, true)
        costs.addView(spreadInput)
        costs.addView(activity.label("Slippage (pips)", 13f, color = Palette.muted))
        number(slippageInput, true)
        costs.addView(slippageInput)
        column.addView(costs)

        val risk = activity.card()
        risk.addView(activity.label("Risk limits", 16f, true))
        risk.addView(activity.label("Stop new trades when the day's loss reaches (% of equity)", 13f, color = Palette.muted))
        number(dailyLossInput, true)
        risk.addView(dailyLossInput)
        risk.addView(activity.label("Kill switch: halt everything at this drawdown (%)", 13f, color = Palette.muted))
        number(drawdownInput, true)
        risk.addView(drawdownInput)
        risk.addView(activity.label("Maximum open positions", 13f, color = Palette.muted))
        maxOpenInput.inputType = InputType.TYPE_CLASS_NUMBER
        maxOpenInput.setSingleLine(true)
        risk.addView(maxOpenInput)
        column.addView(risk)

        column.addView(activity.actionButton("Save settings") { save() })

        val reset = activity.card()
        reset.addView(activity.label("Reset paper account", 16f, true))
        reset.addView(
            activity.label(
                "Deletes the fake account, its trades and the kill-switch state, and starts again from the starting equity.",
                12f, color = Palette.muted
            )
        )
        reset.addView(activity.spacer(8))
        reset.addView(activity.actionButton("Reset paper account") { confirmReset() })
        column.addView(reset)

        val live = activity.card()
        live.addView(activity.label("Live trading", 16f, true))
        live.addView(
            activity.label(
                "Not available. This app cannot place real orders. Live trading will only be considered after a strategy " +
                    "shows a real edge on data it was never tuned on, and then only with a kill switch and your approval.",
                13f, color = Palette.muted
            )
        )
        column.addView(live)
    }

    private fun number(input: EditText, decimal: Boolean) {
        input.inputType = InputType.TYPE_CLASS_NUMBER or (if (decimal) InputType.TYPE_NUMBER_FLAG_DECIMAL else 0)
        input.setSingleLine(true)
    }

    override fun onShow() {
        strategySpinner.setSelection(StrategyCatalog.names.indexOf(settings.strategy).coerceAtLeast(0))
        intervalSpinner.setSelection(if (settings.interval == "1d") 1 else 0)
        symbolsInput.setText(settings.symbols)
        spreadInput.setText(fmt(settings.spreadPips))
        slippageInput.setText(fmt(settings.slippagePips))
        dailyLossInput.setText(fmt(settings.maxDailyLossPct))
        drawdownInput.setText(fmt(settings.maxDrawdownPct))
        maxOpenInput.setText(settings.maxOpenPositions.toString())
        equityInput.setText(String.format(Locale.US, "%.0f", settings.startEquity))
        backgroundSwitch.isChecked = settings.backgroundUpdates
    }

    private fun fmt(v: Double): String = String.format(Locale.US, "%s", v)

    private fun save() {
        val symbols = symbolsInput.text.toString().split(',').map { it.trim().uppercase() }.filter { it.isNotEmpty() }
        val spread = spreadInput.text.toString().toDoubleOrNull()
        val slippage = slippageInput.text.toString().toDoubleOrNull()
        val dailyLoss = dailyLossInput.text.toString().toDoubleOrNull()
        val drawdown = drawdownInput.text.toString().toDoubleOrNull()
        val maxOpen = maxOpenInput.text.toString().toIntOrNull()
        val equity = equityInput.text.toString().toDoubleOrNull()

        val problem = when {
            symbols.isEmpty() -> "Enter at least one symbol."
            symbols.size > 5 -> "Use at most 5 symbols."
            spread == null || spread < 0.0 -> "Spread must be a number, 0 or more."
            slippage == null || slippage < 0.0 -> "Slippage must be a number, 0 or more."
            dailyLoss == null || dailyLoss <= 0.0 || dailyLoss > 100.0 -> "Daily loss limit must be between 0 and 100."
            drawdown == null || drawdown <= 0.0 || drawdown > 100.0 -> "Drawdown limit must be between 0 and 100."
            maxOpen == null || maxOpen < 1 -> "Maximum open positions must be at least 1."
            equity == null || equity <= 0.0 -> "Starting equity must be more than 0."
            else -> null
        }
        if (problem != null) {
            Toast.makeText(activity, problem, Toast.LENGTH_LONG).show()
            return
        }

        val newInterval = intervalSpinner.selectedItem as String
        val newSymbols = symbols.joinToString(",")
        val changesData = newInterval != settings.interval || newSymbols != settings.symbols
        val applyAll = {
            settings.strategy = strategySpinner.selectedItem as String
            settings.interval = newInterval
            settings.symbols = newSymbols
            settings.spreadPips = spread!!
            settings.slippagePips = slippage!!
            settings.maxDailyLossPct = dailyLoss!!
            settings.maxDrawdownPct = drawdown!!
            settings.maxOpenPositions = maxOpen!!
            settings.startEquity = equity!!
            settings.backgroundUpdates = backgroundSwitch.isChecked
            val scheduleProblem = BackgroundScheduler.apply(activity, settings)
            Toast.makeText(activity, scheduleProblem ?: "Saved", Toast.LENGTH_LONG).show()
        }

        if (changesData && store.exists()) {
            AlertDialog.Builder(activity)
                .setTitle("Change bar size or symbols?")
                .setMessage(
                    "Your paper account already has history. Changing the bar size or symbols mixes results from " +
                        "different setups. Resetting the paper account afterwards is recommended."
                )
                .setPositiveButton("Save anyway") { _, _ -> applyAll() }
                .setNegativeButton("Cancel", null)
                .show()
        } else {
            applyAll()
        }
    }

    private fun confirmReset() {
        AlertDialog.Builder(activity)
            .setTitle("Reset paper account?")
            .setMessage("All paper trades and the kill-switch state will be deleted. This cannot be undone.")
            .setPositiveButton("Reset") { _, _ ->
                PaperUpdater.withLock { store.delete() }
                Toast.makeText(activity, "Paper account reset", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
