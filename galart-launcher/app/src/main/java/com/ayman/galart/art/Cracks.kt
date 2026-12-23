package com.ayman.galart.art

import android.graphics.Path
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/** One vein: where it runs and how wide it is at both ends. */
class Vein(val pts: List<P>, val w0: Float, val w1: Float)

/** Sharp branching veins that start at the core and end at the orbs: the way the energy travels. */
object Cracks {
    /** straight pieces of very different lengths, turning abruptly: stone and steel break like this, water does not */
    fun jag(a: P, b: P, r: Rng, amp: Float): List<P> {
        val d = hypot(b.x - a.x, b.y - a.y)
        val out = arrayListOf(a)
        val nx = -(b.y - a.y) / max(d, 1e-3f)
        val ny = (b.x - a.x) / max(d, 1e-3f)
        var s = 0f
        var side = r.sign()
        while (true) {
            s += r.f(5f, 24f)
            if (s > d - 6) break
            val o = side * r.f(0.15f, 1f) * amp * minOf(1f, s / 16f, (d - s) / 12f)
            out.add(P(lerp(a.x, b.x, s / d) + nx * o, lerp(a.y, b.y, s / d) + ny * o))
            if (r.f() < 0.72f) side = -side
        }
        out.add(b)
        return out
    }

    private fun grow(out: MutableList<Vein>, pts: List<P>, w0: Float, w1: Float, r: Rng, depth: Int, rate: Float) {
        out.add(Vein(pts, w0, w1))
        if (depth == 0) return
        var side = r.sign()
        for (i in 1 until pts.size - 1) {
            if (r.f() > rate) continue
            val a = atan2(pts[i].y - pts[i - 1].y, pts[i].x - pts[i - 1].x) + side * r.f(0.45f, 1.15f)
            side = -side
            val l = r.f(10f, 42f) * (if (depth > 1) 1f else 0.5f)
            val w = lerp(w0, w1, i / (pts.size - 1f)) * 0.7f
            if (w < 0.25f) continue
            val e = P(pts[i].x + l * cos(a), pts[i].y + l * sin(a))
            grow(out, jag(pts[i], e, r, 4f), w, 0f, r, depth - 1, 0.4f)
        }
    }

    fun home(l: Layout): List<Vein> {
        val out = ArrayList<Vein>()
        val r = Rng(20)
        val m = l.w / 2
        fun rim(deg: Float): P { val a = Math.toRadians(deg.toDouble()); return P(m + (l.ringR + 6) * cos(a).toFloat(), l.ringY + (l.ringR + 6) * sin(a).toFloat()) }
        // up and out, to the edges of the screen
        for ((deg, to, w) in listOf(
            Triple(-146f, P(-6f, l.ringY - 150), 1.25f), Triple(-52f, P(l.w * 0.86f, -8f), 1.1f), Triple(-8f, P(l.w + 6, l.ringY + 8), 1.0f),
            Triple(168f, P(-6f, l.ringY + 62), 1.2f), Triple(38f, P(l.w + 6, l.ringY + 196), 1.2f), Triple(128f, P(-6f, l.ringY + 222), 1.25f),
        )) grow(out, jag(rim(deg), to, r, 11f), w, 0.15f, r, 2, 0.42f)
        // the trunk, down the middle, and from it one vein to every orb
        val f = l.favorites
        val stops = listOf(P(m - 5, l.favY(0) - 58), P(m + 4, l.favY(1) - 46), P(m - 2, l.dockTop - 6))
        var from = rim(92f)
        val ws = floatArrayOf(1.9f, 1.5f, 1.1f, 0.6f)
        stops.forEachIndexed { i, s -> grow(out, jag(from, s, r, 7f), ws[i], ws[i + 1], r, 2, 0.5f); from = s }
        f.forEachIndexed { i, o ->
            val s = stops[if (i < 4) 0 else 1]
            val a = atan2(s.y - o.y, s.x - o.x)
            grow(out, jag(P(s.x, s.y), P(o.x + l.orbR * cos(a), o.y + l.orbR * sin(a)), r, 6f), 1.05f, 0.45f, r, 1, 0.34f)
        }
        l.dock.forEach { o ->
            val s = stops[2]
            val a = atan2(s.y - o.y, s.x - o.x)
            grow(out, jag(s, P(o.x + l.orbR * cos(a), o.y + l.orbR * sin(a)), r, 4f), 0.7f, 0.3f, r, 1, 0.15f)
        }
        return out
    }

    fun path(v: List<Vein>, grow: Float = 0f): Path = Path().apply { for (x in v) taper(x.pts, x.w0 + grow, x.w1 + grow * 0.5f) }
}
