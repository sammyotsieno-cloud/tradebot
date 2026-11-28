package com.tradebot.cli

import com.tradebot.core.backtest.BacktestConfig
import com.tradebot.core.data.CsvCandleLoader
import com.tradebot.core.model.Candle
import com.tradebot.core.model.InstrumentSpec
import com.tradebot.core.validation.BreakoutGrid
import com.tradebot.core.validation.Candidate
import com.tradebot.core.validation.PooledReport
import com.tradebot.core.validation.ReversionGrid
import com.tradebot.core.validation.TrendPullbackGrid
import com.tradebot.core.validation.WalkForward
import com.tradebot.core.validation.WalkForwardConfig
import com.tradebot.core.validation.WalkForwardReport
import com.tradebot.core.validation.WalkForwardResult
import java.io.File
import java.util.Locale

private val USAGE = """
    TradeBot walk-forward runner

    Usage: [options] <source> [<source> ...]

      source               a CSV file (time,open,high,low,close[,volume]), or --demo, or --random
                           The pair name is taken from the file name (GBPUSD_h1.csv -> GBPUSD).
                           Names containing JPY use pip size 0.01, everything else 0.0001.

    Options:
      --strategy NAME      trend (default), breakout or reversion
      --train N            bars used to choose parameters per fold (default 5000)
      --test N             unseen bars traded per fold (default 1500)
      --verbose            print the full per-fold report for every file

    Examples:
      --random
      --strategy breakout ~/data/EURUSD_h1_yahoo.csv
      --strategy reversion ~/data/EURUSD_h1_yahoo.csv ~/data/GBPUSD_h1_yahoo.csv ~/data/USDJPY_h1_yahoo.csv
""".trimIndent()

private class Options(
    val strategy: String,
    val train: Int,
    val test: Int,
    val verbose: Boolean,
    val sources: List<String>
)

private fun parse(args: Array<String>): Options {
    var strategy = "trend"
    var train = 5000
    var test = 1500
    var verbose = false
    val sources = ArrayList<String>()
    var i = 0
    while (i < args.size) {
        val a = args[i]
        when (a) {
            "--strategy" -> {
                strategy = args.getOrNull(i + 1) ?: throw IllegalArgumentException("--strategy needs a value")
                i++
            }
            "--train" -> {
                train = (args.getOrNull(i + 1) ?: throw IllegalArgumentException("--train needs a value")).toInt()
                i++
            }
            "--test" -> {
                test = (args.getOrNull(i + 1) ?: throw IllegalArgumentException("--test needs a value")).toInt()
                i++
            }
            "--verbose" -> verbose = true
            else -> sources.add(a)
        }
        i++
    }
    return Options(strategy, train, test, verbose, sources)
}

private fun candidatesFor(strategy: String): List<Candidate<Any>> = when (strategy) {
    "trend" -> TrendPullbackGrid().candidates().map { Candidate<Any>(it.params, it.strategy) }
    "breakout" -> BreakoutGrid().candidates().map { Candidate<Any>(it.params, it.strategy) }
    "reversion" -> ReversionGrid().candidates().map { Candidate<Any>(it.params, it.strategy) }
    else -> throw IllegalArgumentException("Unknown strategy '$strategy'. Use trend, breakout or reversion.")
}

private fun symbolFrom(source: String): String = when (source) {
    "--demo" -> "DEMO"
    "--random" -> "RANDOM"
    else -> File(source).name.split('_', '-', '.')[0].uppercase()
}

private fun load(source: String): List<Candle> = when (source) {
    "--demo" -> DemoData.trending(9000)
    "--random" -> DemoData.randomWalk(9000)
    else -> {
        val file = File(source)
        if (!file.exists()) throw IllegalArgumentException("File not found: $source")
        CsvCandleLoader.parse(file.readText())
    }
}

fun main(args: Array<String>) {
    if (args.isEmpty() || args.contains("--help")) {
        println(USAGE)
        return
    }
    try {
        val opts = parse(args)
        if (opts.sources.isEmpty()) {
            println("No data source given.\n")
            println(USAGE)
            return
        }
        val candidates = candidatesFor(opts.strategy)
        println("Strategy: ${opts.strategy}, ${candidates.size} parameter sets per fold, train ${opts.train} / test ${opts.test}")

        val results = ArrayList<Pair<String, WalkForwardResult<*>>>()
        val started = System.nanoTime()

        for (source in opts.sources) {
            val symbol = symbolFrom(source)
            val pip = if (symbol.contains("JPY")) 0.01 else 0.0001
            val candles = load(source)
            println("Loaded ${candles.size} candles for $symbol")
            if (candles.size < opts.train + opts.test) {
                println("Skipping $symbol: needs at least ${opts.train + opts.test} candles.")
                continue
            }
            val walkForward = WalkForward(
                spec = InstrumentSpec(symbol, pip),
                backtestConfig = BacktestConfig(),
                config = WalkForwardConfig(trainBars = opts.train, testBars = opts.test)
            )
            val result = walkForward.run(candles, candidates)
            results.add(symbol to result)
            if (opts.verbose || opts.sources.size == 1) {
                println()
                println(WalkForwardReport.format(result))
            }
        }

        val seconds = (System.nanoTime() - started) / 1e9
        println()
        println(PooledReport.format(opts.strategy, results))
        println(String.format(Locale.US, "Finished in %.1f seconds", seconds))
    } catch (e: Exception) {
        println("Error: ${e.message}")
    }
}
