package com.tradebot.cli

import com.tradebot.core.backtest.BacktestConfig
import com.tradebot.core.data.CsvCandleLoader
import com.tradebot.core.model.InstrumentSpec
import com.tradebot.core.validation.TrendPullbackGrid
import com.tradebot.core.validation.WalkForward
import com.tradebot.core.validation.WalkForwardConfig
import com.tradebot.core.validation.WalkForwardReport
import java.io.File
import java.util.Locale

private val USAGE = """
    TradeBot walk-forward runner

    Usage: <source> [symbol] [pipSize] [trainBars] [testBars]

      source     path to a CSV file (time,open,high,low,close[,volume]), or --demo, or --random
      symbol     label only, default DEMO
      pipSize    0.0001 for most pairs, 0.01 for JPY pairs (default 0.0001)
      trainBars  bars used to choose parameters per fold (default 2000)
      testBars   unseen bars traded per fold (default 500)

    Examples:
      --demo
      --random
      /sdcard/Download/EURUSD_H1.csv EURUSD 0.0001 2000 500
""".trimIndent()

fun main(args: Array<String>) {
    if (args.isEmpty()) {
        println(USAGE)
        return
    }
    try {
        val source = args[0]
        val symbol = args.getOrElse(1) { "DEMO" }
        val pip = args.getOrElse(2) { "0.0001" }.toDouble()
        val train = args.getOrElse(3) { "2000" }.toInt()
        val test = args.getOrElse(4) { "500" }.toInt()

        val candles = when (source) {
            "--demo" -> DemoData.trending(6000)
            "--random" -> DemoData.randomWalk(6000)
            else -> CsvCandleLoader.parse(File(source).readText())
        }
        println("Loaded ${candles.size} candles for $symbol")

        val candidates = TrendPullbackGrid().candidates()
        println("Testing ${candidates.size} parameter sets per fold. This can take a while on a phone...")

        val walkForward = WalkForward(
            spec = InstrumentSpec(symbol, pip),
            backtestConfig = BacktestConfig(),
            config = WalkForwardConfig(trainBars = train, testBars = test)
        )

        val started = System.nanoTime()
        val result = walkForward.run(candles, candidates)
        val seconds = (System.nanoTime() - started) / 1e9

        println()
        println(WalkForwardReport.format(result))
        println(String.format(Locale.US, "Finished in %.1f seconds", seconds))
    } catch (e: Exception) {
        println("Error: ${e.message}")
    }
}
