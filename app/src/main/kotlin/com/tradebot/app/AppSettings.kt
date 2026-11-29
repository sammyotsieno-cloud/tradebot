package com.tradebot.app

import android.content.Context
import android.content.SharedPreferences
import com.tradebot.core.paper.PaperSettings
import com.tradebot.core.paper.RiskLimits

/** The user's choices, kept in the app's private storage. */
class AppSettings(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("tradebot_settings", Context.MODE_PRIVATE)

    private fun str(key: String, default: String): String = prefs.getString(key, default) ?: default
    private fun dbl(key: String, default: Double): Double = prefs.getString(key, null)?.toDoubleOrNull() ?: default
    private fun put(key: String, value: String) = prefs.edit().putString(key, value).apply()

    var strategy: String
        get() = str("strategy", "breakout")
        set(v) = put("strategy", v)

    var symbols: String
        get() = str("symbols", "EURUSD,GBPUSD,USDJPY")
        set(v) = put("symbols", v)

    var interval: String
        get() = str("interval", "1h")
        set(v) = put("interval", v)

    var spreadPips: Double
        get() = dbl("spread", 1.0)
        set(v) = put("spread", v.toString())

    var slippagePips: Double
        get() = dbl("slippage", 0.2)
        set(v) = put("slippage", v.toString())

    var maxDailyLossPct: Double
        get() = dbl("maxDailyLoss", 3.0)
        set(v) = put("maxDailyLoss", v.toString())

    var maxDrawdownPct: Double
        get() = dbl("maxDrawdown", 15.0)
        set(v) = put("maxDrawdown", v.toString())

    var maxOpenPositions: Int
        get() = dbl("maxOpen", 3.0).toInt()
        set(v) = put("maxOpen", v.toString())

    var startEquity: Double
        get() = dbl("startEquity", 10_000.0)
        set(v) = put("startEquity", v.toString())

    var backgroundUpdates: Boolean
        get() = prefs.getBoolean("background", false)
        set(v) = prefs.edit().putBoolean("background", v).apply()

    var notificationsEnabled: Boolean
        get() = prefs.getBoolean("notify", true)
        set(v) = prefs.edit().putBoolean("notify", v).apply()

    var userName: String
        get() = str("userName", "")
        set(v) = put("userName", v)

    var welcomed: Boolean
        get() = prefs.getBoolean("welcomed", false)
        set(v) = prefs.edit().putBoolean("welcomed", v).apply()

    /** The most recent market check, by hand or in the background (epoch ms, 0 = never). */
    val lastCheckMs: Long get() = prefs.getLong("lastCheckMs", 0L)
    val lastCheckResult: String get() = str("lastCheckResult", "")
    val lastCheckAuto: Boolean get() = prefs.getBoolean("lastCheckAuto", false)

    fun recordCheck(timeMs: Long, result: String, auto: Boolean) {
        prefs.edit().putLong("lastCheckMs", timeMs).putString("lastCheckResult", result).putBoolean("lastCheckAuto", auto).apply()
    }

    fun symbolList(): List<String> =
        symbols.split(',').map { it.trim().uppercase() }.filter { it.isNotEmpty() }

    fun toPaperSettings(): PaperSettings = PaperSettings(
        strategy = strategy,
        symbols = symbolList(),
        interval = interval,
        spreadPips = spreadPips,
        slippagePips = slippagePips,
        limits = RiskLimits(maxDailyLossPct, maxDrawdownPct, maxOpenPositions)
    )
}
