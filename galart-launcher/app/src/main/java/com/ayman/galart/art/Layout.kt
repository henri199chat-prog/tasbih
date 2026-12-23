package com.ayman.galart.art

/** Where everything is on Home, in dp. */
class Layout(val w: Float, val h: Float, val top: Float = 34f, val bottom: Float = 24f) {
    val ringR = 100f
    val ringY = top + ringR + 46f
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
}
