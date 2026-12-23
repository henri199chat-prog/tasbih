package com.ayman.galart.art

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils

class Fonts(val latin: Typeface, val latinBold: Typeface, val arabic: Typeface) {
    fun of(s: CharSequence): Typeface = if (s.any { it in '\u0600'..'\u06FF' }) arabic else latin
}

/** A short text measured once, so that drawing it is only drawing it. */
class Label(text: String, f: Fonts, max: Float, size: Float = 12f) {
    private val face = f.of(text)
    val size: Float
    val text: String
    val width: Float

    init {
        MEASURE.typeface = face; MEASURE.textSize = size
        val w = MEASURE.measureText(text)
        // a little smaller first, cut only then
        this.size = if (w > max) maxOf(size * max / w, size * 0.86f) else size
        MEASURE.textSize = this.size
        this.text = if (w > max) TextUtils.ellipsize(text, MEASURE, max, TextUtils.TruncateAt.END).toString() else text
        width = MEASURE.measureText(this.text)
    }

    /** its middle at [x],[y] (dp) */
    fun draw(c: Canvas, x: Float, y: Float, alpha: Float = 1f, color: Int = Pal.TEXT) {
        val p = PAINT
        p.typeface = face; p.textSize = size; p.color = color; p.alpha = (255 * alpha).toInt().coerceIn(0, 255)
        c.drawText(text, x, y - (p.ascent() + p.descent()) / 2, p)
    }

    private companion object {
        /** drawing is done on the main thread, measuring on any */
        val PAINT = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        val MEASURE get() = LOCAL.get()!!
        val LOCAL = object : ThreadLocal<TextPaint>() { override fun initialValue() = TextPaint(Paint.ANTI_ALIAS_FLAG) }
    }
}

/** One app as the art needs it. The icon comes when it is ready. */
class Tile(val name: String) {
    @Volatile var icon: android.graphics.Bitmap? = null
    var home: Label? = null
    var drawer: Label? = null
}
