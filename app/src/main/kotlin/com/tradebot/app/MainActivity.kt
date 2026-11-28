package com.tradebot.app

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.tradebot.core.backtest.BacktestConfig
import com.tradebot.core.backtest.Backtester
import com.tradebot.core.model.Candle
import com.tradebot.core.model.InstrumentSpec
import com.tradebot.core.strategy.TrendPullbackParams
import com.tradebot.core.strategy.TrendPullbackStrategy
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Minimal first screen: proves the signed APK installs, updates, and runs the core engine.
 * The demo uses SYNTHETIC data, so its numbers say nothing about real markets.
 */
class MainActivity : Activity() {

    private lateinit var output: TextView
    private lateinit var button: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()
        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
        } catch (e: Exception) {
            "?"
        }

        val title = TextView(this).apply {
            text = "TradeBot v$version"
            textSize = 24f
        }
        val note = TextView(this).apply {
            text = "Demo backtest on synthetic data. Not a prediction and not financial advice."
            setPadding(0, pad / 2, 0, pad / 2)
        }
        button = Button(this).apply {
            text = "Run demo backtest"
            setOnClickListener { runDemo() }
        }
        output = TextView(this).apply {
            text = "Tap the button to run."
            setPadding(0, pad, 0, 0)
            setTextIsSelectable(true)
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(title)
            addView(note)
            addView(button)
            addView(output)
        }
        val scroll = ScrollView(this).apply {
            fitsSystemWindows = true // keeps content clear of the status bar on Android 15+
            addView(content)
        }
        setContentView(scroll)
    }

    private fun runDemo() {
        button.isEnabled = false
        output.text = "Running..."
        thread {
            val text = try {
                backtestDemo()
            } catch (e: Exception) {
                "Error: ${e.message}"
            }
            runOnUiThread {
                output.text = text
                button.isEnabled = true
            }
        }
    }

    private fun backtestDemo(): String {
        val candles = syntheticCandles(3000)
        val spec = InstrumentSpec("DEMO", pipSize = 0.0001)
        val strategy = TrendPullbackStrategy(TrendPullbackParams(adxMin = 0.0))
        val result = Backtester(spec, BacktestConfig()).run(candles, strategy)
        val s = result.stats
        return String.format(
            Locale.US,
            "Bars: %d\nTrades: %d\nWin rate: %.1f%%\nProfit factor: %.2f\n" +
                "Expectancy: %.2f R\nMax drawdown: %.1f%%\nNet profit: %.2f\nFinal equity: %.2f",
            candles.size, s.totalTrades, s.winRate * 100.0, s.profitFactor,
            s.expectancyR, s.maxDrawdownPct, s.netProfit, result.finalEquity
        )
    }

    private fun syntheticCandles(n: Int): List<Candle> {
        val rnd = Random(7)
        var prevClose = 1.0
        return List(n) { i ->
            val c = 1.0 + 0.001 * (0.02 * i + 3.0 * sin(i / 15.0) + rnd.nextDouble(-0.3, 0.3))
            val o = prevClose
            val h = max(o, c) + rnd.nextDouble(0.0, 0.0002)
            val l = min(o, c) - rnd.nextDouble(0.0, 0.0002)
            prevClose = c
            Candle(i * 3_600_000L, o, h, l, c)
        }
    }
}
