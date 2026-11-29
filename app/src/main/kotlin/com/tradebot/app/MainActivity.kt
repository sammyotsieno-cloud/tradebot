package com.tradebot.app

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.tradebot.app.ui.HelpScreen
import com.tradebot.app.ui.HomeScreen
import com.tradebot.app.ui.MATCH
import com.tradebot.app.ui.Palette
import com.tradebot.app.ui.PracticeScreen
import com.tradebot.app.ui.RibbonView
import com.tradebot.app.ui.Screen
import com.tradebot.app.ui.SettingsScreen
import com.tradebot.app.ui.Tab
import com.tradebot.app.ui.TestScreen
import com.tradebot.app.ui.WRAP
import com.tradebot.app.ui.dp
import com.tradebot.app.ui.handwriting
import com.tradebot.app.ui.label
import com.tradebot.app.ui.roundedBg
import com.tradebot.app.ui.serif
import com.tradebot.app.ui.statusInfo
import com.tradebot.app.ui.tint

/** Five tabs on a paper-and-ink theme: Home, Practice, Test, Settings, Help. */
class MainActivity : Activity() {

    private class NavItem(val wrapper: FrameLayout, val icon: ImageView, val text: TextView)

    private lateinit var settings: AppSettings
    private lateinit var store: PaperStore
    private lateinit var content: FrameLayout
    private lateinit var headerTitle: TextView
    private lateinit var headerSubtitle: TextView
    private lateinit var ribbon: RibbonView
    private val navItems = mutableListOf<NavItem>()
    private val screens = mutableListOf<Screen>()
    private var current = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        settings = AppSettings(this)
        store = PaperUpdater.store(this)
        BackgroundScheduler.apply(this, settings)

        val go: (Int) -> Unit = { select(it) }
        screens += HomeScreen(this, settings, store, go)
        screens += PracticeScreen(this, settings, store)
        screens += TestScreen(this, settings)
        screens += SettingsScreen(this, settings, store)
        screens += HelpScreen(this)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Palette.background)
        root.fitsSystemWindows = true // keeps content clear of the system bars on Android 15+

        // --- header: handwritten title, a line under it like a ledger, and a status ribbon ---
        val header = FrameLayout(this)
        header.setPadding(dp(20), dp(10), dp(20), dp(8))
        val titles = LinearLayout(this)
        titles.orientation = LinearLayout.VERTICAL
        titles.setPadding(0, 0, dp(40), 0)
        headerTitle = TextView(this)
        headerTitle.typeface = handwriting()
        headerTitle.textSize = 30f
        headerTitle.setTextColor(Palette.accent)
        headerSubtitle = label("", 13f, false, Palette.muted)
        titles.addView(headerTitle)
        titles.addView(headerSubtitle)
        header.addView(titles, FrameLayout.LayoutParams(MATCH, WRAP))
        ribbon = RibbonView(this)
        val rlp = FrameLayout.LayoutParams(dp(22), dp(46), Gravity.TOP or Gravity.END)
        rlp.setMargins(0, -dp(10), 0, 0)
        header.addView(ribbon, rlp)
        ribbon.setOnClickListener { showStatus() }
        root.addView(header, LinearLayout.LayoutParams(MATCH, WRAP))
        root.addView(ledgerLine())

        content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(MATCH, 0, 1f))

        // --- bottom navigation ---
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.setBackgroundColor(Palette.card)
        bar.elevation = dp(6).toFloat()
        val names = listOf("Home", "Practice", "Test", "Settings", "Help")
        val icons = listOf(R.drawable.ic_tab_home, R.drawable.ic_tab_practice, R.drawable.ic_tab_test, R.drawable.ic_tab_settings, R.drawable.ic_tab_help)
        names.forEachIndexed { index, name ->
            val item = LinearLayout(this)
            item.orientation = LinearLayout.VERTICAL
            item.gravity = Gravity.CENTER_HORIZONTAL
            item.setPadding(0, dp(8), 0, dp(8))
            val wrapper = FrameLayout(this)
            val icon = ImageView(this)
            icon.setImageResource(icons[index])
            wrapper.addView(icon, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
            item.addView(wrapper, LinearLayout.LayoutParams(dp(56), dp(30)))
            val text = label(name, 11f, true, Palette.muted)
            text.gravity = Gravity.CENTER
            item.addView(text, LinearLayout.LayoutParams(WRAP, WRAP))
            item.setOnClickListener { select(index) }
            navItems += NavItem(wrapper, icon, text)
            bar.addView(item, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        root.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))

        setContentView(root)
        select(savedInstanceState?.getInt("tab", 0) ?: 0)

        if (!settings.welcomed) {
            settings.welcomed = true
            AlertDialog.Builder(this)
                .setTitle("Welcome to TradeBot")
                .setMessage(
                    "This app practises trading with fake money on real prices, so you can see how a strategy behaves before " +
                        "risking anything.\n\n" +
                        "1. Tap \"Check the market now\" on the Home screen.\n" +
                        "2. Turn on automatic checking in Settings.\n" +
                        "3. Come back and watch what the bot does.\n\n" +
                        "It cannot place real orders. The Help tab explains everything in plain words."
                )
                .setPositiveButton("Got it", null)
                .setNegativeButton("Open Help") { _, _ -> select(Tab.HELP) }
                .show()
        }
    }

    override fun onResume() {
        super.onResume()
        if (current >= 0) {
            screens[current].onShow()
            refreshHeader()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", current.coerceAtLeast(0))
    }

    private fun ledgerLine(): View {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val thick = View(this)
        thick.setBackgroundColor(tint(Palette.accent, 0.7f))
        box.addView(thick, LinearLayout.LayoutParams(MATCH, dp(2)))
        val gap = View(this)
        box.addView(gap, LinearLayout.LayoutParams(MATCH, dp(2)))
        val thin = View(this)
        thin.setBackgroundColor(tint(Palette.accent, 0.35f))
        box.addView(thin, LinearLayout.LayoutParams(MATCH, dp(1)))
        return box
    }

    private fun currentStatus() = try {
        statusInfo(store.load(), settings, System.currentTimeMillis())
    } catch (e: Exception) {
        com.tradebot.app.ui.StatusInfo("Problem", Palette.negative, "The practice account file could not be read. Reset it in Settings.")
    }

    private fun refreshHeader() {
        if (current < 0) return
        headerTitle.text = screens[current].title
        headerSubtitle.text = screens[current].subtitle
        headerSubtitle.visibility = if (screens[current].subtitle.isEmpty()) View.GONE else View.VISIBLE
        ribbon.setRibbonColor(currentStatus().color)
    }

    private fun showStatus() {
        val s = currentStatus()
        Toast.makeText(this, s.label + ". " + s.sentence, Toast.LENGTH_LONG).show()
    }

    private fun select(index: Int) {
        if (index != current) {
            current = index
            content.removeAllViews()
            val view: View = screens[index].view
            view.alpha = 0f
            content.addView(view, FrameLayout.LayoutParams(MATCH, MATCH))
            view.animate().alpha(1f).setDuration(160).start()
            navItems.forEachIndexed { i, item ->
                val active = i == index
                val color = if (active) Palette.accent else Palette.muted
                item.icon.setColorFilter(color)
                item.text.setTextColor(color)
                item.wrapper.background = if (active) roundedBg(tint(Palette.accent, 0.14f), 15) else null
            }
        }
        screens[index].onShow()
        refreshHeader()
    }
}
