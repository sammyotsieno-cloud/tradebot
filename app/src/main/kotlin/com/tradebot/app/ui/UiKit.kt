package com.tradebot.app.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** One tab of the app. */
interface Screen {
    val view: View
    fun onShow()
}

object Palette {
    val background: Int = Color.parseColor("#F4F5F7")
    val card: Int = Color.parseColor("#FFFFFF")
    val border: Int = Color.parseColor("#D8DEE4")
    val text: Int = Color.parseColor("#1F2328")
    val muted: Int = Color.parseColor("#656D76")
    val accent: Int = Color.parseColor("#1F6FEB")
    val positive: Int = Color.parseColor("#1A7F37")
    val negative: Int = Color.parseColor("#CF222E")
    val warning: Int = Color.parseColor("#9A6700")
}

internal const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
internal const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

/** A white rounded box. Add it to a vertical LinearLayout. */
fun Context.card(): LinearLayout {
    val box = LinearLayout(this)
    box.orientation = LinearLayout.VERTICAL
    val bg = GradientDrawable()
    bg.setColor(Palette.card)
    bg.cornerRadius = dp(12).toFloat()
    bg.setStroke(dp(1), Palette.border)
    box.background = bg
    box.setPadding(dp(16), dp(14), dp(16), dp(14))
    val lp = LinearLayout.LayoutParams(MATCH, WRAP)
    lp.setMargins(0, 0, 0, dp(12))
    box.layoutParams = lp
    return box
}

fun Context.label(text: String, sizeSp: Float = 14f, bold: Boolean = false, color: Int = Palette.text): TextView {
    val t = TextView(this)
    t.text = text
    t.textSize = sizeSp
    t.setTextColor(color)
    if (bold) t.setTypeface(t.typeface, Typeface.BOLD)
    return t
}

/** Fixed-width text for reports and logs. */
fun Context.mono(text: String, sizeSp: Float = 11f): TextView {
    val t = TextView(this)
    t.text = text
    t.textSize = sizeSp
    t.typeface = Typeface.MONOSPACE
    t.setTextColor(Palette.text)
    t.setTextIsSelectable(true)
    return t
}

fun Context.actionButton(text: String, onClick: () -> Unit): Button {
    val b = Button(this)
    b.text = text
    b.setAllCaps(false)
    b.setTextColor(Color.WHITE)
    val bg = GradientDrawable()
    bg.setColor(Palette.accent)
    bg.cornerRadius = dp(10).toFloat()
    b.background = bg
    val lp = LinearLayout.LayoutParams(MATCH, dp(48))
    lp.setMargins(0, dp(4), 0, dp(12))
    b.layoutParams = lp
    b.setOnClickListener { onClick() }
    return b
}

fun Context.spacer(heightDp: Int): View {
    val v = View(this)
    v.layoutParams = LinearLayout.LayoutParams(MATCH, dp(heightDp))
    return v
}

fun money(value: Double): String = String.format(java.util.Locale.US, "%,.2f", value)

fun signedMoney(value: Double): String =
    (if (value >= 0.0) "+" else "-") + String.format(java.util.Locale.US, "%,.2f", kotlin.math.abs(value))

/** 2026-11-29 08:00 UTC */
fun utcTime(millis: Long): String =
    java.time.Instant.ofEpochMilli(millis).toString().substring(0, 16).replace('T', ' ') + " UTC"
