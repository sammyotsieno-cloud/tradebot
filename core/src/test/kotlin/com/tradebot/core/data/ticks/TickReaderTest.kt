package com.tradebot.core.data.ticks

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TickReaderTest {

    private val text = """
        "Exness","Symbol","Timestamp","Bid","Ask"
        "exness","EURUSD","2024-01-02 10:00:01.000Z",1.1000,1.1002
        "exness","EURUSD","2024-01-02 10:00:02.000Z",1.1010,1.1012
        this is not a tick
        "exness","EURUSD","2024-01-02 11:00:00.000Z",1.1005,1.1007
    """.trimIndent() + "\n"

    private class Collector : TickSink {
        val ticks = ArrayList<Triple<Long, Double, Double>>()
        override fun accept(time: Long, bid: Double, ask: Double) {
            ticks.add(Triple(time, bid, ask))
        }
    }

    @Test
    fun readsAZipAndCountsUnreadableLines() {
        val zip = File.createTempFile("ticks", ".zip")
        try {
            ZipOutputStream(zip.outputStream()).use { out ->
                out.putNextEntry(ZipEntry("Exness_EURUSD_2024_01.csv"))
                out.write(text.toByteArray())
                out.closeEntry()
            }
            val c = Collector()
            val stats = TickReader.read(zip, c)
            assertEquals(3, c.ticks.size)
            assertEquals(3L, stats.ticks)
            assertEquals(1L, stats.badLines)
            assertEquals(listOf("Exness_EURUSD_2024_01.csv"), stats.entries)
            assertEquals(1, stats.layouts.size)
            assertEquals(1.1000, c.ticks[0].second, 1e-12)
            assertEquals(1.1002, c.ticks[0].third, 1e-12)
        } finally {
            zip.delete()
        }
    }

    @Test
    fun readsAPlainCsv() {
        val f = File.createTempFile("ticks", ".csv")
        try {
            f.writeText(text)
            val c = Collector()
            TickReader.read(f, c)
            assertEquals(3, c.ticks.size)
            assertEquals(4, TickReader.peekLines(f, 4).size)
        } finally {
            f.delete()
        }
    }

    @Test
    fun anUnknownLayoutFailsWithAClearMessage() {
        val f = File.createTempFile("ticks", ".csv")
        try {
            f.writeText("hello\nworld\n")
            val e = assertFailsWith<IllegalArgumentException> { TickReader.read(f, Collector()) }
            assertEquals(true, e.message!!.contains("Could not recognise"))
        } finally {
            f.delete()
        }
    }
}
