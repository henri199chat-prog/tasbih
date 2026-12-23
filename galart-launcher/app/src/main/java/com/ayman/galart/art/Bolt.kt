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
class Bolt(a: P, b: P, seed: Int, private val w: Float = 4.2f) {
    private val core = Path()
    private val hot = Path()
    private val red = Path()
    private val haze = Path()

    init {
        val r = Rng(seed)
        val main = broken(a, b, r)
        val rough = shiver(main, r, 1.3f)
        black(rough, w, r)
        // thinner ones break away: these are red only, too thin to be black inside
        repeat(3) {
            val i = r.i((main.size - 1))
            val ang = atan2(b.y - a.y, b.x - a.x) + r.sign() * r.f(0.35f, 0.9f)
            val l = hypot(b.x - a.x, b.y - a.y) * r.f(0.22f, 0.42f)
            val q = shiver(broken(main[i], P(main[i].x + l * cos(ang), main[i].y + l * sin(ang)), r), r, 1.2f)
            hot.blade(q, 1.3f); haze.blade(q, 6f, tip = 2f)
        }
    }

    /** it trembles all along its way */
    private fun shiver(p: List<P>, r: Rng, by: Float): List<P> {
        val out = arrayListOf(p[0])
        for (i in 1 until p.size) {
            val a = p[i - 1]; val b = p[i]
            val n = (hypot(b.x - a.x, b.y - a.y) / 5.2f).toInt().coerceAtLeast(1)
            for (k in 1..n) { val t = k / n.toFloat(); out.add(if (i == p.size - 1 && k == n) b else P(lerp(a.x, b.x, t) + r.f(-by, by), lerp(a.y, b.y, t) + r.f(-by, by))) }
        }
        return out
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

    /** the black heart: thick and thin like ink, everywhere held in a red line */
    private fun black(p: List<P>, w: Float, r: Rng) {
        val n = p.size
        val k = FloatArray(n) { val t = it / (n - 1f); w * (if (t < 0.2f) 0.3f + 3.5f * t else 1f) * (1 - smooth(0.55f, 1f, t) * 0.95f) * r.f(0.62f, 1.3f) }
        core.addPath(ink(p, k, 0f)); hot.addPath(ink(p, k, 2f)); red.addPath(ink(p, k, 4.6f)); haze.addPath(ink(p, k, 13f))
    }

    private fun ink(p: List<P>, k: FloatArray, more: Float): Path {
        val l = ArrayList<P>(); val r = ArrayList<P>()
        for (i in p.indices) {
            val a = p[maxOf(0, i - 1)]; val b = p[minOf(p.size - 1, i + 1)]
            val d = hypot(b.x - a.x, b.y - a.y).coerceAtLeast(1e-3f)
            val h = (k[i] + more * (if (i == p.size - 1) 0.3f else 1f)) / 2
            l.add(P(p[i].x - (b.y - a.y) / d * h, p[i].y + (b.x - a.x) / d * h)); r.add(P(p[i].x + (b.y - a.y) / d * h, p[i].y - (b.x - a.x) / d * h))
        }
        r.reverse()
        return Path().poly(l + r)
    }

    /** its shape alone, to be baked: the heart in [heart], the line that holds it in [edge] */
    fun stamp(c: Canvas, heart: android.graphics.Paint, edge: android.graphics.Paint) { c.drawPath(hot, edge); c.drawPath(core, heart) }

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
