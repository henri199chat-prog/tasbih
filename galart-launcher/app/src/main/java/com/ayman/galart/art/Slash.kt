package com.ayman.galart.art

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Path
import kotlin.math.cos
import kotlin.math.sin

/** The cut an app comes out of: one straight line through the orb, both halves of the screen moved a few dp along it. */
class Slash(private val x: Float, private val y: Float, w: Float, h: Float, deg: Float = -57f) {
    private val a = Math.toRadians(deg.toDouble())
    private val dx = cos(a).toFloat()
    private val dy = sin(a).toFloat()
    private val far = w + h
    private val left = half(-1f)
    private val right = half(1f)
    private val gap = tapered(5.2f, 1f)
    private val hot = tapered(1.7f, 0.86f)
    private val haze = tapered(16f, 0.8f)
    private val sparks = Embers(34, x, y, 74f, 74f, 31, up = false)

    private fun half(s: Float): Path {
        val nx = -dy * s; val ny = dx * s
        return Path().poly(listOf(P(x - dx * far, y - dy * far), P(x + dx * far, y + dy * far), P(x + dx * far + nx * far, y + dy * far + ny * far), P(x - dx * far + nx * far, y - dy * far + ny * far)))
    }

    /** widest at the orb, nothing at either end */
    private fun tapered(wide: Float, reach: Float): Path {
        val up = 640f * reach; val down = 520f * reach
        return Path().taper(listOf(P(x, y), P(x + dx * up, y + dy * up)), wide, 0f).taper(listOf(P(x, y), P(x - dx * down, y - dy * down)), wide, 0f)
    }

    /** [scene] is drawn twice, once for each half; [t] 0..1 is how far they have moved */
    inline fun draw(c: Canvas, t: Float, scene: Canvas.() -> Unit) {
        c.drawColor(0xFF000000.toInt())
        c.saved { shift(this, -t); scene() }
        c.saved { shift(this, t); scene() }
        light(c, t)
    }

    fun shift(c: Canvas, t: Float) {
        val s = if (t < 0) -1f else 1f
        c.translate(dx * 2.6f * t + -dy * s * 2.6f * kotlin.math.abs(t), dy * 2.6f * t + dx * s * 2.6f * kotlin.math.abs(t))
        c.clipPath(if (t < 0) left else right)
    }

    fun light(c: Canvas, t: Float) {
        HAZE.alpha = (170 * t).toInt()
        c.drawPath(haze, HAZE)
        c.drawPath(gap, RED)
        c.drawPath(hot, HOT)
        sparks.draw(c, t)
    }

    private companion object {
        val HAZE = fill(Pal.CRIMSON).apply { maskFilter = BlurMaskFilter(11f, BlurMaskFilter.Blur.NORMAL) }
        val RED = fill(Pal.CRIMSON)
        val HOT = fill(Pal.HOT)
    }
}
