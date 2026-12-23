package com.ayman.galart.art

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.hypot

/** The numbers of the clock: Poppins with its curves struck into flats, then cut by one blade. */
class Digits(tf: Typeface, private val size: Float) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = size * 10 }
    /** every digit takes the same room, so the clock never jumps */
    val advance = ('0'..'9').maxOf { paint.measureText(it.toString()) } / 10 * 0.97f
    val cap: Float
    private val glyph = HashMap<Char, Path>()

    init {
        val b = RectF()
        Path().also { paint.getTextPath("8", 0, 1, 0f, 0f, it); it.computeBounds(b, true) }
        cap = b.height() / 10
        for (d in '0'..'9') glyph[d] = plate(d)
    }

    private fun plate(d: Char): Path {
        val src = Path()
        val w = paint.measureText(d.toString())
        paint.getTextPath(d.toString(), 0, 1, 0f, 0f, src)
        val out = Path()
        val m = PathMeasure(src, false)
        val pos = FloatArray(2)
        do {
            val len = m.length
            if (len < 1) continue
            val n = 220
            val pts = List(n) { m.getPosTan(len * it / n, pos, null); P(pos[0] / 10 + (advance * 10 - w) / 20, pos[1] / 10) }
            val keep = rdp(pts + pts[0], size * 0.011f)
            out.poly(keep.dropLast(1))
        } while (m.nextContour())
        return out
    }

    /** fewer points, same shape: the flats of a forged edge */
    private fun rdp(p: List<P>, eps: Float): List<P> {
        // a closed outline is split at its farthest point first
        val far = p.indices.maxBy { hypot(p[it].x - p[0].x, p[it].y - p[0].y) }
        return line(p.subList(0, far + 1), eps).dropLast(1) + line(p.subList(far, p.size), eps)
    }

    private fun line(p: List<P>, eps: Float): List<P> {
        if (p.size < 3) return p
        val a = p.first(); val b = p.last()
        val d = hypot(b.x - a.x, b.y - a.y).coerceAtLeast(1e-4f)
        var best = 0f; var at = 0
        for (i in 1 until p.size - 1) {
            val q = abs((b.x - a.x) * (a.y - p[i].y) - (a.x - p[i].x) * (b.y - a.y)) / d
            if (q > best) { best = q; at = i }
        }
        return if (best < eps) listOf(a, b) else line(p.subList(0, at + 1), eps).dropLast(1) + line(p.subList(at, p.size), eps)
    }

    /** [text] of digits centred on [cx], its middle at [cy]; returns the cuts in it, for the light */
    fun draw(c: Canvas, text: String, cx: Float, cy: Float, seed: Int): Path {
        val whole = Path()
        val x0 = cx - advance * text.length / 2
        text.forEachIndexed { i, ch -> whole.addPath(glyph.getValue(ch), x0 + i * advance, cy + cap / 2) }
        val r = Rng(seed)
        val w = advance * text.length
        // one blade went through all of it
        val y1 = cy + cap * r.f(0.1f, 0.24f); val y2 = cy - cap * r.f(0.12f, 0.26f)
        val cut = Path().taper(listOf(P(cx - w * 0.62f, y1), P(cx + w * 0.1f, lerp(y1, y2, 0.56f)), P(cx + w * 0.62f, y2)), cap * 0.05f, cap * 0.02f)
        val sharp = Path(whole).apply { op(cut, Path.Op.DIFFERENCE) }
        c.saved { translate(1.6f, 2.4f); drawPath(sharp, fill(0xE0000000.toInt())) }
        c.drawPath(sharp, fill(Pal.TEXT))
        c.saved {
            clipPath(sharp)
            // below the cut the plate turns away from the light: one flat step
            val low = Path().poly(listOf(P(cx - w, y1 + (y1 - y2) * 0.4f), P(cx + w, y2 - (y1 - y2) * 0.4f), P(cx + w, cy + cap), P(cx - w, cy + cap)))
            drawPath(low, fill(Pal.mix(Pal.TEXT, Pal.EDGE, 0.24f)))
        }
        return Path(cut).apply { op(whole, Path.Op.INTERSECT) }
    }
}
