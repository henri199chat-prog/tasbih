package com.ayman.galart.art

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** The only colours of the app. Everything on screen is one of these, or a step between two of them. */
object Pal {
    const val BG = 0xFF050505.toInt()
    const val PLATE = 0xFF15151A.toInt()
    const val EDGE = 0xFF5A5A66.toInt()
    const val CRIMSON = 0xFFE0101F.toInt()
    const val HOT = 0xFFFF4A3D.toInt()
    const val DARK_RED = 0xFF7A0710.toInt()
    const val TEXT = 0xFFECECEC.toInt()

    fun mix(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        fun c(x: Int, y: Int) = (x + (y - x) * k).toInt()
        return Color.rgb(c(Color.red(a), Color.red(b)), c(Color.green(a), Color.green(b)), c(Color.blue(a), Color.blue(b)))
    }

    fun alpha(c: Int, a: Float): Int = (c and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)
}

class P(val x: Float, val y: Float)

/** Repeatable randomness: the same seed is always the same armor, so what was baked once stays true. */
class Rng(seed: Int) {
    private val r = java.util.SplittableRandom(seed.toLong() * 7919 + 13)
    fun f(): Float = r.nextDouble().toFloat()
    fun f(a: Float, b: Float): Float = a + (b - a) * f()
    fun i(n: Int): Int = r.nextInt(n)
    fun sign(): Float = if (r.nextBoolean()) 1f else -1f
}

object Noise {
    fun hash(i: Int, s: Int): Float = h(i, s * 131 + 7)

    private fun h(i: Int, s: Int): Float {
        var x = i * 374761393 + s * 668265263
        x = (x xor (x ushr 13)) * 1274126177
        return ((x xor (x ushr 16)) and 0xFFFFFF) / 16777215f
    }

    /** clouds: 2-D noise in five octaves, 0..1 */
    fun cloud(x: Float, y: Float, s: Int): Float {
        var v = 0f; var a = 0.5f; var fx = x; var fy = y
        repeat(5) { o -> v += a * cell(fx, fy, s + o * 31); a *= 0.5f; val t = fx * 1.6f + fy * 1.2f; fy = -fx * 1.2f + fy * 1.6f; fx = t }
        return v
    }

    private fun cell(x: Float, y: Float, s: Int): Float {
        val ix = floor(x).toInt(); val iy = floor(y).toInt()
        val u = x - ix; val v = y - iy
        val a = u * u * (3 - 2 * u); val b = v * v * (3 - 2 * v)
        fun q(i: Int, j: Int) = h(ix + i + (iy + j) * 5273, s)
        return lerp(lerp(q(0, 0), q(1, 0), a), lerp(q(0, 1), q(1, 1), a), b)
    }

    /** smooth 1-D noise 0..1 that repeats every [period] */
    fun ring(t: Float, period: Int, s: Int): Float {
        val fl = floor(t)
        val i = fl.toInt()
        val f = t - fl
        val u = f * f * (3 - 2 * f)
        val a = h(Math.floorMod(i, period), s)
        val b = h(Math.floorMod(i + 1, period), s)
        return a + (b - a) * u
    }
}

fun smooth(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

fun Path.poly(pts: List<P>): Path {
    pts.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
    close()
    return this
}

/** A line that is [w0] wide at its start and [w1] at its end: how every sharp thing here is drawn. */
fun Path.taper(pts: List<P>, w0: Float, w1: Float): Path {
    if (pts.size < 2) return this
    val n = pts.size
    val left = ArrayList<P>(n)
    val right = ArrayList<P>(n)
    var len = 0f
    for (i in 1 until n) len += hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
    var run = 0f
    for (i in 0 until n) {
        if (i > 0) run += hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
        val a = pts[max(0, i - 1)]
        val b = pts[min(n - 1, i + 1)]
        val dx = b.x - a.x
        val dy = b.y - a.y
        val d = max(1e-4f, hypot(dx, dy))
        val w = lerp(w0, w1, if (len > 0) run / len else 0f) / 2
        left.add(P(pts[i].x - dy / d * w, pts[i].y + dx / d * w))
        right.add(P(pts[i].x + dy / d * w, pts[i].y - dx / d * w))
    }
    right.reverse()
    return poly(left + right)
}

/** Razor-thin at both ends, [w] wide where it is widest (at [at] of its way). */
fun Path.blade(pts: List<P>, w: Float, at: Float = 0.3f, tip: Float = 0f): Path {
    if (pts.size < 2) return this
    val n = pts.size
    val run = FloatArray(n)
    for (i in 1 until n) run[i] = run[i - 1] + hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
    val len = max(run[n - 1], 1e-3f)
    val left = ArrayList<P>(n)
    val right = ArrayList<P>(n)
    for (i in 0 until n) {
        val a = pts[max(0, i - 1)]
        val b = pts[min(n - 1, i + 1)]
        val d = max(1e-4f, hypot(b.x - a.x, b.y - a.y))
        val t = run[i] / len
        val k = (tip + (w - tip) * (if (t < at) 0.35f + 0.65f * t / at else (1 - t) / (1 - at))) / 2
        left.add(P(pts[i].x - (b.y - a.y) / d * k, pts[i].y + (b.x - a.x) / d * k))
        right.add(P(pts[i].x + (b.y - a.y) / d * k, pts[i].y - (b.x - a.x) / d * k))
    }
    right.reverse()
    return poly(left + right)
}

fun fill(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
fun line(color: Int, w: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = w }

inline fun Canvas.saved(block: Canvas.() -> Unit) { val s = save(); block(); restoreToCount(s) }
