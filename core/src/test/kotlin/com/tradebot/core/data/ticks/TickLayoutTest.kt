package com.tradebot.core.data.ticks

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TickLayoutTest {

    @Test
    fun exnessStyleHeaderWithQuotes() {
        val layout = TickLayoutDetector.detect(
            listOf(
                "\"Exness\",\"Symbol\",\"Timestamp\",\"Bid\",\"Ask\"",
                "\"exness\",\"EURUSD\",\"2024-01-02 00:00:01.123Z\",1.10458,1.10468",
                "\"exness\",\"EURUSD\",\"2024-01-02 00:00:02.456Z\",1.10459,1.10469"
            )
        )
        assertNotNull(layout)
        assertEquals(',', layout.delimiter)
        assertTrue(layout.hasHeader)
        assertEquals(2, layout.timeIdx)
        assertEquals(3, layout.bidIdx)
        assertEquals(4, layout.askIdx)
    }

    @Test
    fun noHeaderAssumesBidBeforeAsk() {
        val layout = TickLayoutDetector.detect(
            listOf(
                "2024-01-02 00:00:01.123,1.10458,1.10468",
                "2024-01-02 00:00:02.456,1.10459,1.10469"
            )
        )
        assertNotNull(layout)
        assertEquals(false, layout.hasHeader)
        assertEquals(0, layout.timeIdx)
        assertEquals(1, layout.bidIdx)
        assertEquals(2, layout.askIdx)
    }

    @Test
    fun headerNamesBeatPositionWhenAskComesFirst() {
        val layout = TickLayoutDetector.detect(
            listOf(
                "timestamp,askPrice,bidPrice,askVolume,bidVolume",
                "1704153601123,1.10468,1.10458,0.75,0.9",
                "1704153602456,1.10469,1.10459,0.75,0.9"
            )
        )
        assertNotNull(layout)
        assertEquals(0, layout.timeIdx)
        assertEquals(2, layout.bidIdx)
        assertEquals(1, layout.askIdx)
    }

    @Test
    fun semicolonFilesWork() {
        val layout = TickLayoutDetector.detect(
            listOf(
                "Time;Bid;Ask",
                "2024-01-02 00:00:01;1.10458;1.10468",
                "2024-01-02 00:00:02;1.10459;1.10469"
            )
        )
        assertNotNull(layout)
        assertEquals(';', layout.delimiter)
    }

    @Test
    fun unrecognisableTextGivesNull() {
        assertNull(TickLayoutDetector.detect(listOf("hello world", "this is not a tick file")))
        assertNull(TickLayoutDetector.detect(emptyList()))
    }
}
