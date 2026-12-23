package com.ayman.galart.art

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

/** A notification as the lock screen shows it: measured once. */
class NoteTile(val key: String, app: String, title: String, text: String, time: String, val icon: Bitmap?, f: Fonts, l: Layout) {
    private val head = Label(title.ifEmpty { app }, f, l.w - 32 - 74 - 62, 14.5f)
    private val body = Label(text.ifEmpty { app }, f, l.w - 32 - 74 - 26, 12.5f)
    private val at = Label(time, f, 60f, 11f)
    /** the left upper corner at 0,0; the canvas is in dp */
    fun words(c: Canvas, w: Float, a: Float) {
        head.draw(c, w - 66 - head.width / 2, 18.5f, a); body.draw(c, w - 66 - body.width / 2, 37.5f, a * 0.78f)
        at.draw(c, 20 + at.width / 2, 18.5f, a * 0.62f)
    }
}

/** What plays, as the lock screen shows it. */
class SongTile(title: String, artist: String, val cover: Bitmap?, f: Fonts, l: Layout) {
    val head = Label(title, f, l.w - 32 - 138, 16.5f)
    val body = Label(artist, f, l.w - 32 - 138, 13f)
}

/** The plates of the lock screen, baked; and where they lie. The dock below holds the controls of the music. */
class LockArt(private val l: Layout, private val d: Float) {
    val w = l.w - 32
    /** the lower edge of the notifications, without and with music */
    fun floor(song: Boolean) = if (song) l.dockTop - 122 else l.dockTop - 6
    fun rows(song: Boolean) = if (song) 2 else 3
    val songY = l.dockTop - 104
    val coverX = l.w - 16 - 54f; val coverY = songY + 46

    private val notes = List(3) { k -> plate(H, 9f + k * 3, 720 + k, k) }
    private val song = plate(92f, 15f, 731, 1)
    private val ring = Orbs.ring(100f, d * COVER / 100)
    private val ringLight = GlowShader(ring)
    private val note = Paint(Paint.FILTER_BITMAP_FLAG)
    private val hole = fill(0xFF050505.toInt())
    private val thread = line(Pal.alpha(Pal.CRIMSON, 0.55f), 1.2f)

    private fun plate(h: Float, cut: Float, seed: Int, k: Int) = Bitmap.createBitmap(((w + 2 * PAD) * d).toInt(), ((h + 2 * PAD) * d).toInt(), Bitmap.Config.ARGB_8888).also {
        Canvas(it).apply {
            scale(d, d); translate(PAD, PAD)
            Plates.plate(this, listOf(P(0f, cut), P(cut, 0f), P(w * (0.52f + 0.09f * k), 0f), P(w * (0.545f + 0.09f * k), 3f), P(w - 7, 3f), P(w, 11f), P(w, h - cut), P(w - cut, h), P(w * (0.36f - 0.07f * k), h), P(w * (0.335f - 0.07f * k), h - 3), P(6f, h - 3), P(0f, h - 9)), 1.02f, seed, engrave = false)
        }
    }

    /** [y] is the upper edge, [dx] how far a finger has pushed it aside, [a] how much of it is there */
    fun note(c: Canvas, n: NoteTile, i: Int, y: Float, dx: Float, a: Float) {
        if (a <= 0f) return
        note.alpha = (255 * a).toInt()
        c.drawBitmap(notes[i % 3], (16 + dx - PAD) * d, (y - PAD) * d, note)
        c.saved {
            scale(d, d); translate(16 + dx, y)
            hole.alpha = (255 * a).toInt(); thread.alpha = (150 * a).toInt()
            drawCircle(w - 34, H / 2 + 1, 19f, hole); drawCircle(w - 34, H / 2 + 1, 19f, thread)
            n.icon?.let { val s = 11f; DST.set(w - 34 - s, H / 2 + 1 - s, w - 34 + s, H / 2 + 1 + s); drawBitmap(it, null, DST, note) }
            n.words(this, w, a)
        }
    }

    /** [done] 0..1 how much of the song is over, [e] the energy of its ring */
    fun song(c: Canvas, s: SongTile, done: Float, e: Float, a: Float) {
        if (a <= 0f) return
        note.alpha = (255 * a).toInt()
        c.drawBitmap(song, (16 - PAD) * d, (songY - PAD) * d, note)
        c.saved {
            scale(d, d)
            hole.alpha = (255 * a).toInt()
            drawCircle(coverX, coverY, COVER + 7, hole)
            s.cover?.let { DST.set(coverX - R, coverY - R, coverX + R, coverY + R); drawBitmap(it, null, DST, note) }
            val right = coverX - COVER - 20
            s.head.draw(this, right - s.head.width / 2, songY + 34, a); s.body.draw(this, right - s.body.width / 2, songY + 60, a * 0.75f)
        }
        ringLight.set(0.07f * a); Orbs.draw(c, ring, ringLight.paint, coverX * d, coverY * d)
        ringLight.set(e * a, done); Orbs.draw(c, ring, ringLight.paint, coverX * d, coverY * d)
    }

    companion object {
        const val H = 54f
        const val STEP = H + 6
        const val COVER = 45f
        /** the radius of the round cover */
        const val R = 38f
        private const val PAD = 12f
        private val DST = android.graphics.RectF()

        /** the cover of the album, cut round, a little calmer in colour and darker at its edge so that the ring stands before it */
        fun cover(b: Bitmap, d: Float): Bitmap {
            val n = (R * 2 * d).toInt()
            val soft = if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b
            val s = n.toFloat() / minOf(soft.width, soft.height)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                shader = BitmapShader(soft, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(s, s); postTranslate((n - soft.width * s) / 2, (n - soft.height * s) / 2) }) }
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0.82f) })
            }
            return Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888).also {
                Canvas(it).apply {
                    drawCircle(n / 2f, n / 2f, n / 2f - 1, p)
                    drawCircle(n / 2f, n / 2f, n / 2f - 1, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.RadialGradient(n / 2f, n / 2f, n / 2f, intArrayOf(0, 0, 0xB0000000.toInt()), floatArrayOf(0f, 0.72f, 1f), Shader.TileMode.CLAMP) })
                }
            }
        }

        /** the signs on the dock while music is there: hard edges like everything here */
        fun sign(which: Sign, d: Float): Bitmap {
            val n = (46 * d).toInt()
            return Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888).also {
                Canvas(it).apply {
                    translate(n / 2f, n / 2f); scale(d, d)
                    val p = Path()
                    when (which) {
                        Sign.PLAY -> p.poly(listOf(P(-6.5f, -11f), P(-3f, -12f), P(12f, -1f), P(12f, 1.4f), P(-3f, 12f), P(-6.5f, 11f)))
                        Sign.PAUSE -> { p.poly(listOf(P(-9f, -10f), P(-7f, -12f), P(-2.6f, -12f), P(-2.6f, 10f), P(-4.4f, 12f), P(-9f, 12f))); p.poly(listOf(P(2.6f, -10f), P(4.4f, -12f), P(9f, -12f), P(9f, 10f), P(7f, 12f), P(2.6f, 12f))) }
                        Sign.NEXT, Sign.BACK -> { if (which == Sign.BACK) scale(-1f, 1f); p.poly(listOf(P(-9.5f, -8.6f), P(-7f, -9.6f), P(5f, -0.9f), P(5f, 0.9f), P(-7f, 9.6f), P(-9.5f, 8.6f))); p.poly(listOf(P(6.4f, -8.4f), P(7.6f, -9.6f), P(9.8f, -9.6f), P(9.8f, 8.4f), P(8.6f, 9.6f), P(6.4f, 9.6f))) }
                    }
                    drawPath(p, fill(Pal.TEXT))
                }
            }
        }
    }
}

enum class Sign { PLAY, PAUSE, NEXT, BACK }
