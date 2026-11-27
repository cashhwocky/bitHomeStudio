package com.bitdroid.homestudio.template

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** Turns any app icon into the design's shape + theme. */
class Icons(private val res: Resources, private val d: Design) {

    fun make(src: Drawable, size: Int): Drawable {
        if (size <= 0) return src
        val dr = src.mutate()
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        if (d.iconShape == "original" && d.iconTheme == "original") {
            dr.setBounds(0, 0, size, size); dr.draw(c)
            return BitmapDrawable(res, bmp)
        }

        val path = shapePath(size.toFloat())
        c.save()
        c.clipPath(path)

        when (d.iconTheme) {
            "mono" -> {
                c.drawColor(blend(d.accent, if (d.darkText) Color.WHITE else Color.BLACK, 0.78f))
                val glyph = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val gc = Canvas(glyph)
                val mono = if (Build.VERSION.SDK_INT >= 33 && dr is AdaptiveIconDrawable) dr.monochrome else null
                val fg = if (dr is AdaptiveIconDrawable) dr.foreground else null
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                when {
                    mono != null -> {
                        drawLayer(gc, mono.mutate(), size, 1.5f)
                        paint.colorFilter = PorterDuffColorFilter(d.accent, PorterDuff.Mode.SRC_IN)
                    }
                    fg != null -> {
                        drawLayer(gc, fg, size, 1.5f)
                        paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
                    }
                    else -> {
                        drawLayer(gc, dr, size, 0.62f)
                        paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
                    }
                }
                c.drawBitmap(glyph, 0f, 0f, paint)
            }
            "bubble" -> {
                c.drawColor(blend(d.accent, Color.WHITE, 0.55f))
                val fg: Drawable? = if (dr is AdaptiveIconDrawable) dr.foreground else null
                if (fg != null) drawLayer(c, fg, size, 1.5f) else drawLayer(c, dr, size, 0.62f)
            }
            else -> {
                if (dr is AdaptiveIconDrawable) {
                    val bg: Drawable? = dr.background
                    val fg: Drawable? = dr.foreground
                    if (bg != null) drawLayer(c, bg, size, 1.5f)
                    if (fg != null) drawLayer(c, fg, size, 1.5f)
                } else {
                    dr.setBounds(0, 0, size, size); dr.draw(c)
                }
            }
        }
        c.restore()
        return BitmapDrawable(res, bmp)
    }

    /** scale 1.5 = adaptive layer (108dp canvas, 72dp visible); smaller = inset legacy icon. */
    private fun drawLayer(c: Canvas, dr: Drawable, size: Int, scale: Float) {
        val s = (size * scale).toInt()
        val off = (size - s) / 2
        dr.setBounds(off, off, off + s, off + s)
        dr.draw(c)
    }

    fun shapePath(s: Float): Path = Path().apply {
        when (d.iconShape) {
            "square" -> addRect(0f, 0f, s, s, Path.Direction.CW)
            "rounded" -> addRoundRect(0f, 0f, s, s, s * 0.22f, s * 0.22f, Path.Direction.CW)
            "teardrop" -> addRoundRect(0f, 0f, s, s,
                floatArrayOf(s * 0.5f, s * 0.5f, s * 0.5f, s * 0.5f, s * 0.12f, s * 0.12f, s * 0.5f, s * 0.5f), Path.Direction.CW)
            "squircle" -> {
                val r = s / 2f
                for (i in 0..120) {
                    val t = Math.toRadians(i * 3.0)
                    val ct = cos(t); val st = sin(t)
                    val x = r + r * Math.signum(ct) * abs(ct).pow(0.5)
                    val y = r + r * Math.signum(st) * abs(st).pow(0.5)
                    if (i == 0) moveTo(x.toFloat(), y.toFloat()) else lineTo(x.toFloat(), y.toFloat())
                }
                close()
            }
            "original" -> addRect(0f, 0f, s, s, Path.Direction.CW)
            else -> addCircle(s / 2f, s / 2f, s / 2f, Path.Direction.CW)
        }
    }

    companion object {
        fun blend(a: Int, b: Int, t: Float): Int {
            val r = (Color.red(a) * (1 - t) + Color.red(b) * t).toInt()
            val g = (Color.green(a) * (1 - t) + Color.green(b) * t).toInt()
            val bl = (Color.blue(a) * (1 - t) + Color.blue(b) * t).toInt()
            return Color.rgb(r, g, bl)
        }
    }
}
