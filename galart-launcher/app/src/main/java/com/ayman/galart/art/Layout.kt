package com.ayman.galart.art

import android.graphics.RectF

/** Where everything is on Home, in dp. [top] and [bottom] belong to the system's bars. */
class Layout(val w: Float, val h: Float, val top: Float = 34f, val bottom: Float = 24f) {
    val ringR = 100f
    val ringY = top + ringR + 46f
    val dateY = ringY + ringR + 36f
    val orbR = 29f
    val dockBottom = h - bottom - 10f
    val dockTop = dockBottom - 92f

    fun favY(row: Int): Float = dockTop - 214f + row * 102f

    /** where the shoulders begin */
    val shoulderY = ringY + ringR + 46f

    private val xs = FloatArray(4) { w * (0.5f + (it - 1.5f) * 0.242f) }

    /** two rows of four, the outer ones a little higher: a thumb's arc, and the line of a breastplate */
    val favorites: List<P> = List(8) { P(xs[it % 4], favY(it / 4) - (if (it % 4 == 0 || it % 4 == 3) 9f else 0f)) }
    val dock: List<P> = List(4) { P(xs[it], (dockTop + dockBottom) / 2 + 3f) }
    /** the middle of a favourite's name */
    val labelDrop = orbR + 17f

    /** where words are, whatever they say: no light is ever let in here */
    val quiet: List<RectF> = favorites.map { RectF(it.x - 40, it.y + labelDrop - 10, it.x + 40, it.y + labelDrop + 10) } + RectF(w / 2 - 78, dateY - 11, w / 2 + 78, dateY + 11)

    /** the orb under a finger, or -1: a target of 64 dp and the name under it */
    fun orbAt(x: Float, y: Float): Int {
        for (i in 0 until 12) {
            val p = if (i < 8) favorites[i] else dock[i - 8]
            if (kotlin.math.abs(x - p.x) <= w * 0.121f && y >= p.y - 38 && y <= p.y + (if (i < 8) labelDrop + 12 else 38f)) return i
        }
        return -1
    }

    /** true when a straight way from a to b goes through a name */
    fun crossesWords(ax: Float, ay: Float, bx: Float, by: Float): Boolean {
        for (r in quiet) for (k in 0..12) {
            val t = k / 12f
            if (r.contains(lerp(ax, bx, t), lerp(ay, by, t))) return true
        }
        return false
    }
}
