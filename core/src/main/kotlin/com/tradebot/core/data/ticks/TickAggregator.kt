package com.tradebot.core.data.ticks

import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs

enum class Timeframe(val label: String, val ms: Long) {
    M1("1m", 60_000L),
    M5("5m", 300_000L),
    M15("15m", 900_000L),
    M30("30m", 1_800_000L),
    H1("1h", 3_600_000L),
    H4("4h", 14_400_000L),
    D1("1d", 86_400_000L);

    companion object {
        fun parse(text: String): Timeframe? = when (text.trim().lowercase()) {
            "1m", "m1" -> M1
            "5m", "m5" -> M5
            "15m", "m15" -> M15
            "30m", "m30" -> M30
            "1h", "h1", "60m" -> H1
            "4h", "h4" -> H4
            "1d", "d1", "daily" -> D1
            else -> null
        }
    }
}

/**
 * One candle built from ticks, with what is needed to judge and merge it later.
 * Prices are MID prices ((bid + ask) / 2), which matches how the backtester and paper engine charge spread.
 */
data class ImportedBar(
    val time: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val ticks: Int,
    /** Sum of (ask - bid) over all ticks, in price units. Kept as a sum so partial bars can be merged exactly. */
    val spreadSum: Double,
    val maxSpread: Double,
    val firstTick: Long,
    val lastTick: Long
) {
    val avgSpread: Double get() = if (ticks > 0) spreadSum / ticks else 0.0
}

/**
 * Candle start times. Hourly and shorter bars are aligned to UTC. Daily bars follow the forex trading day,
 * which starts at 17:00 New York time (so there is no Saturday bar, and daylight saving is handled).
 */
class Bucketer(private val timeframe: Timeframe) {
    private val zone = ZoneId.of("America/New_York")
    private var lastHour = Long.MIN_VALUE
    private var lastDay = 0L

    fun bucket(time: Long): Long {
        if (timeframe != Timeframe.D1) return Math.floorDiv(time, timeframe.ms) * timeframe.ms
        val hour = Math.floorDiv(time, 3_600_000L)
        if (hour == lastHour) return lastDay
        val local = Instant.ofEpochMilli(hour * 3_600_000L).atZone(zone)
        val date = if (local.hour >= 17) local.toLocalDate() else local.toLocalDate().minusDays(1)
        lastDay = date.atTime(17, 0).atZone(zone).toInstant().toEpochMilli()
        lastHour = hour
        return lastDay
    }
}

/** Builds candles from a stream of ticks. Feed it in time order (small disorder inside a candle is tolerated). */
class TickAggregator(private val timeframe: Timeframe, private val maxJump: Double = 0.005) : TickSink {

    private val bucketer = Bucketer(timeframe)
    private val done = ArrayList<ImportedBar>()

    private var bucket = Long.MIN_VALUE
    private var open = 0.0
    private var high = 0.0
    private var low = 0.0
    private var close = 0.0
    private var firstT = 0L
    private var lastT = 0L
    private var ticks = 0
    private var spreadSum = 0.0
    private var maxSpread = 0.0
    private var prevMid = Double.NaN

    var accepted = 0L
        private set
    var crossed = 0L
        private set
    var invalid = 0L
        private set
    var late = 0L
        private set
    var jumps = 0L
        private set
    val jumpSamples = ArrayList<String>()

    override fun accept(time: Long, bid: Double, ask: Double) {
        add(time, bid, ask)
    }

    fun add(time: Long, bid: Double, ask: Double) {
        if (bid.isNaN() || ask.isNaN() || bid <= 0.0 || ask <= 0.0) {
            invalid++
            return
        }
        if (ask < bid) {
            crossed++
            return
        }
        val b = bucketer.bucket(time)
        if (b < bucket) {
            late++
            return
        }
        val mid = (bid + ask) / 2.0
        val spread = ask - bid
        if (!prevMid.isNaN()) {
            val j = abs(mid - prevMid) / prevMid
            if (j > maxJump) {
                jumps++
                if (jumpSamples.size < 20) {
                    jumpSamples.add(String.format(Locale.US, "%s jumped %.2f%% in one tick", Instant.ofEpochMilli(time), j * 100.0))
                }
            }
        }
        prevMid = mid

        if (b != bucket) {
            flushCurrent()
            bucket = b
            open = mid
            high = mid
            low = mid
            close = mid
            firstT = time
            lastT = time
            ticks = 1
            spreadSum = spread
            maxSpread = spread
            accepted++
            return
        }
        if (mid > high) high = mid
        if (mid < low) low = mid
        if (time < firstT) {
            firstT = time
            open = mid
        }
        if (time >= lastT) {
            lastT = time
            close = mid
        }
        ticks++
        spreadSum += spread
        if (spread > maxSpread) maxSpread = spread
        accepted++
    }

    private fun flushCurrent() {
        if (ticks > 0) {
            done.add(ImportedBar(bucket, open, high, low, close, ticks, spreadSum, maxSpread, firstT, lastT))
        }
        ticks = 0
    }

    /** Finishes the last candle and returns everything built so far. */
    fun finish(): List<ImportedBar> {
        flushCurrent()
        bucket = Long.MIN_VALUE
        return done.toList()
    }
}
