package com.tradebot.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View

/** A simple line chart of account equity after each closed trade. */
class EquityChartView(context: Context) : View(context) {

    private var points: DoubleArray = DoubleArray(0)

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Palette.accent
        style = Paint.Style.STROKE
        strokeWidth = context.dp(2).toFloat()
    }
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Palette.border
        style = Paint.Style.STROKE
        strokeWidth = context.dp(1).toFloat()
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Palette.muted
        textSize = context.dp(12).toFloat()
    }

    fun setPoints(values: DoubleArray) {
        points = values
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val pad = context.dp(8).toFloat()
        val w = width.toFloat() - 2 * pad
        val h = height.toFloat() - 2 * pad

        if (points.size < 2) {
            canvas.drawText("The chart appears after the first closed trade.", pad, height / 2f, textPaint)
            return
        }

        var lo = points.min()
        var hi = points.max()
        if (hi - lo < 1e-9) {
            lo -= 1.0
            hi += 1.0
        }
        val margin = (hi - lo) * 0.1
        lo -= margin
        hi += margin

        // dashed-looking baseline at the starting equity
        val startY = pad + h - ((points[0] - lo) / (hi - lo)).toFloat() * h
        canvas.drawLine(pad, startY, pad + w, startY, basePaint)

        val path = Path()
        for (i in points.indices) {
            val x = pad + w * i / (points.size - 1)
            val y = pad + h - ((points[i] - lo) / (hi - lo)).toFloat() * h
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        canvas.drawPath(path, linePaint)
    }
}
