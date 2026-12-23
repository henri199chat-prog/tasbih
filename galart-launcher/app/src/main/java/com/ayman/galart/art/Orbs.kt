package com.ayman.galart.art

import android.graphics.Bitmap
import android.graphics.Canvas
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/** Matte black spheres in an eclipse: an uneven crimson rim, hot on one side, licking outwards there. */
object Orbs {
    /** the bitmap is this many radii wide, so the glow has room */
    const val PAD = 1.62f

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

    /** the light of the rim: red = the fire, green = its near glow, blue = the wide one */
    fun rim(rPx: Float, seed: Int): Bitmap {
        val n = (rPx * 2 * PAD).toInt()
        val px = IntArray(n * n)
        val r = Rng(seed + 100)
        val hot = r.f(0f, (2 * PI).toFloat())
        for (y in 0 until n) for (x in 0 until n) {
            val dx = (x + 0.5f - n / 2f) / rPx
            val dy = (y + 0.5f - n / 2f) / rPx
            val d = sqrt(dx * dx + dy * dy)
            if (d < 0.55f) { px[y * n + x] = 0xFF000000.toInt(); continue }
            val a = atan2(dy, dx)
            val u = ((a / (2 * PI)).toFloat() + 1f)
            val h = ((cos(a - hot) + 1) / 2).pow(2.4f)
            val nA = Noise.ring(u * 7, 7, seed)
            val nB = Noise.ring(u * 19, 19, seed + 5)
            val th = (0.012f + 0.085f * (0.25f + 0.75f * h) * (0.3f * nA + 0.7f * nA * nB) + 0.03f * h)
            // tongues: thrown outwards and swept to one side
            val sw = u + (d - 1) * 0.22f
            val t = Noise.ring(sw * 23, 23, seed + 9) * 0.6f + Noise.ring(sw * 47, 47, seed + 11) * 0.4f
            val tongue = 0.24f * h * max(0f, t - 0.42f) * 1.9f
            val out = d - 1
            val core = if (out < 0) 1 - smooth(th * 0.35f, th * 1.0f, -out) else 1 - smooth(th * 0.3f + tongue * 0.25f, th * 0.75f + tongue + 0.012f, out)
            val near = exp(-abs(out) / (0.035f + 0.07f * h)) * (0.35f + 0.65f * h)
            val wide = exp(-abs(out) / 0.17f) * (0.28f + 0.72f * h) * (1 - smooth(PAD - 1.25f, PAD - 1.02f, out))
            val i = core * (0.62f + 0.38f * h)
            px[y * n + x] = (0xFF shl 24) or ((i * 255).toInt().coerceIn(0, 255) shl 16) or ((near * (1 - smooth(PAD - 1.25f, PAD - 1.02f, out)) * 255).toInt() shl 8) or (wide * 200).toInt()
        }
        return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    }

    /** the ring of the clock: one stroke of light drawn by hand, thick and thin, its strands parting */
    fun ring(rPx: Float, density: Float): Bitmap {
        val n = ((rPx + 30 * density) * 2).toInt()
        val px = IntArray(n * n)
        for (y in 0 until n) for (x in 0 until n) {
            val dx = x + 0.5f - n / 2f
            val dy = y + 0.5f - n / 2f
            val d = (sqrt(dx * dx + dy * dy) - rPx) / density
            if (abs(d) > 29f) { px[y * n + x] = 0xFF000000.toInt(); continue }
            val u = ((atan2(dy, dx) / (2 * PI)).toFloat() + 1.25f) % 1f
            var core = 0f
            var g = 0f
            for (k in 0 until 3) {
                val off = (Noise.ring(u * (5 + k), 5 + k, 70 + k) - 0.5f) * (4.2f + k * 3.4f)
                val w = (0.2f + 3.1f * Noise.ring(u * (11 + 6 * k), 11 + 6 * k, 80 + k).pow(2.1f) + 0.5f * Noise.ring(u * 61, 61, 60 + k)) * (if (k == 0) 1.1f else 0.5f)
                val dry = if (k == 0) 1f else smooth(0.3f, 0.55f, Noise.ring(u * 13, 13, 90 + k))
                val q = abs(d - off)
                core = max(core, (1 - smooth(w * 0.55f, w * 0.55f + 0.55f, q)) * dry * (if (k == 0) 1f else 0.75f))
                g += exp(-q / 2.6f) * dry * 0.5f
            }
            val wide = exp(-abs(d) / 8f) * (1 - smooth(20f, 28f, abs(d)))
            px[y * n + x] = (0xFF shl 24) or ((core * 255).toInt() shl 16) or ((g.coerceAtMost(1f) * 255).toInt() shl 8) or (wide * 230).toInt()
        }
        return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    }

    fun draw(c: Canvas, b: Bitmap, p: android.graphics.Paint?, xPx: Float, yPx: Float) {
        c.saved { translate(xPx - b.width / 2f, yPx - b.height / 2f); if (p?.shader != null) drawRect(0f, 0f, b.width.toFloat(), b.height.toFloat(), p) else drawBitmap(b, 0f, 0f, p) }
    }
}
