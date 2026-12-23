package com.ayman.galart.art

import android.graphics.Canvas
import android.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * The torn cloak the drawer is made of. Cloth in a wind that blows to the right: a long swinging hem, torn into few
 * big strips that curl over and many short threads, burnt pieces letting go of the tips. [back] = the layer behind it.
 */
class Cloak(private val w: Float, private val h: Float, seed: Int = 5, private val back: Boolean = false) {
    private val body = Path().apply { fillType = Path.FillType.WINDING }
    private val folds = Path()
    private val foldLight = Path()
    private val shards = Path()
    /** where light catches the hem: the windward side of the strips, not all the way round */
    val rim = Path()
    val shardRim = Path()

    private val lift = if (back) 20f else 0f

    private fun hem(x: Float): Float = 14f - lift + 15f * sin(x * 0.0125f + (if (back) 3.4f else 0.5f)) + 8f * sin(x * 0.041f + 2)

    init {
        val r = Rng(seed)
        val top = ArrayList<P>()
        var x = -50f
        top.add(P(x, hem(x)))
        var rest = 0
        while (x < w + 40) {
            val big = rest <= 0 && r.f() < 0.75f
            rest = if (big) 1 + r.i(2) else rest - 1
            val tw = if (big) r.f(34f, 62f) else r.f(14f, 30f)
            val th = if (big) r.f(40f, 88f) else r.f(12f, 34f)
            val lean = th * r.f(0.2f, 0.5f)
            val a = P(x, hem(x))
            val b = P(x + tw, hem(x + tw) + r.f(0f, 7f))
            val tip = P(x + tw * 0.4f + lean, a.y - th)
            // the windward side bellies out, the lee side is hollow: a strip that curls over
            strip(top, a, P(x + tw * 0.02f + lean * 0.12f, a.y - th * 0.72f), tip, if (big) 9 else 3, r, if (big) 1.5f else 0.6f, true)
            strip(top, tip, P(x + tw * 0.72f + lean * 0.22f, a.y - th * 0.34f), b, if (big) 10 else 3, r, if (big) 2.6f else 0.8f, false)
            if (big) {
                fold(a, b, r)
                if (!back) pieces(tip, r)
            }
            x += tw
        }
        body.poly(top + listOf(P(w + 90, h + 90), P(-90f, h + 90)))
    }

    private fun strip(out: ArrayList<P>, a: P, k: P, b: P, n: Int, r: Rng, rough: Float, windward: Boolean) {
        var last = a
        for (i in 1..n) {
            val t = i / n.toFloat()
            val u = 1 - t
            var px = u * u * a.x + 2 * u * t * k.x + t * t * b.x
            var py = u * u * a.y + 2 * u * t * k.y + t * t * b.y
            if (i < n) { px += r.f(-rough, rough); py += r.f(-rough, rough) }
            // a nick: the cloth gives, a thread stays
            if (i in 2 until n && r.f() < 0.4f && n > 5) {
                val dir = if (windward) 1f else -1f
                out.add(P(px + dir * r.f(3f, 9f), py + r.f(4f, 11f)))
                out.add(P(px - dir * r.f(0f, 2f), py + r.f(0f, 3f)))
            }
            val p = P(px, py)
            out.add(p)
            val high = if (windward) t else 1 - t
            if (high > 0.12f) rim.taper(listOf(last, p), (if (windward) 1.7f else 0.8f) * high, (if (windward) 1.7f else 0.8f) * max(0f, high - 0.12f))
            last = p
        }
    }

    /** folds hang from where it is torn, long and slightly bent */
    private fun fold(a: P, b: P, r: Rng) {
        val l = r.f(260f, 560f)
        val s = r.f(-34f, -12f)
        val x0 = a.x + 2
        folds.poly(listOf(P(x0, a.y + 26), P(lerp(a.x, b.x, 0.62f), a.y + 58), P(lerp(a.x, b.x, 0.5f) + s * 0.4f, a.y + l * 0.5f), P(x0 + s, a.y + l), P(x0 + s * 0.35f - 4, a.y + l * 0.45f)))
        foldLight.blade(listOf(P(x0, a.y + 24), P(x0 + s * 0.12f - 3, a.y + l * 0.25f), P(x0 + s * 0.35f - 4, a.y + l * 0.45f), P(x0 + s, a.y + l)), 0.9f)
    }

    /** what has let go drifts up the wind, smaller the farther it is */
    private fun pieces(tip: P, r: Rng) {
        repeat(6 + r.i(4)) {
            val up = r.f(5f, 100f)
            val s = lerp(6.2f, 1.1f, up / 100f) * r.f(0.6f, 1.25f)
            val cx = tip.x + up * r.f(0.55f, 0.95f)
            val cy = tip.y - up * 0.62f + r.f(-7f, 9f)
            val a = r.f(0f, 6.28f)
            val q = List(4) { k -> val an = a + k * (PI / 2).toFloat() + r.f(-0.4f, 0.4f); P(cx + s * r.f(0.5f, 1.7f) * cos(an), cy + s * r.f(0.35f, 1f) * sin(an)) }
            shards.poly(q)
            shardRim.taper(listOf(q[0], q[1]), 1f, 0f)
        }
    }

    fun draw(c: Canvas, e: Float) {
        if (back) { c.drawPath(body, BACK); return }
        c.drawPath(shards, BLACK)
        c.drawPath(body, BLACK)
        c.drawPath(folds, FOLD)
        c.drawPath(foldLight, COLD)
        EDGE.alpha = (255 * (0.2f + 0.8f * e)).toInt().coerceAtMost(255)
        c.drawPath(rim, EDGE)
        c.drawPath(shardRim, EDGE)
    }

    private companion object {
        val BLACK = fill(0xFF040405.toInt())
        val BACK = fill(Pal.mix(0xFF000000.toInt(), Pal.DARK_RED, 0.13f))
        val FOLD = fill(Pal.mix(Pal.BG, Pal.PLATE, 0.42f))
        val COLD = fill(Pal.alpha(Pal.EDGE, 0.34f))
        val EDGE = fill(Pal.CRIMSON)
    }
}
