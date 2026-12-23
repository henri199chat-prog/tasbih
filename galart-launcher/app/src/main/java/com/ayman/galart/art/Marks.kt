package com.ayman.galart.art

import android.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * The marks burnt into the armor: broad flat red shapes with thorns, never thin lines. Every one is generated here;
 * none is an emblem.
 */
object Marks {
    /** a bar from [a] to [b] that grows [n] thorns on each side, swept towards [b]; razor ends */
    fun thorns(out: Path, a: P, b: P, w: Float, n: Int, r: Rng, lean: Float = 0.25f) {
        val d = hypot(b.x - a.x, b.y - a.y)
        val ux = (b.x - a.x) / d
        val uy = (b.y - a.y) / d
        fun at(t: Float, h: Float) = P(a.x + ux * d * t - uy * h, a.y + uy * d * t + ux * h)
        fun env(t: Float) = sin(PI.toFloat() * t.coerceIn(0f, 1f)).coerceAtLeast(0f).pow(0.55f)
        out.moveTo(a.x, a.y)
        for (side in intArrayOf(1, -1)) {
            val ts = List(n) { (it + 0.5f + r.f(-0.14f, 0.14f)) / n }
            val run = if (side == 1) ts else ts.reversed()
            for (t in run) {
                val big = env(t) * w * r.f(0.55f, 1f)
                val half = 0.34f / n
                val k = w * 0.17f * env(t)
                val p0 = at(t - half * side, k * side)
                val tip = at(t + lean / n, big * side)
                val p1 = at(t + half * side, k * side)
                out.lineTo(p0.x, p0.y)
                val c0 = at(t - half * 0.1f * side + lean / n * 0.4f, k * 1.25f * side)
                out.quadTo(c0.x, c0.y, tip.x, tip.y)
                out.quadTo(c0.x + ux * d * half * 0.25f * side, c0.y + uy * d * half * 0.25f * side, p1.x, p1.y)
            }
            if (side == 1) out.lineTo(b.x, b.y)
        }
        out.close()
    }

    /**
     * A burn: [q] is x, y of a point and of the hollow after it, all the way round. The flanks are hollow, so the points
     * are claws and not a star. [sx] mirrors it, [shake] makes every use of it another one.
     */
    fun burn(out: Path, c: P, q: FloatArray, r: Rng, sx: Float = 1f, k: Float = 1f, shake: Float = 0f, deep: Float = 0.45f) {
        val o = List(q.size / 2) { P(c.x + sx * k * (q[it * 2] + r.f(-shake, shake)), c.y + k * (q[it * 2 + 1] + r.f(-shake, shake))) }
        val mx = o.map { it.x }.average().toFloat(); val my = o.map { it.y }.average().toFloat()
        // the hollows go deep: what is left between them is claws on a thin body
        val p = o.mapIndexed { i, a -> if (i % 2 == 0) a else P(lerp(a.x, mx, deep), lerp(a.y, my, deep * 0.8f)) }
        out.moveTo(p[0].x, p[0].y)
        for (i in p.indices) {
            val a = p[i]; val b = p[(i + 1) % p.size]
            val tip = if (i % 2 == 0) a else b
            val low = if (i % 2 == 0) b else a
            // the bend sits near the hollow and towards the heart of the burn
            val cx = lerp(lerp(low.x, tip.x, 0.3f), mx, 0.05f); val cy = lerp(lerp(low.y, tip.y, 0.42f), my, 0.05f)
            out.quadTo(cx, cy, b.x, b.y)
        }
        out.close()
    }

    private val SHOULDER = floatArrayOf(98f, 2f, 120f, 26f, 121f, -48f, 138f, 14f, 158f, -8f, 156f, 20f, 200f, -14f, 170f, 34f, 206f, 60f, 160f, 50f, 172f, 82f, 146f, 56f, 138f, 92f, 132f, 54f, 92f, 50f, 118f, 38f)
    private val BREAST = floatArrayOf(0f, 20f, 9f, 42f, 62f, 12f, 30f, 50f, 66f, 48f, 26f, 64f, 44f, 90f, 12f, 78f, 1f, 150f, -10f, 80f, -34f, 100f, -24f, 66f, -60f, 58f, -30f, 50f, -70f, 16f, -12f, 42f)

    /** the ring of the clock: a burning band with thorns inside and out, swept the way time goes */
    fun ring(out: Path, cx: Float, cy: Float, rad: Float) {
        val r = Rng(61)
        fun pol(u: Float, q: Float): P { val a = u * 2 * PI.toFloat() - PI.toFloat() / 2; return P(cx + q * cos(a), cy + q * sin(a)) }
        for (outside in booleanArrayOf(true, false)) {
            val s = if (outside) 1f else -1f
            var u = 0f
            val p = ArrayList<P>()
            while (u < 0.985f) {
                val gap = r.f(0.026f, 0.058f)
                val big = r.f() < 0.4f
                val h = (if (big) r.f(8f, 12.5f) else r.f(3.5f, 6f)) * (if (outside) 1f else 0.72f)
                val w0 = 1.7f + 1.4f * Noise.ring(u * 13, 13, if (outside) 3 else 4)
                for (k in 0..4) p.add(pol(u + gap * 0.16f * k, rad + s * (w0 + 0.25f * k * k / 4)))
                // the thorn: a long hollow back, a steep front
                p.add(pol(u + gap * 0.8f, rad + s * (w0 + h * 0.36f)))
                p.add(pol(u + gap * 1.02f, rad + s * (w0 + h)))
                p.add(pol(u + gap * 0.99f, rad + s * (w0 + h * 0.3f)))
                u += gap
            }
            val side = Path().poly(p + pol(1f, rad + s * 2f) + List(61) { pol(1 - it / 60f, rad) })
            out.addPath(side)
        }
    }

    /** the marks of Home, the light in the armor */
    fun home(l: Layout): Path = Path().apply {
        val r = Rng(77)
        val m = l.w / 2
        val y = l.shoulderY
        burn(this, P(m, y), SHOULDER, r, -1f, 1f, 2f)
        burn(this, P(m, y - 2), SHOULDER, r, 1f, 1f, 4f)
        burn(this, P(m, y), BREAST, r)
        // the spine
        thorns(this, P(m - 1, l.favY(0) - 26), P(m + 2, l.dockTop - 26), 15f, 7, r, 0.5f)
        // the loins
        thorns(this, P(m - 26, l.dockTop - 24), P(18f, l.dockTop - 44), 10f, 4, r, 0.6f)
        thorns(this, P(m + 26, l.dockTop - 24), P(l.w - 16, l.dockTop - 40), 10f, 4, r, 0.6f)
    }

    /** one band of thorns behind the dock's orbs */
    fun dock(l: Layout): Path = Path().apply {
        val y = l.dock[0].y
        thorns(this, P(20f, y + 2), P(l.w - 20, y - 2), 21f, 9, Rng(5), 0f)
    }
}
