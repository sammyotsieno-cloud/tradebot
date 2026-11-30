package com.tradebot.app.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.res.ColorStateList
import android.text.InputType
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.Toast
import com.tradebot.app.AppSettings
import com.tradebot.app.BackgroundScheduler
import com.tradebot.app.Notifier
import com.tradebot.app.PaperStore
import com.tradebot.app.PaperUpdater
import com.tradebot.core.plain.PlainText
import com.tradebot.core.validation.StrategyCatalog
import java.util.Locale

/** Every choice in one place, in plain words. Live trading is not available. */
class SettingsScreen(
    private val activity: Activity,
    private val settings: AppSettings,
    private val store: PaperStore
) : Screen {

    override val title = "Settings"
    override val subtitle = "Make the bot work the way you want"

    private val scroll = ScrollView(activity)
    private val column = LinearLayout(activity)

    private val nameInput = EditText(activity)
    private val strategySpinner = Spinner(activity)
    private val intervalSpinner = Spinner(activity)
    private val strategyNote = activity.caption("")
    private val pairBoxes = LinkedHashMap<String, CheckBox>()
    private val backgroundSwitch = Switch(activity)
    private val notifySwitch = Switch(activity)
    private val spreadInput = EditText(activity)
    private val slippageInput = EditText(activity)
    private val dailyLossInput = EditText(activity)
    private val drawdownInput = EditText(activity)
    private val maxOpenInput = EditText(activity)
    private val equityInput = EditText(activity)

    override val view: View get() = scroll

    init {
        column.orientation = LinearLayout.VERTICAL
        column.setPadding(activity.dp(16), activity.dp(16), activity.dp(16), activity.dp(24))
        scroll.addView(column)

        // --- you ---
        val you = activity.card()
        you.addView(activity.heading("About you"))
        you.addView(activity.caption("Your name, for the greeting on the Home screen. Optional."))
        nameInput.setSingleLine(true)
        nameInput.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        activity.styleField(nameInput)
        you.addView(nameInput)
        column.addView(you)

        // --- what to practice ---
        val what = activity.card()
        what.addView(activity.heading("What to practice with"))
        what.addView(activity.label("Currency pairs (pick up to 5)", 14f, true))
        what.addView(activity.caption("A pair is two currencies traded against each other, like the euro against the US dollar."))
        val symbols = settings.symbolList()
        val all = ArrayList<String>(PlainText.majorPairs)
        for (s in symbols) if (!all.contains(s)) all.add(s)
        var rowBox: LinearLayout? = null
        all.forEachIndexed { i, symbol ->
            if (i % 2 == 0) {
                rowBox = LinearLayout(activity)
                rowBox!!.orientation = LinearLayout.HORIZONTAL
                rowBox!!.layoutParams = LinearLayout.LayoutParams(MATCH, WRAP)
                what.addView(rowBox)
            }
            val box = CheckBox(activity)
            box.text = PlainText.pair(symbol)
            box.typeface = serif(false)
            box.textSize = 15f
            box.setTextColor(Palette.text)
            box.buttonTintList = ColorStateList.valueOf(Palette.accent)
            pairBoxes[symbol] = box
            rowBox!!.addView(box, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        what.addView(activity.spacer(8))

        what.addView(activity.label("Strategy", 14f, true))
        strategySpinner.adapter = ArrayAdapter(
            activity, android.R.layout.simple_spinner_dropdown_item, StrategyCatalog.names.map { PlainText.strategyTitle(it) }
        )
        what.addView(activity.dropdown(strategySpinner))
        what.addView(strategyNote)
        strategySpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, position: Int, id: Long) {
                strategyNote.text = PlainText.strategyPlain(StrategyCatalog.names[position])
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        what.addView(activity.spacer(10))

        what.addView(activity.label("How often the bot looks", 14f, true))
        intervalSpinner.adapter = ArrayAdapter(
            activity, android.R.layout.simple_spinner_dropdown_item, listOf("Every hour (recommended)", "Once a day")
        )
        what.addView(activity.dropdown(intervalSpinner))
        what.addView(activity.caption("Hourly gives more trades, so you learn faster. Daily trades are rarer and slower to judge."))
        column.addView(what)

        // --- automatic checking ---
        val auto = activity.card()
        auto.addView(activity.heading("Automatic checking"))
        styleSwitch(backgroundSwitch, "Check the market automatically")
        auto.addView(backgroundSwitch)
        auto.addView(
            activity.caption(
                "Android runs a check about every hour (about every 6 hours for daily mode), even when the app is closed. " +
                    "The exact time is up to Android and can be late when the phone is idle or in battery saver. " +
                    "Late checks still process every bar in order, so they change when you see a trade, not which trades happen."
            )
        )
        auto.addView(activity.spacer(6))
        auto.addView(
            activity.note(
                "If it never runs: open your phone's battery settings for TradeBot and choose Unrestricted or No restrictions. " +
                    "Some phone brands stop background apps aggressively."
            )
        )
        styleSwitch(notifySwitch, "Notify me about practice trades")
        auto.addView(notifySwitch)
        auto.addView(activity.caption("A short phone notification when a practice trade opens or closes, or a safety stop happens."))
        notifySwitch.setOnCheckedChangeListener { _, checked -> if (checked) Notifier.askPermission(activity) }
        column.addView(auto)

        // --- costs ---
        val costs = activity.card()
        costs.addView(activity.heading("Trading costs"))
        costs.addView(
            activity.note(
                "Every trade costs something. Use realistic numbers: optimistic costs make results look better than real trading will be.",
                Palette.accent
            )
        )
        costs.addView(activity.label("Broker fee per trade (spread), in pips", 14f, true))
        costs.addView(activity.caption("The small gap between the buy and sell price. A pip is the smallest usual price step, 0.0001 for most pairs. 1.0 is a cautious starting point."))
        number(spreadInput, true)
        costs.addView(spreadInput)
        costs.addView(activity.label("Price slip per trade (slippage), in pips", 14f, true))
        costs.addView(activity.caption("Fast markets sometimes fill you at a slightly worse price than you saw."))
        number(slippageInput, true)
        costs.addView(slippageInput)
        column.addView(costs)

        // --- safety ---
        val safety = activity.card()
        safety.addView(activity.heading("Safety limits"))
        safety.addView(activity.caption("These protect the account when things go badly. They apply to practice trading now and will apply to real trading later."))
        safety.addView(activity.spacer(8))
        safety.addView(activity.label("Stop opening new trades for the day after losing this much (%)", 14f, true))
        number(dailyLossInput, true)
        safety.addView(dailyLossInput)
        safety.addView(activity.label("Safety stop: halt everything if the balance falls this far from its best (%)", 14f, true))
        safety.addView(activity.caption("Once triggered, nothing new is opened until you reset the practice account."))
        number(drawdownInput, true)
        safety.addView(drawdownInput)
        safety.addView(activity.label("Most trades open at the same time", 14f, true))
        maxOpenInput.inputType = InputType.TYPE_CLASS_NUMBER
        maxOpenInput.setSingleLine(true)
        activity.styleField(maxOpenInput)
        safety.addView(maxOpenInput)
        column.addView(safety)

        // --- practice money ---
        val money = activity.card()
        money.addView(activity.heading("Practice money"))
        money.addView(activity.label("Starting balance (fake dollars)", 14f, true))
        money.addView(activity.caption("Used when the practice account is first created or reset."))
        number(equityInput, false)
        money.addView(equityInput)
        column.addView(money)

        column.addView(activity.actionButton("Save settings") { save() })

        // --- reset ---
        val reset = activity.card()
        reset.addView(activity.heading("Start again"))
        reset.addView(
            activity.label(
                "Deletes the practice account, its trades and any safety stop, and begins again from the starting balance.",
                14f
            )
        )
        reset.addView(activity.spacer(8))
        reset.addView(activity.actionButton("Reset practice account", ButtonKind.DANGER) { confirmReset() })
        column.addView(reset)

        // --- live ---
        val live = activity.card()
        live.addView(activity.heading("Real-money trading"))
        live.addView(
            activity.label(
                "Not available. This app cannot place real orders. It will only be considered after a strategy proves itself on " +
                    "practice trades, and then only with your approval for each session and the safety limits above.",
                14f, false, Palette.muted
            )
        )
        column.addView(live)

        val version = try {
            activity.packageManager.getPackageInfo(activity.packageName, 0).versionName ?: "?"
        } catch (e: Exception) {
            "?"
        }
        column.addView(activity.caption("TradeBot version $version. Practice trading only. Not financial advice."))
    }

    private fun styleSwitch(s: Switch, text: String) {
        s.text = text
        s.typeface = serif(true)
        s.textSize = 15f
        s.setTextColor(Palette.text)
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        s.thumbTintList = ColorStateList(states, intArrayOf(Palette.accent, Palette.muted))
        s.trackTintList = ColorStateList(states, intArrayOf(tint(Palette.accent, 0.45f), tint(Palette.muted, 0.35f)))
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.setMargins(0, activity.dp(6), 0, activity.dp(4))
        s.layoutParams = lp
    }

    private fun number(input: EditText, decimal: Boolean) {
        input.inputType = InputType.TYPE_CLASS_NUMBER or (if (decimal) InputType.TYPE_NUMBER_FLAG_DECIMAL else 0)
        input.setSingleLine(true)
        activity.styleField(input)
    }

    private fun fmt(v: Double): String = String.format(Locale.US, "%s", v)

    override fun onShow() {
        nameInput.setText(settings.userName)
        val chosen = settings.symbolList()
        for ((symbol, box) in pairBoxes) box.isChecked = chosen.contains(symbol)
        strategySpinner.setSelection(StrategyCatalog.names.indexOf(settings.strategy).coerceAtLeast(0))
        intervalSpinner.setSelection(if (settings.interval == "1d") 1 else 0)
        backgroundSwitch.isChecked = settings.backgroundUpdates
        notifySwitch.isChecked = settings.notificationsEnabled
        spreadInput.setText(fmt(settings.spreadPips))
        slippageInput.setText(fmt(settings.slippagePips))
        dailyLossInput.setText(fmt(settings.maxDailyLossPct))
        drawdownInput.setText(fmt(settings.maxDrawdownPct))
        maxOpenInput.setText(settings.maxOpenPositions.toString())
        equityInput.setText(String.format(Locale.US, "%.0f", settings.startEquity))
    }

    private fun save() {
        val symbols = pairBoxes.filter { it.value.isChecked }.keys.toList()
        val spread = spreadInput.text.toString().toDoubleOrNull()
        val slippage = slippageInput.text.toString().toDoubleOrNull()
        val dailyLoss = dailyLossInput.text.toString().toDoubleOrNull()
        val drawdown = drawdownInput.text.toString().toDoubleOrNull()
        val maxOpen = maxOpenInput.text.toString().toIntOrNull()
        val equity = equityInput.text.toString().toDoubleOrNull()

        val problem = when {
            symbols.isEmpty() -> "Pick at least one currency pair."
            symbols.size > 5 -> "Pick at most 5 currency pairs."
            spread == null || spread < 0.0 -> "The broker fee must be a number, 0 or more."
            slippage == null || slippage < 0.0 -> "The price slip must be a number, 0 or more."
            dailyLoss == null || dailyLoss <= 0.0 || dailyLoss > 100.0 -> "The daily loss limit must be between 0 and 100."
            drawdown == null || drawdown <= 0.0 || drawdown > 100.0 -> "The safety stop must be between 0 and 100."
            maxOpen == null || maxOpen < 1 -> "At least 1 trade must be allowed open."
            equity == null || equity <= 0.0 -> "The starting balance must be more than 0."
            else -> null
        }
        if (problem != null) {
            Toast.makeText(activity, problem, Toast.LENGTH_LONG).show()
            return
        }

        val newInterval = if (intervalSpinner.selectedItemPosition == 1) "1d" else "1h"
        val newSymbols = symbols.joinToString(",")
        val changesData = newInterval != settings.interval || newSymbols != settings.symbols
        val applyAll = {
            settings.userName = nameInput.text.toString().trim()
            settings.strategy = StrategyCatalog.names[strategySpinner.selectedItemPosition]
            settings.interval = newInterval
            settings.symbols = newSymbols
            settings.spreadPips = spread!!
            settings.slippagePips = slippage!!
            settings.maxDailyLossPct = dailyLoss!!
            settings.maxDrawdownPct = drawdown!!
            settings.maxOpenPositions = maxOpen!!
            settings.startEquity = equity!!
            settings.backgroundUpdates = backgroundSwitch.isChecked
            settings.notificationsEnabled = notifySwitch.isChecked
            val scheduleProblem = BackgroundScheduler.apply(activity, settings)
            Toast.makeText(activity, if (scheduleProblem == null) "Saved" else "Saved, but " + scheduleProblem, Toast.LENGTH_LONG).show()
        }

        if (changesData && store.exists()) {
            AlertDialog.Builder(activity)
                .setTitle("Change pairs or how often?")
                .setMessage(
                    "Your practice account already has history. Changing the pairs or how often the bot looks mixes results " +
                        "from different setups. Resetting the practice account afterwards is recommended."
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
            .setTitle("Reset the practice account?")
            .setMessage("All practice trades and any safety stop will be deleted. This cannot be undone.")
            .setPositiveButton("Reset") { _, _ ->
                PaperUpdater.withLock { store.delete() }
                Toast.makeText(activity, "Practice account reset", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
