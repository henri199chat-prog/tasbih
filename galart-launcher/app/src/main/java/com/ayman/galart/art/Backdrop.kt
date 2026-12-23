package com.ayman.galart.art

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max

/** What Home stands on. [paint] draws it without light (dp); [light] adds, in white, where light can be. */
sealed interface Backdrop {
    /** the suit of armor, close up */
    data object Armor : Backdrop
    /** a black sun in a red sky, and under it the torn cloak the apps lie on */
    data object Eclipse : Backdrop
    /** a picture of his own, darkened where words and icons are */
    class Picture(val image: Bitmap, val place: Place = Place()) : Backdrop
}

/** Which part of the picture is seen: [zoom] 1 = it just covers the screen; [cx],[cy] = the point of it (0..1) in the middle. */
class Place(val zoom: Float = 1f, val cx: Float = 0.5f, val cy: Float = 0.5f) {
    /** where the whole picture lies on a screen of [w] x [h]; never leaves a gap */
    fun rect(iw: Float, ih: Float, w: Float, h: Float): RectF {
        val s = max(w / iw, h / ih) * zoom.coerceIn(1f, 5f)
        val pw = iw * s; val ph = ih * s
        val x = (w / 2 - cx * pw).coerceIn(minOf(0f, w - pw), 0f)
        val y = (h / 2 - cy * ph).coerceIn(minOf(0f, h - ph), 0f)
        return RectF(x, y, x + pw, y + ph)
    }
}

object EclipseArt {
    private fun hem(l: Layout) = l.favY(0) - 62f

    /** how much smoke burns at a place: a storm round the black sun, nothing on the cloth below */
    private fun storm(l: Layout, x: Float, y: Float): Float {
        val d = hypot(x - l.w / 2, (y - l.ringY) * 0.86f)
        val fall = exp(-max(0f, d - l.ringR) / 135f)
        val a = Noise.cloud(x / 120f, y / 120f, 3)
        val c = Noise.cloud(x / 62f + a * 2.6f, y / 84f - a * 2.2f, 9)
        val wisp = smooth(0.27f, 0.68f, c)
        return (fall * (0.13f + 1.0f * wisp * wisp) + 0.16f * wisp * wisp * smooth(l.h * 0.6f, 0f, y)).coerceIn(0f, 1f)
    }

    fun smoke(l: Layout, pw: Int, ph: Int): Bitmap {
        val w = pw / 4; val h = ph / 4
        val px = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val i = storm(l, x * l.w / w, y * l.h / h)
            val v = i * 0.62f
            px[y * w + x] = if (v < 0.5f) Pal.mix(0xFF030203.toInt(), Pal.DARK_RED, v / 0.5f * 0.9f) else Pal.mix(Pal.DARK_RED, Pal.CRIMSON, (v - 0.5f) * 0.9f)
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    /** opaque where the smoke may not light up (see [LightMap.bake]) */
    fun sky(l: Layout, pw: Int, ph: Int): Bitmap {
        val w = pw / 4; val h = ph / 4
        val px = IntArray(w * h) { ((1 - storm(l, (it % w) * l.w / w, (it / w) * l.h / h)) * 255).toInt() shl 24 }
        val b = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, true)
        // the black sun and the cloth stand before it
        Canvas(b).apply {
            scale(w / l.w, h / l.h)
            val black = fill(0xFF000000.toInt())
            drawCircle(l.w / 2, l.ringY, l.ringR + 15, black)
            translate(0f, hem(l)); Cloak(l.w, l.h, bare = true).draw(this, 0f)
        }
        return b
    }

    /** lightning that is always there: black on red, out of the sun and off the screen */
    private fun bolts(l: Layout): List<Bolt> {
        val m = l.w / 2; val y = l.ringY; val r = l.ringR + 8
        return listOf(
            Bolt(P(m - r * 0.86f, y - r * 0.5f), P(-14f, y - 128), 21, 5.2f), Bolt(P(m + r * 0.8f, y - r * 0.6f), P(l.w + 14, y - 96), 52, 4.2f),
            Bolt(P(m + r * 0.78f, y + r * 0.62f), P(l.w + 10, hem(l) - 20), 33, 5.6f), Bolt(P(m - r * 0.7f, y + r * 0.72f), P(-10f, hem(l) - 34), 64, 4f),
        )
    }

    /** small black suns thrown off by the big one */
    private fun moons(l: Layout) = listOf(Triple(38f, l.ringY - 62, 8f), Triple(l.w - 30, l.ringY + 46, 10f), Triple(l.w - 66, l.ringY - 148, 5f), Triple(62f, l.ringY + 132, 6f))

    fun paint(c: Canvas, l: Layout, smoke: Bitmap) {
        c.drawBitmap(smoke, null, RectF(0f, 0f, l.w, l.h), Paint(Paint.FILTER_BITMAP_FLAG))
        val black = fill(0xFF000000.toInt())
        for (b in bolts(l)) b.stamp(c, black, fill(Pal.mix(Pal.BG, Pal.CRIMSON, 0.62f)))
        for ((x, y, q) in moons(l)) { c.drawCircle(x, y, q + 1.1f, fill(Pal.mix(Pal.BG, Pal.CRIMSON, 0.6f))); c.drawCircle(x, y, q, black) }
        c.drawCircle(l.w / 2, l.ringY, l.ringR + 15, black)
        val r = Rng(14)
        repeat(40) {
            val x = r.f(0f, l.w); val y = r.f(20f, hem(l)); val q = r.f(0.8f, 4.4f); val a = r.f(0f, 6f)
            c.drawPath(Path().poly(List(4) { k -> P(x + q * r.f(0.4f, 1.7f) * kotlin.math.cos(a + k * 1.57f), y + q * r.f(0.4f, 1.1f) * kotlin.math.sin(a + k * 1.57f)) }), black)
        }
        c.saved { translate(0f, hem(l)); Cloak(l.w, l.h, bare = true).draw(this, 0.3f) }
    }

    fun light(c: Canvas, l: Layout, white: Paint) {
        val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply { blendMode = BlendMode.CLEAR }
        for (b in bolts(l)) b.stamp(c, clear, white)
        for ((x, y, q) in moons(l)) { c.drawCircle(x, y, q + 1.3f, white); c.drawCircle(x, y, q, clear) }
        c.saved { translate(0f, hem(l)); val k = Cloak(l.w, l.h, bare = true); drawPath(k.rim, white); drawPath(k.shardRim, white) }
    }
}

object PictureArt {
    private fun place(l: Layout, p: Backdrop.Picture): RectF = p.place.rect(p.image.width.toFloat(), p.image.height.toFloat(), l.w, l.h)

    private fun shade(y0: Float, y1: Float, a: Float, b: Float) = Paint().apply { shader = LinearGradient(0f, y0, 0f, y1, Pal.alpha(0xFF030303.toInt(), a), Pal.alpha(0xFF030303.toInt(), b), Shader.TileMode.CLAMP) }

    /** what keeps words and icons readable on any picture */
    private fun veil(c: Canvas, l: Layout, bare: Boolean) {
        if (bare) {
            c.drawRect(0f, 0f, l.w, l.h, shade(0f, l.h * 0.36f, 0.62f, 0f)); c.drawRect(0f, 0f, l.w, l.h, shade(l.h * 0.6f, l.h, 0f, 0.7f))
            return
        }
        c.drawRect(0f, 0f, l.w, l.h, shade(l.favY(0) - 50, l.favY(0) + 56, 0f, 0.80f))
        c.drawRect(0f, 0f, l.w, l.h, shade(0f, l.ringY, 0.55f, 0f))
        val soft = fill(0xE6000000.toInt()).apply { maskFilter = android.graphics.BlurMaskFilter(16f, android.graphics.BlurMaskFilter.Blur.NORMAL) }
        c.drawCircle(l.w / 2, l.ringY, l.ringR + 15, soft)
        c.drawCircle(l.w / 2, l.ringY, l.ringR + 15, fill(0xEE000000.toInt()))
        // the date
        val y = l.ringY + l.ringR + 36
        c.drawRoundRect(RectF(l.w / 2 - 66, y - 9, l.w / 2 + 66, y + 9), 9f, 9f, fill(0xC8000000.toInt()).apply { maskFilter = android.graphics.BlurMaskFilter(9f, android.graphics.BlurMaskFilter.Blur.NORMAL) })
    }

    fun paint(c: Canvas, l: Layout, p: Backdrop.Picture, bare: Boolean = false) {
        c.drawBitmap(p.image, null, place(l, p), Paint(Paint.FILTER_BITMAP_FLAG))
        c.drawColor(if (bare) 0x4D000000 else 0x66000000)
        veil(c, l, bare)
    }

    /** the red of the picture itself is what burns when the energy comes: alpha = how much */
    fun embers(l: Layout, p: Backdrop.Picture, pw: Int, ph: Int, bare: Boolean = false): Bitmap {
        val w = pw / 4; val h = ph / 4
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(out).apply { scale(w / l.w, h / l.h); drawBitmap(p.image, null, place(l, p), Paint(Paint.FILTER_BITMAP_FLAG)); veil(this, l, bare) }
        val px = IntArray(w * h)
        out.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val r = (px[i] shr 16) and 255; val g = (px[i] shr 8) and 255; val u = px[i] and 255
            val v = smooth(0.18f, 0.85f, (r - max(g, u)) / 255f)
            px[i] = (v * 255).toInt() shl 24
        }
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }
}
