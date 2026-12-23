package com.ayman.galart.art

import android.graphics.Canvas
import android.graphics.Path
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * What the drawer is made of: a torn black wing that opens upwards. Few sharp fingers, the skin between them hanging in
 * bows, ragged and worn through, pieces of it gone with the wind. [back] = the second wing behind the first; [bare] = as it lies on
 * Home: lower, without bones or holes.
 */
class Cloak(private val w: Float, private val h: Float, private val back: Boolean = false, private val bare: Boolean = false) {
    private val body = Path().apply { fillType = Path.FillType.EVEN_ODD }
    private val bones = Path()
    private val boneLight = Path()
    private val shards = Path()
    /** the lit hem */
    val rim = Path()
    val shardRim = Path()

    init {
        val r = Rng(if (back) 23 else 5)
        val f = if (back) floatArrayOf(-0.16f, -30f, 0.13f, -96f, 0.40f, -40f, 0.66f, -112f, 0.90f, -52f, 1.16f, -90f)
        else if (bare) floatArrayOf(-0.10f, -46f, 0.115f, -84f, 0.36f, -30f, 0.63f, -42f, 0.885f, -96f, 1.13f, -40f)
        else floatArrayOf(-0.12f, -20f, 0.055f, -78f, 0.29f, -22f, 0.545f, -104f, 0.80f, -30f, 0.955f, -74f, 1.14f, -10f)
        val tips = List(f.size / 2) { P(f[it * 2] * w, f[it * 2 + 1]) }
        val top = ArrayList<P>()
        for (i in 0 until tips.size - 1) web(top, tips[i], tips[i + 1], r)
        body.poly(top + listOf(P(w + 90, h + 90), P(-90f, h + 90)))
        if (!bare) run {
        // the wrist all fingers come from lies low on the right, off the screen
        val wrist = P(w * 0.62f, h * 0.92f)
        for (t in tips) {
            val k = P(lerp(t.x, wrist.x, 0.13f) + (t.x - wrist.x) * 0.05f, lerp(t.y, wrist.y, 0.13f))
            val e = P(lerp(t.x, wrist.x, 0.27f), lerp(t.y, wrist.y, 0.27f))
            val way = List(9) { q -> val s = q / 8f; val u = 1 - s; P(u * u * t.x + 2 * u * s * k.x + s * s * e.x, u * u * t.y + 2 * u * s * k.y + s * s * e.y) }
            bones.blade(way, 6.5f, 0.22f, 0.6f)
            boneLight.blade(way.map { P(it.x - 2.4f, it.y) }, 1.7f, 0.2f)
        }
        }
    }

    private fun web(out: ArrayList<P>, a: P, b: P, r: Rng) {
        val d = hypot(b.x - a.x, b.y - a.y)
        val sag = d * 0.44f
        val n = (d / 5.5f).toInt()
        var last = a
        out.add(a)
        for (i in 1..n) {
            val t = i / n.toFloat()
            // steep at the fingers, round between them
            val q = 1 - Math.pow(kotlin.math.abs(2.0 * t - 1), 2.6).toFloat()
            var px = lerp(a.x, b.x, t)
            var py = lerp(a.y, b.y, t) + sag * q
            if (i < n) {
                // torn: threads that stand, notches that run in
                val e = 4 * t * (1 - t)
                px += r.f(-2.4f, 2.4f)
                py += when { i % 4 == 0 -> -r.f(4f, 17f) * e; i % 4 == 2 -> r.f(2f, 11f) * e; else -> r.f(-2f, 2f) }
            }
            val p = P(px, py)
            out.add(p)
            val s = 0.55f + 1.25f * (1 - q) + (if (py < last.y) 0.45f else 0f)
            rim.taper(listOf(last, p), s, s * 0.8f)
            last = p
        }
        if (back) return
        // worn through under the hem
        if (!bare) repeat(3) {
            val t = r.f(0.18f, 0.86f)
            val q = 1 - Math.pow(kotlin.math.abs(2.0 * t - 1), 2.6).toFloat()
            hole(P(lerp(a.x, b.x, t), lerp(a.y, b.y, t) + sag * q + r.f(15f, 34f)), r.f(2.2f, 6.2f), r)
        }
        repeat(9) {
            val c = if (r.f() < 0.65f) (if (a.y < b.y) a else b) else P(lerp(a.x, b.x, r.f()), (a.y + b.y) / 2 + sag * 0.5f)
            val up = r.f(4f, 84f)
            val s = lerp(5.4f, 1.1f, up / 84f) * r.f(0.6f, 1.25f)
            val cx = c.x + up * r.f(-0.35f, 0.8f); val cy = c.y - up * 0.5f + r.f(-6f, 12f); val an = r.f(0f, 6.28f)
            val p = List(5) { k -> val g = an + k * 1.256f; val m = s * r.f(0.35f, 1.5f); P(cx + m * cos(g), cy + m * 0.75f * sin(g)) }
            shards.poly(p)
            shardRim.taper(listOf(p[0], p[1]), 1f, 0f); shardRim.taper(listOf(p[1], p[2]), 0.8f, 0f)
        }
    }

    private fun hole(c: P, s: Float, r: Rng) {
        val q = List(9) { k -> val a = k * 0.698f; val m = s * r.f(0.55f, 1.6f); P(c.x + m * 0.75f * cos(a), c.y + m * 1.35f * sin(a)) }
        body.poly(q)
        for (i in q.indices) rim.taper(listOf(q[i], q[(i + 1) % q.size]), 0.9f, 0.9f)
    }

    /** the cloth alone, without its lit hem */
    fun cloth(c: Canvas) {
        if (back) { c.drawPath(body, BACK); return }
        c.drawPath(shards, BLACK); c.drawPath(body, BLACK)
    }

    fun hem(c: Canvas) { EDGE.alpha = 255; c.drawPath(rim, EDGE); c.drawPath(shardRim, EDGE) }

    fun draw(c: Canvas, e: Float) {
        if (back) { c.drawPath(body, BACK); return }
        c.drawPath(shards, BLACK)
        c.drawPath(body, BLACK)
        c.drawPath(bones, BONE)
        c.drawPath(boneLight, COLD)
        EDGE.alpha = (255 * (0.2f + 0.8f * e)).toInt().coerceAtMost(255)
        c.drawPath(rim, EDGE)
        c.drawPath(shardRim, EDGE)
    }

    companion object {
        const val INK = 0xFF060607.toInt()
        private val BLACK = fill(INK)
        private val BACK = fill(Pal.mix(0xFF000000.toInt(), Pal.DARK_RED, 0.18f))
        private val BONE = fill(Pal.mix(Pal.BG, Pal.PLATE, 0.7f))
        private val COLD = fill(Pal.alpha(Pal.EDGE, 0.55f))
        private val EDGE = fill(Pal.CRIMSON)
    }
}
