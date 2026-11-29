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

    /** When the background job last ran (epoch ms, 0 = never) and what it reported. */
    val lastAutoRunMs: Long get() = prefs.getLong("lastAutoMs", 0L)
    val lastAutoResult: String get() = str("lastAutoResult", "")

    fun recordAutoRun(timeMs: Long, result: String) {
        prefs.edit().putLong("lastAutoMs", timeMs).putString("lastAutoResult", result).apply()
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
