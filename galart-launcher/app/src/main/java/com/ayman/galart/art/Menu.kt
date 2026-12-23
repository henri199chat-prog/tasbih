package com.ayman.galart.art

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/** One line of the menu of an orb. */
class Choice(val text: String, val icon: Bitmap? = null, val run: () -> Unit)

/**
 * The orb cracks open and its choices slide out of it as plates, one hanging on the other by black lightning. [ox],[oy]
 * is the orb (dp), [r] its radius; [draw] of the orb itself is handed in, for it lives on Home or in the drawer.
 */
class OrbMenu(private val l: Layout, private val d: Float, fonts: Fonts, private val ox: Float, private val oy: Float, private val r: Float, val choices: List<Choice>, private val plates: List<Bitmap>, floor: Float) {
    private val labels = choices.map { Label(it.text, fonts, W - 62, 14f) }
    private val up = oy - l.top > floor - oy
    private val x = (ox - W / 2).coerceIn(10f, l.w - W - 10)
    private val ys: FloatArray
    private val links: List<Bolt>
    private val a = Path(); private val b = Path(); private val gap = Path()
    private val dst = RectF()

    init {
        val all = choices.size * STEP
        val first = if (up) oy - r - 26 - STEP else oy + r + 26 + (if (oy < l.h) 8f else 0f)
        // never off the screen: the pile moves, the orb stays
        val move = if (up) maxOf(0f, l.top + 6 - (first - all + STEP)) else minOf(0f, floor - 6 - (first + all))
        ys = FloatArray(choices.size) { first + move + (if (up) -it else it) * STEP }
        links = List(choices.size) { i ->
            val s = i * 17 + ox.toInt()
            val from = if (i == 0) P(ox, oy) else P(x + W * (if (i % 2 == 0) 0.3f else 0.7f), ys[i - 1] + H / 2)
            Bolt(from, P(x + W * (if (i % 2 == 0) 0.62f else 0.36f), ys[i] + H / 2), s, if (i == 0) 5f else 3.6f)
        }
        // the crack runs through the orb from upper right to lower left
        val n = P(0.83f, 0.56f); val q = 200f
        fun side(p: Path, s: Float) { p.poly(listOf(P(-n.y * q, n.x * q), P(n.y * q, -n.x * q), P(n.y * q + s * n.x * q, -n.x * q + s * n.y * q), P(-n.y * q + s * n.x * q, n.x * q + s * n.y * q))) }
        side(a, -1f); side(b, 1f)
        gap.blade(listOf(P(n.y * r * 1.3f, -n.x * r * 1.3f), P(3f, -4f), P(-4f, 3f), P(-n.y * r * 1.3f, n.x * r * 1.3f)), 6f, 0.5f)
    }

    fun hit(px: Float, py: Float): Int = if (px < x || px > x + W) -1 else ys.indexOfFirst { py >= it - GAP / 2 && py <= it + H + GAP / 2 }

    /** [t] seconds since it opened, [shut] 0..1 how far it has closed again; true while it still moves */
    fun draw(c: Canvas, t: Float, shut: Float, pressed: Int, orb: Canvas.() -> Unit): Boolean {
        val open = smooth(0f, 0.14f, t) * (1 - shut)
        SCRIM.alpha = (212 * open).toInt()
        c.drawRect(0f, 0f, l.w * d, l.h * d, SCRIM)
        c.saved { scale(d, d); for (i in links.indices) { val g = grow(i, t) * (1 - shut); if (g > 0f) links[i].draw(this, g * (1 - 0.55f * smooth(0.3f, 0.8f, t))) } }
        half(c, a, -3.2f * open, orb); half(c, b, 3.2f * open, orb)
        c.saved { scale(d, d); translate(ox, oy); RED.alpha = (255 * open).toInt(); drawPath(gap, RED) }
        for (i in choices.indices) {
            val g = grow(i, t) * (1 - shut)
            if (g <= 0f) continue
            val y = lerp(if (i == 0) oy - H / 2 else ys[i - 1], ys[i], g)
            IMG.alpha = (255 * g).toInt()
            c.drawBitmap(plates[(if (i == pressed) 3 else 0) + i % 3], (x - PAD) * d, (y - PAD) * d, IMG)
            c.saved { scale(d, d); labels[i].draw(this, x + W - 46 - labels[i].width / 2, y + H / 2, g) }
            choices[i].icon?.let { dst.set((x + W - 40) * d, (y + H / 2 - 11) * d, (x + W - 18) * d, (y + H / 2 + 11) * d); c.drawBitmap(it, null, dst, IMG) }
                ?: c.saved { scale(d, d); translate(x + W - 29, y + H / 2); RED.alpha = (255 * g).toInt(); drawPath(THORN, RED) }
        }
        return t < 0.85f || (shut > 0f && shut < 1f)
    }

    private fun grow(i: Int, t: Float) = smooth(0f, 0.15f, t - 0.035f * i)

    private fun half(c: Canvas, side: Path, by: Float, orb: Canvas.() -> Unit) = c.saved {
        scale(d, d); translate(ox + by * 0.83f, oy + by * 0.56f); clipPath(side); translate(-ox, -oy); scale(1 / d, 1 / d); orb()
    }

    companion object {
        const val W = 236f
        const val H = 50f
        private const val GAP = 5f
        const val STEP = H + GAP
        private const val PAD = 12f
        private val SCRIM = fill(0xFF030303.toInt())
        private val RED = fill(Pal.CRIMSON)
        private val IMG = Paint(Paint.FILTER_BITMAP_FLAG)
        private val THORN = Path().poly(listOf(P(0f, -6f), P(2f, -1.6f), P(7f, 0f), P(1.6f, 1.8f), P(0f, 6f), P(-1.8f, 1.8f), P(-7f, 0f), P(-1.8f, -1.6f)))

        /** three plates, and the same three pressed */
        fun plates(d: Float): List<Bitmap> = List(6) { i ->
            Bitmap.createBitmap(((W + 2 * PAD) * d).toInt(), ((H + 2 * PAD) * d).toInt(), Bitmap.Config.ARGB_8888).also {
                Canvas(it).apply {
                    scale(d, d); translate(PAD, PAD)
                    val k = i % 3
                    val cut = 9f + k * 3
                    Plates.plate(this, listOf(P(0f, cut), P(cut, 0f), P(W * (0.55f + 0.08f * k), 0f), P(W * (0.58f + 0.08f * k), 3f), P(W - 7, 3f), P(W, 10f), P(W, H - cut), P(W - cut, H), P(W * 0.3f, H), P(W * 0.27f, H - 3), P(6f, H - 3), P(0f, H - 9)), if (i < 3) 1.05f else 1.5f, 700 + k, engrave = false)
                }
            }
        }
    }
}
