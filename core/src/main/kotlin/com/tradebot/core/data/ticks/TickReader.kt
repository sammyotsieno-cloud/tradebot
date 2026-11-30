package com.tradebot.core.data.ticks

import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

fun interface TickSink {
    fun accept(time: Long, bid: Double, ask: Double)
}

/** What happened while reading. Printed so a surprise is visible instead of silent. */
class ReadStats {
    var lines = 0L
    var ticks = 0L
    var badLines = 0L
    var firstTime = Long.MAX_VALUE
    var lastTime = Long.MIN_VALUE
    val layouts = ArrayList<String>()
    val entries = ArrayList<String>()
    val badSamples = ArrayList<String>()
}

/**
 * Streams ticks out of a .zip (every file inside), .gz or plain .csv/.txt file without loading it into memory.
 * Files of hundreds of megabytes are fine.
 */
object TickReader {

    fun read(file: File, sink: TickSink, stats: ReadStats = ReadStats()): ReadStats {
        val name = file.name.lowercase()
        when {
            name.endsWith(".zip") -> ZipInputStream(BufferedInputStream(FileInputStream(file), 1 shl 16)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory || entry.name.startsWith("__MACOSX")) continue
                    stats.entries.add(entry.name)
                    readStream(entry.name, noClose(zip), sink, stats)
                }
            }
            name.endsWith(".gz") -> GZIPInputStream(BufferedInputStream(FileInputStream(file), 1 shl 16)).use {
                stats.entries.add(file.name)
                readStream(file.name, it, sink, stats)
            }
            else -> FileInputStream(file).use {
                stats.entries.add(file.name)
                readStream(file.name, it, sink, stats)
            }
        }
        return stats
    }

    /** The first [count] non-blank raw lines of the file (of the first file inside a zip). Used to show what a file looks like. */
    fun peekLines(file: File, count: Int): List<String> {
        val name = file.name.lowercase()
        val lines = ArrayList<String>()
        fun grab(input: InputStream) {
            val reader = BufferedReader(InputStreamReader(input, Charsets.UTF_8))
            while (lines.size < count) {
                val l = reader.readLine() ?: break
                if (l.isNotBlank()) lines.add(l)
            }
        }
        when {
            name.endsWith(".zip") -> ZipInputStream(BufferedInputStream(FileInputStream(file))).use { zip ->
                while (lines.isEmpty()) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory || entry.name.startsWith("__MACOSX")) continue
                    grab(noClose(zip))
                }
            }
            name.endsWith(".gz") -> GZIPInputStream(BufferedInputStream(FileInputStream(file))).use { grab(it) }
            else -> FileInputStream(file).use { grab(it) }
        }
        return lines
    }

    private fun noClose(input: InputStream): InputStream = object : FilterInputStream(input) {
        override fun close() {}
    }

    /** Reads one text stream. Throws if the layout cannot be recognised. */
    fun readStream(name: String, input: InputStream, sink: TickSink, stats: ReadStats) {
        val reader = BufferedReader(InputStreamReader(input, Charsets.UTF_8), 1 shl 16)
        val head = ArrayList<String>()
        var line = reader.readLine()
        while (line != null && head.size < 40) {
            head.add(line)
            line = if (head.size < 40) reader.readLine() else null
        }
        val layout = TickLayoutDetector.detect(head)
            ?: throw IllegalArgumentException(
                "Could not recognise the tick layout in $name. First lines: " +
                    head.filter { it.isNotBlank() }.take(3).joinToString(" | ")
            )
        stats.layouts.add("$name: ${layout.description}")

        var skippedHeader = !layout.hasHeader
        for (h in head) {
            if (h.isBlank()) continue
            if (!skippedHeader) {
                skippedHeader = true
                continue
            }
            handle(h, layout, sink, stats)
        }
        while (true) {
            val l = reader.readLine() ?: break
            handle(l, layout, sink, stats)
        }
    }

    private fun handle(line: String, layout: TickLayout, sink: TickSink, stats: ReadStats) {
        if (line.isBlank()) return
        stats.lines++
        var t: String? = null
        var b: String? = null
        var a: String? = null
        var idx = 0
        var start = 0
        val delimiter = layout.delimiter
        var i = 0
        val n = line.length
        while (i <= n) {
            if (i == n || line[i] == delimiter) {
                if (idx == layout.timeIdx) t = line.substring(start, i)
                if (idx == layout.bidIdx) b = line.substring(start, i)
                if (idx == layout.askIdx) a = line.substring(start, i)
                idx++
                start = i + 1
                if (idx > layout.maxIdx) break
            }
            i++
        }
        val time = if (t == null) null else TickTime.parse(t)
        val bid = if (b == null) null else TickLayoutDetector.clean(b).toDoubleOrNull()
        val ask = if (a == null) null else TickLayoutDetector.clean(a).toDoubleOrNull()
        if (time == null || bid == null || ask == null) {
            stats.badLines++
            if (stats.badSamples.size < 5) stats.badSamples.add(line.take(120))
            return
        }
        stats.ticks++
        if (time < stats.firstTime) stats.firstTime = time
        if (time > stats.lastTime) stats.lastTime = time
        sink.accept(time, bid, ask)
    }
}
