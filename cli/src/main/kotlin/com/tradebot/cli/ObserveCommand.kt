package com.tradebot.cli

import com.tradebot.core.data.CsvCandleLoader
import com.tradebot.core.observe.MarketObserver
import com.tradebot.core.observe.ObservationFormat
import com.tradebot.core.observe.WeekdayRule
import java.io.File
import java.time.Instant
import java.util.Locale

/** `observe`: measures what a market does and whether any pattern would pay for its own trading cost. */
object ObserveCommand {

    private val HELP = """
        observe [--spread PIPS] [--slippage PIPS] [--holdout FRACTION] [--pair EURUSD] <candles.csv> [<candles.csv> ...]

          Describes the market in a candle file: how big moves are against the trading cost, what each hour and day
          does, whether moves tend to continue or reverse, and which patterns (if any) are reliable, repeat in both
          halves of the data and beat the cost.

          --spread     round-trip spread in pips (default 1.1)
          --slippage   extra slippage in pips (default 0.2)
          --holdout    newest share of the file that is kept LOCKED and not looked at (default 0.2; 0 uses everything,
                       which makes the result unfit for choosing strategies)
          --pair       pair name, to pick the pip size (default: taken from the file name; JPY pairs use 0.01)

          Example:
            observe ~/data/exness/EURUSD_cent_all_1h.csv
    """.trimIndent()

    private fun home(): String = System.getProperty("user.home") ?: "."

    private fun expand(path: String): File = File(if (path.startsWith("~")) home() + path.substring(1) else path)

    private fun valueOf(args: List<String>, i: Int, flag: String): String =
        args.getOrNull(i + 1) ?: throw IllegalArgumentException("$flag needs a value")

    fun run(args: List<String>) {
        if (args.isEmpty() || args.contains("--help")) {
            println(HELP)
            return
        }
        var spread = 1.1
        var slippage = 0.2
        var holdout = 0.2
        var pair: String? = null
        val files = ArrayList<String>()
        var i = 0
        while (i < args.size) {
            when (val a = args[i]) {
                "--spread" -> { spread = valueOf(args, i, a).toDouble(); i++ }
                "--slippage" -> { slippage = valueOf(args, i, a).toDouble(); i++ }
                "--holdout" -> { holdout = valueOf(args, i, a).toDouble(); i++ }
                "--pair" -> { pair = valueOf(args, i, a).uppercase(); i++ }
                else -> {
                    if (a.startsWith("--")) throw IllegalArgumentException("Unknown option $a")
                    files.add(a)
                }
            }
            i++
        }
        require(spread >= 0.0 && slippage >= 0.0) { "--spread and --slippage cannot be negative" }
        require(holdout in 0.0..0.5) { "--holdout must be between 0 and 0.5" }
        if (files.isEmpty()) throw IllegalArgumentException("No candle file given. See: observe --help")

        for (path in files) {
            val file = expand(path)
            if (!file.exists()) throw IllegalArgumentException("File not found: $path")
            val all = CsvCandleLoader.parse(file.readText())
            val symbol = pair ?: file.name.split('_', '-', '.')[0].uppercase()
            val pip = if (symbol.contains("JPY")) 0.01 else 0.0001
            val usable = (all.size * (1.0 - holdout)).toInt()
            if (usable < MarketObserver.MIN_CANDLES) {
                println("Skipping ${file.name}: only $usable usable candles, at least ${MarketObserver.MIN_CANDLES} are needed.")
                continue
            }
            val report = MarketObserver.observe(all.subList(0, usable), pip, spread + slippage)
            println(ObservationFormat.format(file.name, report, holdout * 100.0))
            println(String.format(Locale.US, "(pip size %s, from %s)", pip.toString(), symbol))
            println()
        }
    }

    private val WEEKDAY_HELP = """
        weekday-test --day mon|tue|wed|thu|fri --side buy|sell [--spread PIPS] [--slippage PIPS] [--fresh-data] [--pair EURUSD] <candles.csv>

          Tests ONE rule that you decided in advance: trade a chosen weekday from the start of the UTC day to its end.
          It prints four pass/fail checks that are fixed in the program, so they cannot be bent after seeing the result.

          --fresh-data   use ALL of the file. Only use this for data that was never used to find the rule (for example
                         older years). Without it, the newest 20% of the file stays locked.
          --spread       round-trip spread in pips (default 1.1), --slippage extra slippage (default 0.2)

          Example:
            weekday-test --day mon --side buy --fresh-data ~/data/exness/EURUSD_cent_2022_23_1h.csv
    """.trimIndent()

    fun runWeekday(args: List<String>) {
        if (args.isEmpty() || args.contains("--help")) {
            println(WEEKDAY_HELP)
            return
        }
        var spread = 1.1
        var slippage = 0.2
        var day: Int? = null
        var buy: Boolean? = null
        var fresh = false
        var pair: String? = null
        val files = ArrayList<String>()
        var i = 0
        while (i < args.size) {
            when (val a = args[i]) {
                "--spread" -> { spread = valueOf(args, i, a).toDouble(); i++ }
                "--slippage" -> { slippage = valueOf(args, i, a).toDouble(); i++ }
                "--pair" -> { pair = valueOf(args, i, a).uppercase(); i++ }
                "--fresh-data" -> fresh = true
                "--day" -> {
                    val v = valueOf(args, i, a).lowercase().take(3)
                    day = listOf("mon", "tue", "wed", "thu", "fri").indexOf(v) + 1
                    if (day == 0) throw IllegalArgumentException("--day must be mon, tue, wed, thu or fri")
                    i++
                }
                "--side" -> {
                    buy = when (valueOf(args, i, a).lowercase()) {
                        "buy" -> true
                        "sell" -> false
                        else -> throw IllegalArgumentException("--side must be buy or sell")
                    }
                    i++
                }
                else -> {
                    if (a.startsWith("--")) throw IllegalArgumentException("Unknown option $a")
                    files.add(a)
                }
            }
            i++
        }
        val d = day ?: throw IllegalArgumentException("--day is required. See: weekday-test --help")
        val b = buy ?: throw IllegalArgumentException("--side is required. See: weekday-test --help")
        require(spread >= 0.0 && slippage >= 0.0) { "--spread and --slippage cannot be negative" }
        if (files.isEmpty()) throw IllegalArgumentException("No candle file given. See: weekday-test --help")

        for (path in files) {
            val file = expand(path)
            if (!file.exists()) throw IllegalArgumentException("File not found: $path")
            val all = CsvCandleLoader.parse(file.readText())
            val symbol = pair ?: file.name.split('_', '-', '.')[0].uppercase()
            val pip = if (symbol.contains("JPY")) 0.01 else 0.0001
            val usable = if (fresh) all.size else (all.size * 0.8).toInt()
            if (!fresh) println("The newest 20% of ${file.name} is locked and not used. (Use --fresh-data only for data that was never used to find the rule.)")
            val used = all.subList(0, usable)
            val result = WeekdayRule.run(used, pip, d, b, spread + slippage)
            val first = Instant.ofEpochMilli(used.first().time).toString().substring(0, 10)
            val last = Instant.ofEpochMilli(used.last().time).toString().substring(0, 10)
            println(WeekdayRule.format(file.name, used.size, first, last, result, 2.0))
        }
    }
}
