package com.tradebot.cli

import com.tradebot.core.data.CsvCandleLoader
import com.tradebot.core.data.ticks.BarStore
import com.tradebot.core.data.ticks.CandleCompare
import com.tradebot.core.data.ticks.DataQuality
import com.tradebot.core.data.ticks.ImportedBar
import com.tradebot.core.data.ticks.ReadStats
import com.tradebot.core.data.ticks.TickAggregator
import com.tradebot.core.data.ticks.TickReader
import com.tradebot.core.data.ticks.TickSink
import com.tradebot.core.data.ticks.Timeframe
import java.io.File
import java.time.Instant
import java.util.Locale

/** Commands for bringing in broker tick data and checking candle files. */
object DataCommand {

    val COMMANDS = setOf("inspect-ticks", "import-ticks", "data-check", "data-compare")

    private val HELP = """
        Candle data tools

          inspect-ticks <file.zip|file.csv>
              Shows what a tick file looks like and how it was understood. Run this first on a new kind of file.

          import-ticks [--tf 1h] [--pair EURUSD] [--out FILE] <file> [<file> ...]
              Builds candles from bid/ask tick files (for example the monthly zips from the Exness Tick History page).
              Candle sizes: 1m 5m 15m 30m 1h 4h 1d. Default 1h.
              Writes ~/data/exness/<PAIR>_<size>.csv unless --out is given. If the output file already exists the new candles are
              merged into it, so you can add one month at a time, and importing the same file twice changes nothing.

          data-check <candles.csv> [--tf 1h] [--pair EURUSD]
              Reports gaps, odd candles and the real spread, and suggests a cost setting for the tests.

          data-compare <a.csv> <b.csv> [--tf 1h] [--pair EURUSD]
              Compares two candle files for the same pair (for example Yahoo against Exness) and detects clock shifts.
    """.trimIndent()

    private class Opts(val tf: Timeframe, val pair: String?, val out: String?, val files: List<String>)

    private fun parse(args: List<String>): Opts {
        var tf = Timeframe.H1
        var pair: String? = null
        var out: String? = null
        val files = ArrayList<String>()
        var i = 0
        while (i < args.size) {
            when (val a = args[i]) {
                "--tf" -> {
                    val v = args.getOrNull(i + 1) ?: throw IllegalArgumentException("--tf needs a value")
                    tf = Timeframe.parse(v) ?: throw IllegalArgumentException("Unknown candle size '$v'. Use 1m, 5m, 15m, 30m, 1h, 4h or 1d.")
                    i++
                }
                "--pair" -> {
                    pair = (args.getOrNull(i + 1) ?: throw IllegalArgumentException("--pair needs a value")).uppercase()
                    i++
                }
                "--out" -> {
                    out = args.getOrNull(i + 1) ?: throw IllegalArgumentException("--out needs a value")
                    i++
                }
                else -> {
                    if (a.startsWith("--")) throw IllegalArgumentException("Unknown option $a")
                    files.add(a)
                }
            }
            i++
        }
        return Opts(tf, pair, out, files)
    }

    fun guessPair(fileName: String): String? =
        Regex("""(?<![A-Za-z])([A-Z]{6})(?![A-Za-z])""").find(fileName)?.groupValues?.get(1)

    private fun pipFor(pair: String): Double = if (pair.contains("JPY")) 0.01 else 0.0001

    private fun home(): String = System.getProperty("user.home") ?: "."

    private fun expand(path: String): File = File(if (path.startsWith("~")) home() + path.substring(1) else path)

    private fun iso(ms: Long): String = Instant.ofEpochMilli(ms).toString()

    fun run(command: String, args: List<String>) {
        if (args.isEmpty() || args.contains("--help")) {
            println(HELP)
            return
        }
        val opts = parse(args)
        when (command) {
            "inspect-ticks" -> inspect(opts)
            "import-ticks" -> import(opts)
            "data-check" -> check(opts)
            "data-compare" -> compare(opts)
        }
    }

    private class StopReading : RuntimeException()

    private fun inspect(opts: Opts) {
        val file = expand(opts.files.firstOrNull() ?: throw IllegalArgumentException("Give a tick file."))
        require(file.exists()) { "File not found: ${file.path}" }
        println("File: ${file.path} (${file.length() / 1_000_000} MB)")
        println("First lines as they appear in the file:")
        for (l in TickReader.peekLines(file, 4)) println("  " + l.take(150))

        val stats = ReadStats()
        val firstTicks = ArrayList<String>()
        var lastTick = ""
        var n = 0
        val sink = TickSink { t, b, a ->
            val text = String.format(Locale.US, "%s  bid %s  ask %s  spread %s", iso(t), b, a, String.format(Locale.US, "%.6f", a - b))
            if (firstTicks.size < 3) firstTicks.add(text)
            lastTick = text
            n++
            if (n >= 20_000) throw StopReading()
        }
        try {
            TickReader.read(file, sink, stats)
        } catch (e: StopReading) {
            // enough for a look
        }
        println()
        println("Files inside: ${stats.entries.joinToString(", ")}")
        for (l in stats.layouts) println("Understood as: $l")
        println(String.format(Locale.US, "Looked at %,d lines: %,d ticks read, %,d lines that could not be read", stats.lines, stats.ticks, stats.badLines))
        for (s in stats.badSamples) println("  unreadable: $s")
        println("First ticks:")
        for (t in firstTicks) println("  $t")
        println("Tick number $n:")
        println("  $lastTick")
        println()
        println("If the layout line above is right and the ticks look like real prices, run import-ticks.")
        println("If not, send me the 'First lines' above and I will teach the importer this format.")
    }

    private fun import(opts: Opts) {
        require(opts.files.isNotEmpty()) { "Give at least one tick file." }
        val files = opts.files.map { expand(it) }
        for (f in files) require(f.exists()) { "File not found: ${f.path}" }

        val pair = opts.pair ?: files.firstNotNullOfOrNull { guessPair(it.name) }
            ?: throw IllegalArgumentException("Could not tell the pair from the file names. Add --pair EURUSD.")
        val out = if (opts.out != null) expand(opts.out) else File(home() + "/data/exness/${pair}_${opts.tf.label}.csv")
        println("Pair $pair, candle size ${opts.tf.label}, output ${out.path}")

        var bars: List<ImportedBar> = emptyList()
        if (out.exists()) {
            val existing = out.readText()
            require(existing.lineSequence().firstOrNull { it.isNotBlank() }?.contains("first_tick") == true) {
                "${out.path} already exists and was not made by import-ticks (for example a Yahoo file). " +
                    "Mixing sources would corrupt it. Choose another file with --out."
            }
            bars = BarStore.parse(existing)
            println("Existing file has ${bars.size} candles. New candles will be merged into it.")
        }

        for (file in files.sortedBy { it.name }) {
            println()
            println("Reading ${file.name} (${file.length() / 1_000_000} MB) ...")
            val agg = TickAggregator(opts.tf)
            var count = 0L
            val sink = TickSink { t, b, a ->
                agg.add(t, b, a)
                count++
                if (count % 1_000_000L == 0L) {
                    print(" ${count / 1_000_000}M")
                    System.out.flush()
                }
            }
            val started = System.nanoTime()
            val stats = TickReader.read(file, sink)
            val fileBars = agg.finish()
            println()
            for (l in stats.layouts) println("  layout: $l")
            println(
                String.format(
                    Locale.US, "  %,d ticks read, %,d used, %,d candles built in %.0f s",
                    stats.ticks, agg.accepted, fileBars.size, (System.nanoTime() - started) / 1e9
                )
            )
            if (stats.ticks > 0) println("  ticks from ${iso(stats.firstTime)} to ${iso(stats.lastTime)}")
            if (stats.badLines > 0) {
                println(String.format(Locale.US, "  WARNING: %,d lines could not be read. Examples:", stats.badLines))
                for (s in stats.badSamples) println("    $s")
            }
            if (agg.invalid + agg.crossed + agg.late > 0) {
                println(
                    String.format(
                        Locale.US, "  rejected ticks: %,d with a zero or invalid price, %,d with bid above ask, %,d arriving out of order",
                        agg.invalid, agg.crossed, agg.late
                    )
                )
            }
            if (agg.jumps > 0) {
                println(String.format(Locale.US, "  NOTE: %,d ticks moved the price more than 0.5%% in one step (kept). First ones:", agg.jumps))
                for (s in agg.jumpSamples.take(5)) println("    $s")
            }
            bars = BarStore.merge(bars, fileBars)
        }

        out.absoluteFile.parentFile?.mkdirs()
        val tmp = File(out.path + ".tmp")
        tmp.writeText(BarStore.format(bars))
        if (!tmp.renameTo(out)) {
            out.writeText(BarStore.format(bars))
            tmp.delete()
        }
        println()
        println("Wrote ${bars.size} candles to ${out.path}")
        println()
        print(DataQuality.format(out.name, opts.tf, DataQuality.analyze(bars, opts.tf, pipFor(pair))))
    }

    private fun check(opts: Opts) {
        val file = expand(opts.files.firstOrNull() ?: throw IllegalArgumentException("Give a candle file."))
        require(file.exists()) { "File not found: ${file.path}" }
        val pair = opts.pair ?: guessPair(file.name.uppercase()) ?: "EURUSD"
        val bars = BarStore.parse(file.readText())
        print(DataQuality.format(file.name, opts.tf, DataQuality.analyze(bars, opts.tf, pipFor(pair))))
    }

    private fun compare(opts: Opts) {
        require(opts.files.size == 2) { "Give exactly two candle files." }
        require(opts.tf != Timeframe.D1) { "Comparison works on intraday candles. Use --tf 1h." }
        val a = expand(opts.files[0])
        val b = expand(opts.files[1])
        require(a.exists()) { "File not found: ${a.path}" }
        require(b.exists()) { "File not found: ${b.path}" }
        val pair = opts.pair ?: guessPair(a.name.uppercase()) ?: guessPair(b.name.uppercase()) ?: "EURUSD"
        val ca = CsvCandleLoader.parse(a.readText())
        val cb = CsvCandleLoader.parse(b.readText())
        println(CandleCompare.format(a.name, b.name, CandleCompare.compare(ca, cb, pipFor(pair), opts.tf.ms)))
    }
}
