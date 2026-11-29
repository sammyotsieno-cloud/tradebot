package com.tradebot.app.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One tab of the app. */
interface Screen {
    val title: String
    val subtitle: String get() = ""
    val view: View
    fun onShow()
}

object Tab {
    const val HOME = 0
    const val PRACTICE = 1
    const val TEST = 2
    const val SETTINGS = 3
    const val HELP = 4
}

/** Paper and ink: a warm paper background, navy ink, a green ledger pen for gains and a red pencil for losses. */
object Palette {
    val background: Int = Color.parseColor("#F6EFDC")
    val card: Int = Color.parseColor("#FFFDF6")
    val border: Int = Color.parseColor("#E3D6B8")
    val soft: Int = Color.parseColor("#F3EAD2")
    val rule: Int = Color.parseColor("#D5E1EF")
    val margin: Int = Color.parseColor("#E9A9A0")
    val text: Int = Color.parseColor("#1E2F4A")
    val muted: Int = Color.parseColor("#6E6A5E")
    val accent: Int = Color.parseColor("#2F4C7A")
    val positive: Int = Color.parseColor("#2E7D55")
    val negative: Int = Color.parseColor("#B8433A")
    val warning: Int = Color.parseColor("#B7791F")
}

internal const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
internal const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

fun tint(color: Int, alpha: Float): Int =
    Color.argb((alpha * 255).toInt(), Color.red(color), Color.green(color), Color.blue(color))

/** Handwriting for headings (the phone's built-in cursive font) and a book serif for everything else. */
fun handwriting(): Typeface = Typeface.create("cursive", Typeface.BOLD)

fun serif(bold: Boolean): Typeface = Typeface.create(Typeface.SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)

fun Context.roundedBg(fill: Int, radiusDp: Int, strokeColor: Int? = null): GradientDrawable {
    val bg = GradientDrawable()
    bg.setColor(fill)
    bg.cornerRadius = dp(radiusDp).toFloat()
    if (strokeColor != null) bg.setStroke(dp(1), strokeColor)
    return bg
}

private fun Context.below(view: View, bottomDp: Int) {
    val lp = LinearLayout.LayoutParams(MATCH, WRAP)
    lp.setMargins(0, 0, 0, dp(bottomDp))
    view.layoutParams = lp
}

/** A page: optionally ruled like writing paper, with a red margin line on the left. */
class PageLayout(context: Context, private val ruled: Boolean) : LinearLayout(context) {

    private val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Palette.rule
        strokeWidth = context.dp(1).toFloat()
    }
    private val marginPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Palette.margin
        strokeWidth = context.dp(2).toFloat()
    }
    private val clip = Path()
    private val spacing = context.dp(28).toFloat()
    private val radius = context.dp(14).toFloat()
    private val marginX = context.dp(30).toFloat()

    init {
        orientation = VERTICAL
        setWillNotDraw(false)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!ruled) return
        clip.reset()
        clip.addRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), radius, radius, Path.Direction.CW)
        val saved = canvas.save()
        canvas.clipPath(clip)
        var y = paddingTop.toFloat() + spacing
        while (y < height) {
            canvas.drawLine(0f, y, width.toFloat(), y, rulePaint)
            y += spacing
        }
        canvas.drawLine(marginX, 0f, marginX, height.toFloat(), marginPaint)
        canvas.restoreToCount(saved)
    }
}

private fun Context.page(ruled: Boolean): LinearLayout {
    val box = PageLayout(this, ruled)
    box.background = roundedBg(Palette.card, 14, Palette.border)
    box.elevation = dp(2).toFloat()
    if (ruled) box.setPadding(dp(42), dp(16), dp(16), dp(16)) else box.setPadding(dp(16), dp(16), dp(16), dp(16))
    below(box, 14)
    return box
}

/** A plain cream page. Add it to a vertical LinearLayout. */
fun Context.card(): LinearLayout = page(false)

/** A page ruled like writing paper, for the cards that matter most. */
fun Context.pageCard(): LinearLayout = page(true)

fun Context.label(text: String, sizeSp: Float = 15f, bold: Boolean = false, color: Int = Palette.text): TextView {
    val t = TextView(this)
    t.text = text
    t.textSize = sizeSp
    t.setTextColor(color)
    t.typeface = serif(bold)
    t.setLineSpacing(0f, 1.15f)
    return t
}

/** A handwritten heading. */
fun Context.heading(text: String, sizeSp: Float = 24f): TextView {
    val t = TextView(this)
    t.text = text
    t.textSize = sizeSp
    t.setTextColor(Palette.accent)
    t.typeface = handwriting()
    t.setPadding(0, 0, 0, dp(4))
    return t
}

fun Context.caption(text: String, color: Int = Palette.muted): TextView = label(text, 13f, false, color)

fun Context.bigNumber(text: String, color: Int = Palette.text): TextView = label(text, 36f, true, color)

/** Fixed-width text for technical details. */
fun Context.mono(text: String, sizeSp: Float = 11f): TextView {
    val t = TextView(this)
    t.text = text
    t.textSize = sizeSp
    t.typeface = Typeface.MONOSPACE
    t.setTextColor(Palette.text)
    t.setTextIsSelectable(true)
    return t
}

fun Context.spacer(heightDp: Int): View {
    val v = View(this)
    v.layoutParams = LinearLayout.LayoutParams(MATCH, dp(heightDp))
    return v
}

fun Context.divider(): View {
    val v = View(this)
    v.setBackgroundColor(Palette.border)
    val lp = LinearLayout.LayoutParams(MATCH, dp(1))
    lp.setMargins(0, dp(10), 0, dp(10))
    v.layoutParams = lp
    return v
}

/** A rubber-stamp style label such as "WATCHING THE MARKET". */
fun Context.pill(text: String, color: Int): TextView {
    val t = TextView(this)
    t.text = text.uppercase(Locale.US)
    t.textSize = 11f
    t.typeface = serif(true)
    t.letterSpacing = 0.06f
    t.setTextColor(color)
    val bg = GradientDrawable()
    bg.setColor(tint(color, 0.08f))
    bg.cornerRadius = dp(6).toFloat()
    bg.setStroke(dp(2), tint(color, 0.8f))
    t.background = bg
    t.setPadding(dp(10), dp(4), dp(10), dp(4))
    t.rotation = -3f
    t.layoutParams = LinearLayout.LayoutParams(WRAP, WRAP)
    return t
}

fun Context.row(): LinearLayout {
    val r = LinearLayout(this)
    r.orientation = LinearLayout.HORIZONTAL
    r.gravity = Gravity.CENTER_VERTICAL
    r.layoutParams = LinearLayout.LayoutParams(MATCH, WRAP)
    return r
}

/** A button that dims when disabled. */
class AppButton(context: Context) : Button(context) {
    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        alpha = if (enabled) 1f else 0.5f
    }
}

enum class ButtonKind { PRIMARY, SECONDARY, DANGER }

fun Context.actionButton(text: String, kind: ButtonKind = ButtonKind.PRIMARY, onClick: () -> Unit): Button {
    val b = AppButton(this)
    b.text = text
    b.setAllCaps(false)
    b.textSize = 15f
    b.typeface = serif(true)
    b.stateListAnimator = null
    val fill: Int
    val textColor: Int
    val stroke: Int?
    val rippleColor: Int
    when (kind) {
        ButtonKind.PRIMARY -> { fill = Palette.accent; textColor = Color.WHITE; stroke = null; rippleColor = tint(Color.WHITE, 0.3f) }
        ButtonKind.SECONDARY -> { fill = Palette.card; textColor = Palette.accent; stroke = Palette.accent; rippleColor = tint(Palette.accent, 0.15f) }
        ButtonKind.DANGER -> { fill = Palette.card; textColor = Palette.negative; stroke = Palette.negative; rippleColor = tint(Palette.negative, 0.15f) }
    }
    b.setTextColor(textColor)
    val content = roundedBg(fill, 10, stroke)
    val mask = roundedBg(Color.WHITE, 10)
    b.background = RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask)
    val lp = LinearLayout.LayoutParams(MATCH, dp(50))
    lp.setMargins(0, dp(4), 0, dp(12))
    b.layoutParams = lp
    b.setOnClickListener { onClick() }
    return b
}

/** A small button for rows inside cards. */
fun Context.smallButton(text: String, onClick: () -> Unit): Button {
    val b = actionButton(text, ButtonKind.SECONDARY, onClick)
    b.textSize = 13f
    b.minWidth = 0
    b.minimumWidth = 0
    b.setPadding(dp(14), 0, dp(14), 0)
    val lp = LinearLayout.LayoutParams(WRAP, dp(38))
    lp.setMargins(dp(8), 0, 0, 0)
    b.layoutParams = lp
    return b
}

/** A full-width secondary button for use inside cards. */
fun Context.smallButtonFull(text: String, onClick: () -> Unit): Button {
    val b = actionButton(text, ButtonKind.SECONDARY, onClick)
    val lp = LinearLayout.LayoutParams(MATCH, dp(44))
    lp.setMargins(0, dp(2), 0, 0)
    b.layoutParams = lp
    return b
}

/** A row of equal ledger cells, each with a big value and a caption. */
fun Context.statTiles(items: List<Pair<String, String>>): LinearLayout {
    val r = LinearLayout(this)
    r.orientation = LinearLayout.HORIZONTAL
    r.layoutParams = LinearLayout.LayoutParams(MATCH, WRAP)
    items.forEachIndexed { i, (value, caption) ->
        val tile = LinearLayout(this)
        tile.orientation = LinearLayout.VERTICAL
        tile.background = roundedBg(Palette.soft, 10, Palette.border)
        tile.setPadding(dp(10), dp(10), dp(10), dp(10))
        tile.addView(label(value, 17f, true))
        tile.addView(caption(caption))
        val lp = LinearLayout.LayoutParams(0, WRAP, 1f)
        lp.setMargins(if (i == 0) 0 else dp(4), 0, if (i == items.size - 1) 0 else dp(4), 0)
        r.addView(tile, lp)
    }
    return r
}

/** A heading you can tap to show or hide the content underneath. */
fun Context.collapsible(titleText: String, content: View, startOpen: Boolean = false): LinearLayout {
    val box = LinearLayout(this)
    box.orientation = LinearLayout.VERTICAL
    box.layoutParams = LinearLayout.LayoutParams(MATCH, WRAP)
    val header = label((if (startOpen) "▾  " else "▸  ") + titleText, 15f, true, Palette.accent)
    header.setPadding(0, dp(10), 0, dp(10))
    content.visibility = if (startOpen) View.VISIBLE else View.GONE
    header.setOnClickListener {
        val show = content.visibility != View.VISIBLE
        content.visibility = if (show) View.VISIBLE else View.GONE
        header.text = (if (show) "▾  " else "▸  ") + titleText
    }
    box.addView(header)
    box.addView(content)
    return box
}

/** A highlighted note with plain explanation text, like a sticky note. */
fun Context.note(text: String, color: Int = Palette.warning): TextView {
    val t = label(text, 13f, false, Palette.text)
    t.background = roundedBg(tint(color, 0.14f), 8)
    t.setPadding(dp(12), dp(10), dp(12), dp(10))
    val lp = LinearLayout.LayoutParams(MATCH, WRAP)
    lp.setMargins(0, dp(4), 0, dp(12))
    t.layoutParams = lp
    return t
}

fun Context.progressBar(percent: Int, color: Int = Palette.positive): ProgressBar {
    val p = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
    p.max = 100
    p.progress = percent.coerceIn(0, 100)
    p.progressTintList = ColorStateList.valueOf(color)
    p.progressBackgroundTintList = ColorStateList.valueOf(Palette.border)
    val lp = LinearLayout.LayoutParams(MATCH, dp(8))
    lp.setMargins(0, dp(8), 0, dp(4))
    p.layoutParams = lp
    return p
}

/** A spinning wheel with text next to it, shown while something loads. */
fun Context.loadingRow(text: String): LinearLayout {
    val r = row()
    val spinner = ProgressBar(this, null, android.R.attr.progressBarStyleSmall)
    r.addView(spinner, LinearLayout.LayoutParams(dp(22), dp(22)))
    val t = label(text, 14f, false, Palette.muted)
    t.setPadding(dp(10), 0, 0, 0)
    r.addView(t)
    r.setPadding(0, dp(6), 0, dp(6))
    return r
}

/** One line of a checklist: a circle (ticked when done), a heading, a detail line and an optional button. */
fun Context.stepRow(done: Boolean, heading: String, detail: String, actionText: String?, action: (() -> Unit)?): LinearLayout {
    val r = row()
    r.setPadding(0, dp(8), 0, dp(8))
    val mark = TextView(this)
    mark.gravity = Gravity.CENTER
    mark.textSize = 14f
    mark.typeface = serif(true)
    val bg = GradientDrawable()
    bg.shape = GradientDrawable.OVAL
    if (done) {
        mark.text = "✓"
        mark.setTextColor(Color.WHITE)
        bg.setColor(Palette.positive)
    } else {
        mark.text = ""
        bg.setColor(Color.TRANSPARENT)
        bg.setStroke(dp(2), Palette.muted)
    }
    mark.background = bg
    r.addView(mark, LinearLayout.LayoutParams(dp(26), dp(26)))

    val texts = LinearLayout(this)
    texts.orientation = LinearLayout.VERTICAL
    texts.setPadding(dp(12), 0, 0, 0)
    texts.addView(label(heading, 15f, true))
    texts.addView(caption(detail))
    r.addView(texts, LinearLayout.LayoutParams(0, WRAP, 1f))

    if (actionText != null && action != null && !done) r.addView(smallButton(actionText, action))
    return r
}

/** A text box with a paper look. */
fun Context.styleField(input: android.widget.EditText) {
    input.typeface = serif(false)
    input.textSize = 16f
    input.setTextColor(Palette.text)
    input.setHintTextColor(Palette.muted)
    input.background = roundedBg(Palette.card, 10, Palette.border)
    input.setPadding(dp(12), dp(10), dp(12), dp(10))
    val lp = LinearLayout.LayoutParams(MATCH, WRAP)
    lp.setMargins(0, dp(4), 0, dp(10))
    input.layoutParams = lp
}

/** A drop-down with a border and an arrow. Add the returned view, not the spinner itself. */
fun Context.dropdown(spinner: Spinner): FrameLayout {
    val box = FrameLayout(this)
    box.background = roundedBg(Palette.card, 10, Palette.border)
    val lp = LinearLayout.LayoutParams(MATCH, WRAP)
    lp.setMargins(0, dp(4), 0, dp(10))
    box.layoutParams = lp
    spinner.background = null
    spinner.setPadding(dp(8), dp(8), dp(34), dp(8))
    box.addView(spinner, FrameLayout.LayoutParams(MATCH, dp(48)))
    val arrow = label("▾", 18f, true, Palette.accent)
    val alp = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.END or Gravity.CENTER_VERTICAL)
    alp.setMargins(0, 0, dp(14), 0)
    box.addView(arrow, alp)
    return box
}

/** A bookmark ribbon that hangs from the top of the screen and shows the account's status colour. */
class RibbonView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    init {
        paint.color = Palette.muted
        elevation = context.dp(2).toFloat()
    }

    fun setRibbonColor(color: Int) {
        paint.color = color
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val notch = h * 0.22f
        path.reset()
        path.moveTo(0f, 0f)
        path.lineTo(w, 0f)
        path.lineTo(w, h)
        path.lineTo(w / 2f, h - notch)
        path.lineTo(0f, h)
        path.close()
        canvas.drawPath(path, paint)
    }
}

fun money(value: Double): String = "$" + String.format(Locale.US, "%,.2f", value)

fun signedMoney(value: Double): String =
    (if (value >= 0.0) "+$" else "-$") + String.format(Locale.US, "%,.2f", kotlin.math.abs(value))

private val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.US)
private val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.US)

/** The phone's own time zone, e.g. "Sun 29 Nov, 17:00". */
fun localTime(millis: Long): String = timeFormat.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

fun localDate(millis: Long): String = dateFormat.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

fun greeting(millis: Long): String {
    val hour = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).hour
    return when {
        hour < 12 -> "Good morning"
        hour < 18 -> "Good afternoon"
        else -> "Good evening"
    }
}

fun timeAgo(millis: Long, now: Long = System.currentTimeMillis()): String {
    val minutes = (now - millis) / 60_000L
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 24 * 60 -> "${minutes / 60} h ago"
        else -> "${minutes / (24 * 60)} days ago"
    }
}
