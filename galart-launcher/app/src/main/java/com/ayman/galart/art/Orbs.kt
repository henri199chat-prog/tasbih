package com.ayman.galart.art

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Matte black spheres in an eclipse: an uneven crimson rim, hot on one side, licking outwards there. */
object Orbs {
    /** the bitmap is this many radii wide, so the glow has room */
    const val PAD = 1.85f

    fun body(rPx: Float): Bitmap {
        val n = (rPx * 2 * PAD).toInt()
        val px = IntArray(n * n)
        val r = Rng(9)
        for (y in 0 until n) for (x in 0 until n) {
            val dx = (x + 0.5f - n / 2f) / rPx
            val dy = (y + 0.5f - n / 2f) / rPx
            val d = sqrt(dx * dx + dy * dy)
            if (d > 1.25f) continue
            val cover = ((1f - d) * rPx + 0.5f).coerceIn(0f, 1f)
            // the hole it lies in
            val shade = (0.85f * (1f - smooth(0.92f, 1.24f, d)))
            if (cover <= 0f) { px[y * n + x] = (shade * 255).toInt() shl 24; continue }
            val nz = sqrt(max(0f, 1 - d * d))
            val lamb = max(0f, -0.5f * dx - 0.62f * dy + 0.6f * nz)
            // matte: a broad weak light, and a thin cold one where the edge turns away from us
            val rim = (1 - nz).pow(3f) * max(0f, -0.6f * dx - 0.8f * dy)
            val v = 0.10f + 0.52f * lamb.pow(2.2f)
            var c = Pal.mix(0xFF020203.toInt(), Pal.PLATE, v)
            c = Pal.mix(c, Pal.EDGE, rim * 0.75f)
            val g = ((r.f() - 0.5f) * 3).toInt()
            fun ch(s: Int) = (((c shr s) and 255) + g).coerceIn(0, 255)
            px[y * n + x] = ((max(cover, shade) * 255).toInt() shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }
        return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    }

    /**
     * The light of the rim: a red thread wound round the black ball by a nervous hand, coming loose at one place and
     * whipping away. The loose ends always go up, never down over the name.
     */
    fun rim(rPx: Float, seed: Int): Bitmap {
        val n = (rPx * 2 * PAD).toInt()
        val u = rPx / 29f // drawn as if the ball were 29 dp
        val r = Rng(seed + 100)
        val c = n / u / 2
        val R = 29f
        val p = Path()
        val loose = r.f(-2.7f, -0.45f)
        val pts = List(97) { val v = it / 96f; val a = loose + v * 6.2832f; val q = R + 0.5f + 1.3f * (Noise.ring(v * 13, 13, seed) - 0.5f); P(c + q * cos(a), c + q * sin(a)) }
        for (i in 0 until 96) {
            val v = i / 96f
            // heaviest where it comes loose
            val near = (cos(v * 6.2832f) + 1) / 2
            val w = 0.9f + 1.5f * Noise.ring(v * 11, 11, seed + 50).pow(2) + 2.6f * near.pow(5)
            p.taper(listOf(pts[i], pts[i + 1]), w, w * 0.92f)
            // thorns torn out of the line, all the same way round
            if (i % 6 == 3 && near > 0.35f && Noise.ring(v * 17, 17, seed + 3) > 0.4f) {
                val a = loose + (v + 0.045f) * 6.2832f; val q = R + 2f + 6.5f * near * r.f(0.5f, 1f)
                p.poly(listOf(pts[i], P(c + q * cos(a), c + q * sin(a)), pts[minOf(96, i + 3)]))
            }
        }
        // the whip: straight pieces with hard corners
        var a = loose - 0.35f
        var x = c + R * cos(loose); var y = c + R * sin(loose)
        val whip = arrayListOf(P(x, y))
        for (q in 0 until 4) { val s = r.f(4f, 7.5f); x += s * cos(a); y += s * sin(a); a += (if (q % 2 == 0) 1f else -1f) * r.f(0.5f, 1.1f); whip.add(P(x, y)) }
        p.taper(whip, 2.2f, 0f)
        return LightMap.bake(n, n, u, near = 0.8f, wide = 0.8f) { drawPath(p, fill(0xFFFFFFFF.toInt())) }
    }

    /** the ring of the clock ([Marks.ring]) */
    fun ring(radius: Float, density: Float): Bitmap {
        val n = ((radius + 34) * 2 * density).toInt()
        val m = n / density / 2
        val p = Path().also { Marks.ring(it, m, m, radius) }
        return LightMap.bake(n, n, density, near = 0.8f, wide = 0.7f) { drawPath(p, fill(0xFFFFFFFF.toInt())) }
    }

    fun draw(c: Canvas, b: Bitmap, p: android.graphics.Paint?, xPx: Float, yPx: Float) {
        c.saved { translate(xPx - b.width / 2f, yPx - b.height / 2f); if (p?.shader != null) drawRect(0f, 0f, b.width.toFloat(), b.height.toFloat(), p) else drawBitmap(b, 0f, 0f, p) }
    }
}
