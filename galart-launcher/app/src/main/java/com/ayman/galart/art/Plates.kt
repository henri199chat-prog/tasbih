package com.ayman.galart.art

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Forged plates: flat tones, one chiselled facet, a thin cold light on the edges that face the upper left, a dark one
 * on those that do not, scratches in one hand's direction, chips on the long edges. No gradients.
 */
object Plates {
    private const val LX = -0.55f
    private const val LY = -0.835f

    /** [poly] clockwise on screen, in dp; [tone] 0 = background black, 1 = full plate colour, above = nearer the light */
    fun plate(c: Canvas, poly: List<P>, tone: Float, seed: Int, light: Float = 1f, engrave: Boolean = true, bulge: Float = 0.05f) {
        val r = Rng(seed)
        val pts = swell(poly, r, bulge)
        val path = Path().poly(pts)
        // it lies on what is under it
        val sh = fill(0xF0000000.toInt()).apply { maskFilter = BlurMaskFilter(7f, BlurMaskFilter.Blur.NORMAL) }
        c.saved { translate(2.5f, 4f); drawPath(path, sh) }
        val base = if (tone <= 1f) Pal.mix(Pal.BG, Pal.PLATE, tone) else Pal.mix(Pal.PLATE, Pal.EDGE, tone - 1f)
        c.drawPath(path, fill(base))
        var x0 = 1e9f; var y0 = 1e9f; var x1 = -1e9f; var y1 = -1e9f
        for (p in pts) { x0 = minOf(x0, p.x); x1 = max(x1, p.x); y0 = minOf(y0, p.y); y1 = max(y1, p.y) }
        val w = x1 - x0
        val h = y1 - y0
        c.saved {
            clipPath(path)
            // the chiselled facet: the side away from the light is one flat step darker
            val k = r.f(0.35f, 0.62f)
            val facet = Path().poly(listOf(P(x0 + w * k, y1 + 2), P(x0 + w * (k + r.f(0.1f, 0.3f)), y0 + h * r.f(0.3f, 0.55f)), P(x1 + 2, y0 + h * r.f(0.05f, 0.4f)), P(x1 + 2, y1 + 2)))
            drawPath(facet, fill(Pal.mix(base, Pal.BG, 0.42f)))
            // hammered patches, barely there
            repeat(3) {
                val px = r.f(x0, x1); val py = r.f(y0, y1); val s = r.f(8f, 26f)
                drawPath(Path().poly(listOf(P(px, py), P(px + s, py - s * 0.4f), P(px + s * 1.3f, py + s * 0.5f), P(px + s * 0.3f, py + s * 0.7f))), fill(Pal.alpha(if (r.f() < 0.5f) Pal.EDGE else 0xFF000000.toInt(), 0.05f)))
            }
            // scratches, all from the same hand
            val n = (w * h / 900f).toInt().coerceIn(2, 12)
            repeat(n) {
                val px = r.f(x0, x1); val py = r.f(y0, y1); val l = r.f(5f, 34f); val a = -0.62f + r.f(-0.16f, 0.16f)
                val q = Path().taper(listOf(P(px, py), P(px + l * cos(a), py + l * sin(a))), r.f(0.25f, 0.7f), 0f)
                drawPath(q, fill(Pal.alpha(Pal.EDGE, r.f(0.1f, 0.34f))))
            }
        }
        edges(c, pts, path, base, light)
        if (engrave && w > 60 && h > 30) c.saved {
            // a line engraved along part of one edge, as a smith would leave it
            clipPath(path)
            val i = (poly.indices).maxBy { j -> val b = poly[(j + 1) % poly.size]; hypot(b.x - poly[j].x, b.y - poly[j].y) * (0.7f + 0.3f * r.f()) }
            val a = poly[i]; val b = poly[(i + 1) % poly.size]
            val d = hypot(b.x - a.x, b.y - a.y)
            val nx = -(b.y - a.y) / d * 6f; val ny = (b.x - a.x) / d * 6f
            val s = r.f(0.12f, 0.3f); val e = r.f(0.55f, 0.85f)
            val p0 = P(lerp(a.x, b.x, s) + nx, lerp(a.y, b.y, s) + ny); val p1 = P(lerp(a.x, b.x, e) + nx, lerp(a.y, b.y, e) + ny)
            drawPath(Path().taper(listOf(p0, p1), 1.1f, 0.3f), fill(0xD0000000.toInt()))
            drawPath(Path().taper(listOf(P(p0.x + 0.7f, p0.y + 0.9f), P(p1.x + 0.7f, p1.y + 0.9f)), 0.5f, 0f), fill(Pal.alpha(Pal.EDGE, 0.4f)))
        }
    }

    /** the border of every plate, as it is drawn in ink: a slate band, lighter towards the light, a black line inside */
    private fun edges(c: Canvas, pts: List<P>, path: Path, base: Int, light: Float, band: Float = 3.6f) {
        c.saved {
            clipPath(path)
            drawPath(path, line(0xFF000000.toInt(), band * 2 + 2.6f).apply { strokeJoin = android.graphics.Paint.Join.MITER })
            for (lit in booleanArrayOf(false, true)) for (i in pts.indices) {
                val a = pts[i]
                val b = pts[(i + 1) % pts.size]
                val dx = b.x - a.x
                val dy = b.y - a.y
                val d = hypot(dx, dy)
                if (d < 0.3f) continue
                // clockwise on screen: outside is to the left of the way we walk
                val k = (dy / d) * LX + (-dx / d) * LY
                if ((k > 0.1f) != lit) continue
                val tone = if (lit) lerp(0.34f, 0.80f, k) else 0.17f
                drawLine(a.x, a.y, b.x, b.y, line(Pal.mix(Pal.PLATE, Pal.EDGE, tone * light), band * 2).apply { strokeCap = android.graphics.Paint.Cap.ROUND })
            }
            // the ink around it
            drawPath(path, line(0xFF000000.toInt(), 1.5f))
        }
    }

    /** the same corners, with edges that swell a little: grown, not cut from sheet */
    private fun swell(p: List<P>, r: Rng, by: Float): List<P> {
        val out = ArrayList<P>()
        for (i in p.indices) {
            val a = p[i]
            val b = p[(i + 1) % p.size]
            val d = hypot(b.x - a.x, b.y - a.y)
            out.add(a)
            if (d < 16) continue
            val h = d * by * r.f(0.3f, 1f)
            // outwards
            val nx = (b.y - a.y) / d * h
            val ny = -(b.x - a.x) / d * h
            for (k in 1..5) { val t = k / 6f; val q = 4 * t * (1 - t); out.add(P(lerp(a.x, b.x, t) + nx * q, lerp(a.y, b.y, t) + ny * q)) }
        }
        return out
    }

    private fun polar(cx: Float, cy: Float, r: Float, deg: Float): P {
        val a = (deg * PI / 180).toFloat()
        return P(cx + r * cos(a), cy + r * sin(a))
    }

    /** Everything behind the clock: wings before an open sky. What is drawn here is where the sky is NOT. */
    fun wings(c: Canvas, l: Layout) {
        for (s in intArrayOf(-1, 1)) {
            val r = Rng(210 + s)
            val m = l.w / 2
            fun at(x: Float, y: Float) = P(m + s * x, l.ringY + y)
            val claw = at(118f, -150f)
            val ends = listOf(at(240f, -150f), at(236f, -66f), at(196f, 34f), at(104f, 66f))
            val web = ArrayList<P>()
            web.add(at(40f, -60f)); web.add(at(96f, -118f)); web.add(claw)
            web.add(ends[0])
            // the skin hangs in torn bows from finger to finger
            for (i in 0 until ends.size - 1) tear(web, ends[i], ends[i + 1], claw, r)
            web.add(at(40f, 60f))
            val p = Path().apply { fillType = Path.FillType.EVEN_ODD; poly(web) }
            repeat(5) {
                val e = ends[1 + r.i(2)]
                val t = r.f(0.55f, 0.86f)
                val x = lerp(claw.x, e.x, t) + r.f(-16f, 16f); val y = lerp(claw.y, e.y, t) + r.f(-20f, 20f); val q = r.f(2.5f, 7.5f)
                p.poly(List(8) { k -> val a = k * 0.785f; P(x + q * r.f(0.6f, 1.7f) * cos(a), y + q * r.f(0.5f, 1.5f) * sin(a)) })
            }
            c.drawPath(p, fill(0xFF070709.toInt()))
            for (e in ends) {
                c.drawPath(Path().taper(listOf(claw, P(lerp(claw.x, e.x, 0.5f) + s * 7, lerp(claw.y, e.y, 0.5f) - 5), e), 5.5f, 1f), fill(0xFF000000.toInt()))
                c.drawPath(Path().taper(listOf(P(claw.x - 1, claw.y - 1), P(lerp(claw.x, e.x, 0.5f) + s * 7 - 1.4f, lerp(claw.y, e.y, 0.5f) - 6.4f), P(e.x - 1, e.y - 1)), 1.6f, 0.3f), fill(Pal.mix(Pal.BG, Pal.EDGE, 0.5f)))
            }
            c.drawPath(Path().taper(listOf(at(44f, -58f), at(92f, -120f), claw, at(126f, -172f)), 9f, 0f), fill(Pal.mix(Pal.BG, Pal.EDGE, 0.24f)))
        }
        // pieces of them in the air
        val r = Rng(8)
        repeat(26) {
            val x = r.f(0f, l.w); val y = r.f(18f, l.shoulderY); val q = r.f(1f, 4.2f); val a = r.f(0f, 6f)
            c.drawPath(Path().poly(List(4) { k -> P(x + q * r.f(0.5f, 1.6f) * cos(a + k * 1.57f), y + q * r.f(0.4f, 1.1f) * sin(a + k * 1.57f)) }), fill(0xFF050506.toInt()))
        }
    }

    /** a torn bow from [a] to [b], hollowed towards [k] */
    private fun tear(out: ArrayList<P>, a: P, b: P, k: P, r: Rng) {
        val n = 16
        for (i in 1 until n) {
            val t = i / n.toFloat()
            val q = 4 * t * (1 - t) * 0.36f
            val x = lerp(lerp(a.x, b.x, t), k.x, q); val y = lerp(lerp(a.y, b.y, t), k.y, q)
            val s = if (i % 2 == 0) r.f(-13f, -2f) else r.f(0f, 6f)
            val d = hypot(x - k.x, y - k.y)
            out.add(P(x + (x - k.x) / d * s + r.f(-2.5f, 2.5f), y + (y - k.y) / d * s + r.f(-2f, 2f)))
        }
        out.add(b)
    }

    /** a ribbed horn along [way], [w] wide at its root */
    private fun horn(c: Canvas, way: List<P>, w: Float, seed: Int) {
        val n = 90
        // through all the points, smoothly
        fun at(t: Float): P {
            val q = t * (way.size - 1); val i = q.toInt().coerceAtMost(way.size - 2); val u = q - i
            val a = way[maxOf(0, i - 1)]; val b = way[i]; val d = way[i + 1]; val e = way[minOf(way.size - 1, i + 2)]
            fun f(a: Float, b: Float, d: Float, e: Float) = 0.5f * (2 * b + (d - a) * u + (2 * a - 5 * b + 4 * d - e) * u * u + (3 * b - a - 3 * d + e) * u * u * u)
            return P(f(a.x, b.x, d.x, e.x), f(a.y, b.y, d.y, e.y))
        }
        val mid = List(n + 1) { at(it / n.toFloat()) }
        fun side(i: Int, s: Float, k: Float = 1f): P {
            val a = mid[maxOf(0, i - 1)]; val b = mid[minOf(n, i + 1)]; val d = max(1e-3f, hypot(b.x - a.x, b.y - a.y))
            val t = i / n.toFloat()
            val h = w / 2 * (1 - t * t * 0.55f - t * 0.45f) * s * k
            return P(mid[i].x - (b.y - a.y) / d * h, mid[i].y + (b.x - a.x) / d * h)
        }
        val out = Path().poly(List(n + 1) { side(it, 1f) } + List(n + 1) { side(n - it, -1f) })
        c.saved { translate(3f, 5f); drawPath(out, fill(0xE0000000.toInt()).apply { maskFilter = BlurMaskFilter(7f, BlurMaskFilter.Blur.NORMAL) }) }
        c.drawPath(out, fill(0xFF000000.toInt()))
        val r = Rng(seed)
        var i = 0
        while (i < n - 2) {
            val t = i / n.toFloat()
            val step = (lerp(6.4f, 3.2f, t) * r.f(0.8f, 1.2f)).toInt().coerceAtLeast(2)
            val j = minOf(n, i + step)
            // each rib overlaps the next: its near lip is light, the rest one flat step darker
            val ax = mid[j].x - mid[i].x; val ay = mid[j].y - mid[i].y; val ad = max(1e-3f, hypot(ax, ay))
            for (s in floatArrayOf(1f, -1f)) {
                val nx = -ay / ad * s; val ny = ax / ad * s
                val k = max(0f, nx * LX + ny * LY)
                val body = Path().poly(listOf(side(i, s, 0.93f), P(mid[i].x, mid[i].y), P(mid[j].x - ax * 0.12f, mid[j].y - ay * 0.12f), side(maxOf(i, j - 1), s, 1.0f)))
                c.drawPath(body, fill(Pal.mix(Pal.PLATE, Pal.EDGE, 0.10f + 0.42f * k)))
                val a0 = side(i, s, 0.95f); val a1 = side(maxOf(i, j - 1), s, 1f)
                c.drawPath(Path().taper(listOf(a1, P(lerp(a1.x, mid[j].x, 0.5f) - ax * 0.25f, lerp(a1.y, mid[j].y, 0.5f) - ay * 0.25f), P(mid[j].x - ax * 0.2f, mid[j].y - ay * 0.2f)), 1.5f * (1 - t * 0.6f), 0.3f), fill(Pal.mix(Pal.PLATE, Pal.EDGE, 0.3f + 0.7f * k)))
                c.drawPath(Path().taper(listOf(a0, a1), 1.1f, 1.1f), fill(Pal.mix(Pal.PLATE, Pal.EDGE, 0.12f + 0.75f * k)))
            }
            i = j
        }
    }

    /** the whole suit behind Home; the sky and the wings are already there */
    fun armor(c: Canvas, l: Layout) {
        val w = l.w
        val m = w / 2
        val y = l.shoulderY
        // the lower bands: each upper one lies over the next
        val rows = listOf(l.dockTop - 62, l.favY(1) - 56, l.favY(0) - 50)
        rows.forEachIndexed { j, t ->
            val a = Rng(300 + j).f(-5f, 5f)
            val tone = lerp(0.72f, 0.92f, j / 2f)
            plate(c, listOf(P(-16f, t + 2), P(m * 0.5f, t + 14 + a), P(m - 16, t + 34), P(m - 3, t + 52), P(m - 9, t + 136), P(m - 40, t + 122), P(m * 0.42f, t + 112 + a), P(-16f, t + 104)), tone, 40 + j, engrave = false)
            plate(c, listOf(P(m + 5, t + 48), P(m + 20, t + 30), P(w - m * 0.5f, t + 12 - a), P(w + 16, t - 2), P(w + 16, t + 100), P(w - m * 0.4f, t + 114 - a), P(m + 42, t + 124), P(m + 11, t + 138)), tone * 0.96f, 60 + j, engrave = false)
        }
        // shoulders in two layers, and the breast between them
        for (s in intArrayOf(-1, 1)) {
            fun q(x: Float, yy: Float) = P(m + s * x, y + yy)
            fun turn(p: List<P>) = if (s < 0) p.reversed() else p
            val o = if (s < 0) 0f else 5f
            // three layers: the arm, the lower guard, the guard with its spike
            plate(c, turn(listOf(q(74f, 60f), q(100f, 40f), q(212f, 40f), q(212f, 156f), q(176f, 146f + o), q(150f, 162f), q(112f, 138f), q(84f, 128f))), 0.72f, 700 + s, engrave = false, bulge = 0.03f)
            plate(c, turn(listOf(q(66f, 34f), q(100f, 4f), q(212f, 4f), q(212f, 112f), q(186f, 128f + o), q(158f, 116f), q(134f, 136f), q(104f, 108f), q(76f, 96f))), 0.86f, 705 + s, engrave = false, bulge = 0.03f)
            plate(c, turn(listOf(q(60f, 20f), q(76f, -8f), q(104f, -22f), q(121f, -74f - o), q(142f, -30f), q(212f, -52f), q(212f, 78f), q(184f, 100f + o), q(162f, 88f), q(142f, 108f), q(112f, 82f), q(72f, 62f))), 1.0f, 710 + s, engrave = false, bulge = 0.03f)
            // the breast is two plates with a seam
            plate(c, turn(listOf(q(1.5f, -6f), q(30f, -26f), q(58f, -20f), q(80f, 14f), q(76f, 52f), q(50f, 84f), q(40f, 112f), q(1.5f, 152f))), 1.0f, 720 + s, engrave = false, bulge = 0.035f)
        }
        val hy = l.ringY
        horn(c, listOf(P(m - 52, hy - 88), P(m - 92, hy - 126), P(m - 142, hy - 122), P(m - 168, hy - 74), P(m - 158, hy - 20), P(m - 124, hy + 6)), 46f, 31)
        horn(c, listOf(P(m + 52, hy - 88), P(m + 92, hy - 126), P(m + 142, hy - 122), P(m + 168, hy - 74), P(m + 158, hy - 20), P(m + 124, hy + 6)), 46f, 37)
        well(c, l)
    }

    /** the core the ring is cut into: a black well with a stepped lip */
    private fun well(c: Canvas, l: Layout) {
        val x = l.w / 2
        val y = l.ringY
        val lip = Path().poly(List(27) { polar(x, y, l.ringR + 18 + (if (it % 3 == 0) 3.4f else 0f), it * 360f / 27) })
        c.saved { translate(1.5f, 2.5f); drawPath(lip, fill(0xFF000000.toInt()).apply { maskFilter = BlurMaskFilter(8f, BlurMaskFilter.Blur.NORMAL) }) }
        c.drawPath(lip, fill(Pal.mix(Pal.BG, Pal.PLATE, 0.75f)))
        edges(c, List(27) { polar(x, y, l.ringR + 18 + (if (it % 3 == 0) 3.4f else 0f), it * 360f / 27) }, lip, Pal.PLATE, 1f)
        c.drawCircle(x, y, l.ringR + 14f, fill(0xFF000000.toInt()))
        c.drawCircle(x, y, l.ringR - 12f, fill(Pal.mix(Pal.BG, Pal.PLATE, 0.22f)))
    }

    /** the wide plate the dock lies on */
    fun dock(c: Canvas, l: Layout) {
        val t = l.dockTop
        val b = l.dockBottom
        val w = l.w
        plate(c, listOf(P(10f, t + 20), P(28f, t + 2), P(w * 0.62f, t + 2), P(w * 0.655f, t + 11), P(w - 40, t + 11), P(w - 10, t + 34), P(w - 10, b - 14), P(w - 24, b), P(w * 0.4f, b), P(w * 0.365f, b - 8), P(34f, b - 8), P(10f, b - 28)), 1.0f, 777, light = 1.1f, engrave = false, bulge = 0.012f)
    }

    /** a small dark plate, so a word never lies on scratches or light */
    fun name(c: Canvas, x: Float, y: Float, w: Float, h: Float) {
        val p = Path().poly(listOf(P(x + 5, y), P(x + w, y), P(x + w, y + h - 5), P(x + w - 5, y + h), P(x, y + h), P(x, y + 5)))
        c.drawPath(p, fill(Pal.alpha(Pal.BG, 0.72f)))
    }
}
