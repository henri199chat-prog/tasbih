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

    /** battle damage: small sharp notches on the long edges */
    private fun chip(poly: List<P>, r: Rng): List<P> {
        val out = ArrayList<P>()
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[(i + 1) % poly.size]
            out.add(a)
            val dx = b.x - a.x
            val dy = b.y - a.y
            val d = hypot(dx, dy)
            if (d < 46 || r.f() < 0.35f) continue
            val t = r.f(0.18f, 0.8f)
            val w = r.f(2.5f, 7f) / d
            val depth = r.f(1.2f, 3.4f)
            // inwards = to the right of the way we walk (polygons are clockwise on screen)
            val nx = -dy / d
            val ny = dx / d
            out.add(P(a.x + dx * t, a.y + dy * t))
            out.add(P(a.x + dx * (t + w * 0.35f) + nx * depth, a.y + dy * (t + w * 0.35f) + ny * depth))
            out.add(P(a.x + dx * (t + w), a.y + dy * (t + w)))
        }
        return out
    }

    /** [poly] clockwise on screen, in dp; [tone] 0 = background black, 1 = full plate colour, above = nearer the light */
    fun plate(c: Canvas, poly: List<P>, tone: Float, seed: Int, light: Float = 1f, engrave: Boolean = true) {
        val r = Rng(seed)
        val pts = chip(poly, r)
        val path = Path().poly(pts)
        // it lies on what is under it
        val sh = fill(0xF0000000.toInt()).apply { maskFilter = BlurMaskFilter(7f, BlurMaskFilter.Blur.NORMAL) }
        c.saved { translate(2.5f, 4f); drawPath(path, sh) }
        val base = if (tone <= 1f) Pal.mix(Pal.BG, Pal.PLATE, tone) else Pal.mix(Pal.PLATE, Pal.EDGE, tone - 1f)
        c.drawPath(path, fill(base))
        var x0 = 1e9f; var y0 = 1e9f; var x1 = -1e9f; var y1 = -1e9f
        for (p in poly) { x0 = minOf(x0, p.x); x1 = max(x1, p.x); y0 = minOf(y0, p.y); y1 = max(y1, p.y) }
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
            val n = (w * h / 900f).toInt().coerceIn(3, 26)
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

    private fun edges(c: Canvas, pts: List<P>, path: Path, base: Int, light: Float) {
        c.saved {
            clipPath(path)
            for (i in pts.indices) {
                val a = pts[i]
                val b = pts[(i + 1) % pts.size]
                val dx = b.x - a.x
                val dy = b.y - a.y
                val d = hypot(dx, dy)
                if (d < 0.5f) continue
                // clockwise on screen: outside is to the left of the way we walk
                val k = (dy / d) * LX + (-dx / d) * LY
                if (k > 0.05f) {
                    // the bevel catches a little, the very edge catches more and thins out along its way
                    drawLine(a.x, a.y, b.x, b.y, line(Pal.mix(base, Pal.EDGE, 0.24f * k * light), 5f))
                    drawPath(Path().taper(listOf(a, b), 2.1f, 0.9f), fill(Pal.alpha(Pal.EDGE, (0.25f + 0.75f * k) * light)))
                } else drawLine(a.x, a.y, b.x, b.y, line(Pal.alpha(0xFF000000.toInt(), 0.55f), 2.4f))
            }
        }
    }

    private fun polar(cx: Float, cy: Float, r: Float, deg: Float): P {
        val a = (deg * PI / 180).toFloat()
        return P(cx + r * cos(a), cy + r * sin(a))
    }

    /** the whole suit behind Home: lamellar bands below, blades closed like an iris around the core */
    fun armor(c: Canvas, l: Layout) {
        c.drawColor(Pal.BG)
        val w = l.w
        val m = w / 2
        // bands, the lower ones first: each upper band lies over the next
        val ys = generateSequence(l.h - 40f) { it - 88f }.takeWhile { it > l.ringY + 40 }.toList()
        ys.forEachIndexed { j, y ->
            val r = Rng(300 + j)
            val t = lerp(0.42f, 0.95f, j / (ys.size - 1f))
            val a = r.f(-8f, 8f)
            plate(c, listOf(P(-14f, y + 2), P(m * 0.42f, y + 12 + a), P(m - 26, y + 40), P(m - 5, y + 66), P(m - 13, y + 116), P(m - 44, y + 100), P(m * 0.5f, y + 82 + a), P(m * 0.4f, y + 92 + a), P(-14f, y + 70)), t, 40 + j)
            val b = r.f(-8f, 8f)
            plate(c, listOf(P(m + 9, y + 60), P(m + 40, y + 34), P(w - m * 0.52f, y + 10 + b), P(w + 14, y - 6), P(w + 14, y + 62), P(w - m * 0.3f, y + 84 + b), P(m + 58, y + 92), P(m + 18, y + 118)), t * 0.92f, 60 + j)
        }
        ys.forEachIndexed { j, y -> if (j > 0) plate(c, listOf(P(m, y + 44), P(m + 13, y + 68), P(m + 2, y + 122), P(m - 12, y + 72)), 1.02f, 90 + j, engrave = false) }
        // the iris
        val n = 9
        for (i in 0 until n) {
            val r = Rng(500 + i)
            val a = i * 360f / n - 102f
            val ri = l.ringR + 11
            val out = r.f(170f, 214f)
            plate(
                c,
                listOf(polar(m, l.ringY, ri, a - 3), polar(m, l.ringY, ri + 24, a - 9), polar(m, l.ringY, out * 0.8f, a - 5), polar(m, l.ringY, out * 1.12f, a + 4 + r.f(0f, 5f)), polar(m, l.ringY, out * 0.8f, a + 17), polar(m, l.ringY, out * 0.77f, a + 22), polar(m, l.ringY, ri + 30, a + 42), polar(m, l.ringY, ri, a + 44), polar(m, l.ringY, ri - 1, a + 20)),
                r.f(0.86f, 1.06f), 520 + i,
            )
        }
        well(c, l)
    }

    /** the core the ring is cut into: a black well with a stepped lip */
    private fun well(c: Canvas, l: Layout) {
        val x = l.w / 2
        val y = l.ringY
        val lip = Path().poly(List(27) { polar(x, y, l.ringR + 11 + (if (it % 3 == 0) 2.4f else 0f), it * 360f / 27) })
        c.saved { translate(1.5f, 2.5f); drawPath(lip, fill(0xFF000000.toInt()).apply { maskFilter = BlurMaskFilter(8f, BlurMaskFilter.Blur.NORMAL) }) }
        c.drawPath(lip, fill(Pal.mix(Pal.BG, Pal.PLATE, 0.75f)))
        edges(c, List(27) { polar(x, y, l.ringR + 11 + (if (it % 3 == 0) 2.4f else 0f), it * 360f / 27) }, lip, Pal.PLATE, 0.75f)
        c.drawCircle(x, y, l.ringR + 5.5f, fill(0xFF000000.toInt()))
        c.drawCircle(x, y, l.ringR - 6f, fill(Pal.mix(Pal.BG, Pal.PLATE, 0.28f)))
        // twelve cuts, for the hours
        for (i in 0 until 12) {
            val big = i % 3 == 0
            val a = i * 30f - 90f
            c.drawPath(Path().taper(listOf(polar(x, y, l.ringR - 9, a), polar(x, y, l.ringR - (if (big) 18 else 13), a)), if (big) 1.5f else 0.9f, 0.2f), fill(Pal.alpha(Pal.EDGE, if (big) 0.8f else 0.5f)))
        }
    }

    /** the wide plate the dock lies on */
    fun dock(c: Canvas, l: Layout) {
        val t = l.dockTop
        val b = l.dockBottom
        val w = l.w
        plate(c, listOf(P(10f, t + 20), P(28f, t + 2), P(w * 0.62f, t + 2), P(w * 0.655f, t + 11), P(w - 40, t + 11), P(w - 10, t + 34), P(w - 10, b - 14), P(w - 24, b), P(w * 0.4f, b), P(w * 0.365f, b - 8), P(34f, b - 8), P(10f, b - 28)), 1.1f, 777, light = 1.1f)
    }

    /** a small dark plate, so a word never lies on scratches or light */
    fun name(c: Canvas, x: Float, y: Float, w: Float, h: Float) {
        val p = Path().poly(listOf(P(x + 5, y), P(x + w, y), P(x + w, y + h - 5), P(x + w - 5, y + h), P(x, y + h), P(x, y + 5)))
        c.drawPath(p, fill(Pal.alpha(Pal.BG, 0.72f)))
    }
}
