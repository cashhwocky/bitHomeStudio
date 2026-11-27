package com.bitdroid.homestudio.template

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Simple analog clock face for the "analog" clock style. */
class AnalogClockView(ctx: Context, private val faceColor: Int, private val handColor: Int, private val accent: Int) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val tick = object : Runnable {
        override fun run() { invalidate(); postDelayed(this, 1000L) }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); post(tick) }
    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val r = min(width, height) / 2f
        val cx = width / 2f
        val cy = height / 2f
        p.style = Paint.Style.FILL
        p.color = faceColor
        c.drawCircle(cx, cy, r, p)

        // hour ticks
        p.color = handColor
        p.strokeWidth = r * 0.03f
        for (i in 0 until 12) {
            val a = Math.toRadians(i * 30.0)
            val r1 = r * 0.82f; val r2 = r * 0.9f
            c.drawLine(cx + (r1 * sin(a)).toFloat(), cy - (r1 * cos(a)).toFloat(),
                cx + (r2 * sin(a)).toFloat(), cy - (r2 * cos(a)).toFloat(), p)
        }

        val cal = Calendar.getInstance()
        val h = cal.get(Calendar.HOUR) + cal.get(Calendar.MINUTE) / 60.0
        val m = cal.get(Calendar.MINUTE) + cal.get(Calendar.SECOND) / 60.0
        val s = cal.get(Calendar.SECOND).toDouble()
        hand(c, cx, cy, h * 30.0, r * 0.5f, r * 0.07f, handColor)
        hand(c, cx, cy, m * 6.0, r * 0.72f, r * 0.05f, handColor)
        hand(c, cx, cy, s * 6.0, r * 0.78f, r * 0.02f, accent)
        p.style = Paint.Style.FILL
        p.color = accent
        c.drawCircle(cx, cy, r * 0.05f, p)
    }

    private fun hand(c: Canvas, cx: Float, cy: Float, deg: Double, len: Float, w: Float, color: Int) {
        val a = Math.toRadians(deg)
        p.color = color
        p.strokeWidth = w
        c.drawLine(cx, cy, cx + (len * sin(a)).toFloat(), cy - (len * cos(a)).toFloat(), p)
    }
}
