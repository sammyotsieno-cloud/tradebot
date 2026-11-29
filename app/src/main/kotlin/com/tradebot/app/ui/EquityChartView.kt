package com.tradebot.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.view.View

/** The practice balance after each closed trade, drawn in ink on graph paper. */
class EquityChartView(context: Context) : View(context) {

    private var points: DoubleArray = DoubleArray(0)
    private val gridStep = context.dp(22).toFloat()

    private val paperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color_PAPER
        style = Paint.Style.FILL
    }
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Palette.border
        style = Paint.Style.STROKE
        strokeWidth = context.dp(1).toFloat()
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Palette.rule
        strokeWidth = context.dp(1).toFloat()
    }
    private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dp(3).toFloat()
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Palette.muted
        style = Paint.Style.STROKE
        strokeWidth = context.dp(1).toFloat()
        pathEffect = DashPathEffect(floatArrayOf(context.dp(5).toFloat(), context.dp(5).toFloat()), 0f)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Palette.muted
        textSize = context.dp(12).toFloat()
        typeface = serif(false)
    }
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Palette.muted
        textSize = context.dp(13).toFloat()
        textAlign = Paint.Align.CENTER
        typeface = serif(false)
    }

    fun setPoints(values: DoubleArray) {
        points = values
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val r = context.dp(10).toFloat()
        val w0 = width.toFloat()
        val h0 = height.toFloat()
        canvas.drawRoundRect(0f, 0f, w0, h0, r, r, paperPaint)

        var gx = gridStep
        while (gx < w0) {
            canvas.drawLine(gx, 0f, gx, h0, gridPaint)
            gx += gridStep
        }
        var gy = gridStep
        while (gy < h0) {
            canvas.drawLine(0f, gy, w0, gy, gridPaint)
            gy += gridStep
        }
        canvas.drawRoundRect(0f, 0f, w0, h0, r, r, edgePaint)

        if (points.size < 2) {
            canvas.drawText("Your balance line appears after the first practice trade closes.", w0 / 2f, h0 / 2f, emptyPaint)
            return
        }

        val padX = context.dp(12).toFloat()
        val padTop = context.dp(24).toFloat()
        val padBottom = context.dp(12).toFloat()
        val w = w0 - 2 * padX
        val h = h0 - padTop - padBottom

        var lo = points.min()
        var hi = points.max()
        if (hi - lo < 1e-9) {
            lo -= 1.0
            hi += 1.0
        }
        val margin = (hi - lo) * 0.12
        lo -= margin
        hi += margin

        fun xAt(i: Int): Float = padX + w * i / (points.size - 1)
        fun yAt(v: Double): Float = padTop + h - ((v - lo) / (hi - lo)).toFloat() * h

        val ahead = points.last() >= points[0]
        val color = if (ahead) Palette.positive else Palette.negative
        inkPaint.color = color
        dotPaint.color = color

        val startY = yAt(points[0])
        canvas.drawLine(padX, startY, padX + w, startY, basePaint)
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("Start " + money(points[0]), padX, startY - context.dp(4), textPaint)

        val line = Path()
        for (i in points.indices) {
            if (i == 0) line.moveTo(xAt(i), yAt(points[i])) else line.lineTo(xAt(i), yAt(points[i]))
        }
        canvas.drawPath(line, inkPaint)
        if (points.size <= 40) {
            for (i in points.indices) canvas.drawCircle(xAt(i), yAt(points[i]), context.dp(3).toFloat(), dotPaint)
        }

        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("Now " + money(points.last()), padX + w, padTop - context.dp(8), textPaint)
        textPaint.textAlign = Paint.Align.LEFT
    }

    private companion object {
        val Color_PAPER: Int = android.graphics.Color.parseColor("#FFFEFA")
    }
}
