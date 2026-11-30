package com.tradebot.core.data.ticks

import java.time.LocalDate

/**
 * Reads the time stamps found in tick files and returns epoch milliseconds (UTC), or null when the text is not a time.
 *
 * Accepted:
 *  - 2024-01-02 00:00:01.123Z, 2024-01-02T00:00:01.123456Z, 2024-01-02 00:00:01 (no zone means UTC)
 *  - the same with a zone such as +03:00, +0300 or UTC
 *  - dotted or slashed dates: 2024.01.02 00:00:01.123, 2024/01/02 00:00:01, and day-first 02.01.2024 00:00:01.123
 *  - epoch seconds, milliseconds or microseconds (10 or more digits, so a price such as 1.10458 is never mistaken for a time)
 */
object TickTime {

    fun parse(raw: String): Long? {
        val s = raw.trim().trim('"').trim()
        if (s.isEmpty()) return null
        if (s[0].isDigit() && isPlainNumber(s)) return parseEpoch(s)
        return parseText(s)
    }

    private fun isPlainNumber(s: String): Boolean {
        var dots = 0
        for (c in s) {
            if (c == '.') dots++ else if (!c.isDigit()) return false
        }
        return dots <= 1
    }

    private fun parseEpoch(s: String): Long? {
        val dot = s.indexOf('.')
        val intLen = if (dot < 0) s.length else dot
        if (intLen < 10) return null
        val v = s.toDoubleOrNull() ?: return null
        return when {
            intLen >= 16 -> (v / 1000.0).toLong()
            intLen >= 13 -> v.toLong()
            else -> (v * 1000.0).toLong()
        }
    }

    private fun num(s: String, start: Int, len: Int): Int {
        if (start + len > s.length) return -1
        var v = 0
        for (i in start until start + len) {
            val c = s[i]
            if (c < '0' || c > '9') return -1
            v = v * 10 + (c - '0')
        }
        return v
    }

    private fun parseText(s: String): Long? {
        if (s.length < 16) return null
        val dayFirst = (s[2] == '.' || s[2] == '/') && s[5] == s[2]
        if (!dayFirst) {
            val sep = s[4]
            if (sep != '-' && sep != '.' && sep != '/') return null
            if (s[7] != sep) return null
        }
        val between = s[10]
        if (between != ' ' && between != 'T') return null
        if (s[13] != ':') return null

        val year = if (dayFirst) num(s, 6, 4) else num(s, 0, 4)
        val month = if (dayFirst) num(s, 3, 2) else num(s, 5, 2)
        val day = if (dayFirst) num(s, 0, 2) else num(s, 8, 2)
        val hour = num(s, 11, 2)
        val minute = num(s, 14, 2)
        if (year < 0 || month < 1 || month > 12 || day < 1 || day > 31 || hour < 0 || hour > 23 || minute < 0 || minute > 59) return null

        var pos = 16
        var second = 0
        if (s.length >= 19 && s[16] == ':') {
            second = num(s, 17, 2)
            if (second < 0 || second > 60) return null
            pos = 19
        }

        var millis = 0
        if (pos < s.length && s[pos] == '.') {
            var p = pos + 1
            var digits = 0
            var frac = 0
            while (p < s.length && s[p] >= '0' && s[p] <= '9') {
                if (digits < 3) frac = frac * 10 + (s[p] - '0')
                digits++
                p++
            }
            if (digits == 0) return null
            millis = when (minOf(digits, 3)) {
                1 -> frac * 100
                2 -> frac * 10
                else -> frac
            }
            pos = p
        }

        var offsetMinutes = 0
        val rest = s.substring(pos).trim()
        if (rest.isNotEmpty() && rest != "Z" && !rest.equals("UTC", true) && !rest.equals("GMT", true)) {
            if (rest[0] != '+' && rest[0] != '-') return null
            val sign = if (rest[0] == '-') -1 else 1
            val digitsOnly = rest.substring(1).replace(":", "")
            val oh = num(digitsOnly, 0, 2)
            val om = if (digitsOnly.length >= 4) num(digitsOnly, 2, 2) else 0
            if (oh < 0 || om < 0 || digitsOnly.length !in intArrayOf(2, 4)) return null
            offsetMinutes = sign * (oh * 60 + om)
        }

        val epochDay = try {
            LocalDate.of(year, month, day).toEpochDay()
        } catch (e: Exception) {
            return null
        }
        val seconds = epochDay * 86_400L + hour * 3_600L + minute * 60L + second
        return seconds * 1000L + millis - offsetMinutes * 60_000L
    }
}
