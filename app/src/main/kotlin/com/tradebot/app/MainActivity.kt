package com.tradebot.app

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.tradebot.app.ui.BacktestScreen
import com.tradebot.app.ui.MATCH
import com.tradebot.app.ui.PaperScreen
import com.tradebot.app.ui.Palette
import com.tradebot.app.ui.Screen
import com.tradebot.app.ui.SettingsScreen
import com.tradebot.app.ui.dp
import com.tradebot.app.ui.label
import java.io.File

/** Three tabs: Paper (fake-money account), Backtest (research), Settings. */
class MainActivity : Activity() {

    private lateinit var content: FrameLayout
    private val tabButtons = mutableListOf<Button>()
    private val screens = mutableListOf<Screen>()
    private var current = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val settings = AppSettings(this)
        val store = PaperStore(File(filesDir, "paper_state.txt")) { settings.startEquity }
        screens += PaperScreen(this, settings, store)
        screens += BacktestScreen(this, settings)
        screens += SettingsScreen(this, settings, store)

        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
        } catch (e: Exception) {
            "?"
        }

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Palette.background)
        root.fitsSystemWindows = true // keeps content clear of the system bars on Android 15+

        val header = label("TradeBot v$version   |   paper trading only", 16f, true)
        header.setPadding(dp(16), dp(12), dp(16), dp(12))
        root.addView(header)

        content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(MATCH, 0, 1f))

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.setBackgroundColor(Palette.card)
        val names = listOf("Paper", "Backtest", "Settings")
        names.forEachIndexed { index, name ->
            val b = Button(this)
            b.text = name
            b.setAllCaps(false)
            b.setBackgroundColor(Color.TRANSPARENT)
            b.gravity = Gravity.CENTER
            b.setOnClickListener { select(index) }
            tabButtons += b
            bar.addView(b, LinearLayout.LayoutParams(0, dp(52), 1f))
        }
        root.addView(bar, LinearLayout.LayoutParams(MATCH, LinearLayout.LayoutParams.WRAP_CONTENT))

        setContentView(root)
        select(savedInstanceState?.getInt("tab", 0) ?: 0)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", current.coerceAtLeast(0))
    }

    private fun select(index: Int) {
        if (index == current) {
            screens[index].onShow()
            return
        }
        current = index
        content.removeAllViews()
        val view: View = screens[index].view
        content.addView(view, FrameLayout.LayoutParams(MATCH, MATCH))
        tabButtons.forEachIndexed { i, b ->
            val active = i == index
            b.setTextColor(if (active) Palette.accent else Palette.muted)
            b.setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
        }
        screens[index].onShow()
    }
}
