package com.ayman.galart.art

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Path
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Black lightning: the bolt itself is a hole, the light is what bleeds out around it. Shapes are made when it strikes
 * (a new one every time); drawing one allocates nothing.
 */
class Bolt(a: P, b: P, seed: Int, private val w: Float = 2.1f) {
    private val core = Path()
    private val hot = Path()
    private val red = Path()
    private val haze = Path()

    init {
        val r = Rng(seed)
        val main = broken(a, b, r)
        add(main, w)
        repeat(2 + r.i(2)) {
            val i = 1 + r.i(main.size - 2)
            val ang = atan2(b.y - a.y, b.x - a.x) + r.sign() * r.f(0.35f, 0.7f)
            val l = hypot(b.x - a.x, b.y - a.y) * r.f(0.2f, 0.4f)
            add(broken(main[i], P(main[i].x + l * cos(ang), main[i].y + l * sin(ang)), r), w * 0.55f)
        }
    }

    /** few pieces, long and dead straight; now and then a short hard step to the side */
    private fun broken(a: P, b: P, r: Rng): List<P> {
        val d = hypot(b.x - a.x, b.y - a.y)
        val nx = -(b.y - a.y) / d
        val ny = (b.x - a.x) / d
        val out = arrayListOf(a)
        var s = r.f(0.14f, 0.26f)
        var o = r.sign() * d * r.f(0.03f, 0.07f)
        while (s < 0.88f) {
            out.add(P(lerp(a.x, b.x, s) + nx * o, lerp(a.y, b.y, s) + ny * o))
            // the step crosses to the other side fast, the piece after it runs long and nearly straight
            if (out.size % 2 == 0) { s += r.f(0.05f, 0.09f); o = -o * r.f(0.5f, 1.1f) } else { s += r.f(0.2f, 0.34f); o *= r.f(0.4f, 1.3f) }
        }
        out.add(b)
        return out
    }

    private fun add(p: List<P>, w: Float) {
        core.blade(p, w)
        hot.blade(p, w + 1.3f, tip = 0.25f)
        red.blade(p, w + 3f, tip = 0.8f)
        haze.blade(p, w + 11f, tip = 4f)
    }

    fun draw(c: Canvas, e: Float) {
        HAZE.alpha = (210 * e).toInt().coerceIn(0, 255)
        RED.alpha = (255 * e).toInt().coerceIn(0, 255)
        HOTP.alpha = (255 * e).toInt().coerceIn(0, 255)
        c.drawPath(haze, HAZE)
        c.drawPath(red, RED)
        c.drawPath(hot, HOTP)
        c.drawPath(core, CORE)
    }

    private companion object {
        val HAZE = fill(Pal.CRIMSON).apply { maskFilter = BlurMaskFilter(9f, BlurMaskFilter.Blur.NORMAL) }
        val RED = fill(Pal.CRIMSON).apply { maskFilter = BlurMaskFilter(1.6f, BlurMaskFilter.Blur.NORMAL) }
        val HOTP = fill(Pal.HOT)
        val CORE = fill(0xFF000000.toInt())
    }
}

/** Sparks: slivers, never dots. Drawn only while there is energy. */
class Embers(n: Int, x: Float, y: Float, rx: Float, ry: Float, seed: Int, up: Boolean = true) {
    private val p = Path()

    init {
        val r = Rng(seed)
        repeat(n) {
            val a = r.f(0f, 6.283f)
            val d = r.f(0.1f, 1f)
            val px = x + rx * d * cos(a)
            val py = y + ry * d * sin(a)
            val l = r.f(1.2f, 5f)
            val b = if (up) -1.57f + r.f(-0.5f, 0.5f) else a + r.f(-0.25f, 0.25f)
            p.taper(listOf(P(px, py), P(px + l * cos(b), py + l * sin(b))), r.f(0.7f, 1.7f), 0f)
        }
    }

    fun draw(c: Canvas, e: Float) { PAINT.alpha = (255 * e).toInt().coerceIn(0, 255); c.drawPath(p, PAINT) }

    private companion object { val PAINT = fill(Pal.HOT) }
}
