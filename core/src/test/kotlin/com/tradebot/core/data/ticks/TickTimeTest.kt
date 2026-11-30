package com.tradebot.core.data.ticks

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TickTimeTest {

    private val base = 1_704_153_600_000L // 2024-01-02 00:00:00 UTC

    @Test
    fun readsTextTimesWithFractionsAndZones() {
        assertEquals(base + 1123, TickTime.parse("2024-01-02 00:00:01.123Z"))
        assertEquals(base + 1123, TickTime.parse("2024-01-02T00:00:01.123456Z"))
        assertEquals(base + 1000, TickTime.parse("2024-01-02 00:00:01"))
        assertEquals(base + 1000, TickTime.parse("2024-01-02 03:00:01+03:00"))
        assertEquals(base + 1000, TickTime.parse("2024-01-02 03:00:01 +0300"))
        assertEquals(base + 1500, TickTime.parse("2024.01.02 00:00:01.5"))
        assertEquals(base + 1123, TickTime.parse("\"2024-01-02 00:00:01.123Z\""))
    }

    @Test
    fun readsDayFirstDatesAndEpochNumbers() {
        assertEquals(base + 1123, TickTime.parse("02.01.2024 00:00:01.123"))
        assertEquals(base + 1123, TickTime.parse("1704153601123"))
        assertEquals(base + 1000, TickTime.parse("1704153601"))
        assertEquals(base + 1123, TickTime.parse("1704153601123456"))
    }

    @Test
    fun pricesAndGarbageAreNotTimes() {
        assertNull(TickTime.parse("1.10458"))
        assertNull(TickTime.parse("150.123"))
        assertNull(TickTime.parse("abc"))
        assertNull(TickTime.parse(""))
        assertNull(TickTime.parse("2024-13-01 00:00:00"))
        assertNull(TickTime.parse("2024-02-30 00:00:00"))
    }
}
