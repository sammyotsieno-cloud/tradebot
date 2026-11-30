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
import java.time.Instant
import java.util.Locale

private val USAGE = """
    TradeBot walk-forward runner

    Usage: [options] <source> [<source> ...]
           merge <output.csv> <input.csv> [<input.csv> ...]

      source               a CSV file (time,open,high,low,close[,volume]), or --demo, or --random
                           The pair name is taken from the file name (GBPUSD_h1.csv -> GBPUSD).
                           Names containing JPY use pip size 0.01, everything else 0.0001.

    Options:
      --strategy NAME      trend (default), breakout or reversion
      --train N            bars used to choose parameters per fold (default 5000)
      --test N             unseen bars traded per fold (default 1500)
      --spread PIPS        ALL-IN round-trip cost model: spread plus commission, in pips (default 1.0)
      --slippage PIPS      extra adverse slippage per market order, in pips (default 0.2)
      --holdout FRACTION   newest share of each file that is LOCKED and unused in research (default 0.2, use 0 to disable)
      --final              evaluate ONLY the locked hold-out. Every use is logged. Look as rarely as possible.
      --verbose            print the full per-fold report for every file

    merge joins several CSV files (for example one per year) into one sorted file without duplicates.

    paper starts or continues PAPER trading with fake money. See: paper --help

    Candle data tools: inspect-ticks, import-ticks, data-check, data-compare. See: import-ticks --help

    observe describes a market and tests simple patterns against the trading cost. See: observe --help
    weekday-test checks ONE pre-chosen weekday rule on fresh data. See: weekday-test --help

    Examples:
      --random
      --strategy breakout ~/data/EURUSD_h1.csv ~/data/GBPUSD_h1.csv
      --strategy breakout --spread 0.5 ~/data/EURUSD_h1.csv
      merge ~/data/EURUSD_h1.csv ~/data/dukas/EURUSD_2018.csv ~/data/dukas/EURUSD_2019.csv
""".trimIndent()

private class Options(
    val strategy: String,
    val train: Int,
    val test: Int,
    val spread: Double,
    val slippage: Double,
    val holdout: Double,
    val finalRun: Boolean,
    val verbose: Boolean,
    val sources: List<String>
)

private fun valueOf(args: Array<String>, i: Int, flag: String): String =
    args.getOrNull(i + 1) ?: throw IllegalArgumentException("$flag needs a value")

private fun parse(args: Array<String>): Options {
    var strategy = "trend"
    var train = 5000
    var test = 1500
    var spread = 1.0
    var slippage = 0.2
    var holdout = 0.2
    var finalRun = false
    var verbose = false
    val sources = ArrayList<String>()
    var i = 0
    while (i < args.size) {
        val a = args[i]
        when (a) {
            "--strategy" -> { strategy = valueOf(args, i, a); i++ }
            "--train" -> { train = valueOf(args, i, a).toInt(); i++ }
            "--test" -> { test = valueOf(args, i, a).toInt(); i++ }
            "--spread" -> { spread = valueOf(args, i, a).toDouble(); i++ }
            "--slippage" -> { slippage = valueOf(args, i, a).toDouble(); i++ }
            "--holdout" -> { holdout = valueOf(args, i, a).toDouble(); i++ }
            "--final" -> finalRun = true
            "--verbose" -> verbose = true
            else -> sources.add(a)
        }
        i++
    }
    require(spread >= 0.0 && slippage >= 0.0) { "--spread and --slippage cannot be negative" }
    require(holdout in 0.0..0.5) { "--holdout must be between 0 and 0.5" }
    require(!(finalRun && holdout <= 0.0)) { "--final needs a hold-out: do not combine it with --holdout 0" }
    return Options(strategy, train, test, spread, slippage, holdout, finalRun, verbose, sources)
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

private fun loadFile(path: String): List<Candle> {
    val file = File(path)
    if (!file.exists()) throw IllegalArgumentException("File not found: $path")
    return CsvCandleLoader.parse(file.readText())
}

private fun load(source: String): List<Candle> = when (source) {
    "--demo" -> DemoData.trending(9000)
    "--random" -> DemoData.randomWalk(9000)
    else -> loadFile(source)
}

private fun day(timeMillis: Long): String = Instant.ofEpochMilli(timeMillis).toString().substring(0, 10)

/** Appends to a log in your home folder and returns how many times the final test has now been run. */
private fun recordFinalRun(description: String): Int {
    val file = File(System.getProperty("user.home"), ".tradebot_final_runs.log")
    val previous = if (file.exists()) file.readLines().count { it.isNotBlank() } else 0
    file.appendText("${Instant.now()} $description\n")
    return previous + 1
}

private fun merge(args: List<String>) {
    if (args.size < 2) throw IllegalArgumentException("merge needs an output file and at least one input file")
    val output = File(args[0])
    val merged = args.drop(1)
        .flatMap { loadFile(it) }
        .sortedBy { it.time }
        .distinctBy { it.time }
    if (merged.isEmpty()) throw IllegalArgumentException("No candles found in the input files")
    val sb = StringBuilder("time,open,high,low,close,volume\n")
    for (c in merged) {
        sb.append(c.time / 1000).append(',')
            .append(c.open).append(',')
            .append(c.high).append(',')
            .append(c.low).append(',')
            .append(c.close).append(',')
            .append(c.volume).append('\n')
    }
    output.writeText(sb.toString())
    println("Wrote ${merged.size} candles to ${output.path} (${day(merged.first().time)} to ${day(merged.last().time)})")
}

fun main(args: Array<String>) {
    if (args.isEmpty() || args.contains("--help")) {
        println(USAGE)
        return
    }
    try {
        if (args[0] == "merge") {
            merge(args.drop(1))
            return
        }
        if (args[0] == "paper") {
            PaperCommand.run(args.drop(1))
            return
        }
        if (args[0] in DataCommand.COMMANDS) {
            DataCommand.run(args[0], args.drop(1))
            return
        }
        if (args[0] == "observe") {
            ObserveCommand.run(args.drop(1))
            return
        }
        if (args[0] == "weekday-test") {
            ObserveCommand.runWeekday(args.drop(1))
            return
        }

        val opts = parse(args)
        if (opts.sources.isEmpty()) {
            println("No data source given.\n")
            println(USAGE)
            return
        }
        val candidates = candidatesFor(opts.strategy)
        val finalMode = opts.finalRun
        println(
            String.format(
                Locale.US, "Strategy: %s, %d parameter sets per fold, train %d / test %d, costs: spread %.2f pips + slippage %.2f pips",
                opts.strategy, candidates.size, opts.train, opts.test, opts.spread, opts.slippage
            )
        )
        if (finalMode) {
            val n = recordFinalRun("strategy=${opts.strategy} spread=${opts.spread} slippage=${opts.slippage} files=${opts.sources.joinToString(",")}")
            println("FINAL TEST on the locked hold-out only. This is final-test run number $n in your log.")
            println("Every extra look makes the result less trustworthy. Do not tune anything based on it.")
        } else if (opts.holdout > 0.0) {
            println(String.format(Locale.US, "RESEARCH MODE: the newest %.0f%% of every file is locked and not used.", opts.holdout * 100.0))
        }

        val results = ArrayList<Pair<String, WalkForwardResult<*>>>()
        val started = System.nanoTime()

        for (source in opts.sources) {
            val symbol = symbolFrom(source)
            val pip = if (symbol.contains("JPY")) 0.01 else 0.0001
            val all = load(source)
            if (all.isEmpty()) {
                println("No candles in $source, skipping.")
                continue
            }
            println("Loaded ${all.size} candles for $symbol (${day(all.first().time)} to ${day(all.last().time)})")

            val holdStart = (all.size * (1.0 - opts.holdout)).toInt()
            val firstTestStart: Int? = if (finalMode) holdStart else null
            val candles = when {
                opts.holdout <= 0.0 -> all
                finalMode -> all
                else -> all.subList(0, holdStart)
            }
            val needed = (firstTestStart ?: opts.train) + opts.test
            if (candles.size < needed || (firstTestStart != null && firstTestStart < opts.train)) {
                println("Skipping $symbol: not enough candles for train ${opts.train} / test ${opts.test} in this mode.")
                continue
            }

            val walkForward = WalkForward(
                spec = InstrumentSpec(symbol, pip),
                backtestConfig = BacktestConfig(spreadPips = opts.spread, slippagePips = opts.slippage),
                config = WalkForwardConfig(trainBars = opts.train, testBars = opts.test, firstTestStart = firstTestStart)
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
