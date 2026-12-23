package com.ayman.galart.art

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RuntimeShader
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The power awake: what moves. Everything here is a function of time and of numbers set from outside; drawing makes no
 * objects. The black power is drawn "on twos and threes" as animators do it: [STEP] new shapes a second, not 120 — it
 * looks like anime, and it costs a tenth.
 */
const val STEP = 12f

internal const val NOISE = """
float hash(float2 p) { p = fract(p * float2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
float noise(float2 p) {
    float2 i = floor(p); float2 f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + float2(1, 0)), f.x), mix(hash(i + float2(0, 1)), hash(i + float2(1, 1)), f.x), f.y);
}
"""

/** One arm of black power from a place to another: thick, eaten at its edges, held in a ragged red line, dropping cells. */
class AntiMagic(private val d: Float) {
    private val n = 12
    private val pts = FloatArray(n * 2)
    private val wid = FloatArray(n)
    private var x0 = 0f; private var y0 = 0f; private var x1 = 0f; private var y1 = 0f
    private val s = RuntimeShader("""
uniform float2 pts[12];
uniform float wid[12];
uniform float k;
uniform float seed;
uniform float e;
$NOISE
half4 main(float2 p) {
    float2 q = p / k;
    float d = 1e5;
    for (int i = 0; i < 11; i++) {
        float2 a = pts[i]; float2 ba = pts[i + 1] - a; float2 pa = q - a;
        float h = clamp(dot(pa, ba) / max(dot(ba, ba), 0.001), 0.0, 1.0);
        d = min(d, length(pa - ba * h) - mix(wid[i], wid[i + 1], h));
    }
    if (d > 60.0) return half4(0.0);
    float s = seed * 7.31;
    float n = noise(q * 0.17 + s) * 0.62 + noise(q * 0.47 - s) * 0.38;
    float f = d + (n - 0.5) * 9.5;
    f = max(f, (noise(q * 0.12 + s * 1.7 + 40.0) - 0.79) * 24.0);
    float cell = (0.86 - noise(q * 0.12 - s * 2.1)) * 30.0 + smoothstep(6.0, 40.0, d) * 34.0;
    f = min(f, cell + (n - 0.5) * 3.0);
    float edge = 1.0 - smoothstep(0.45, 1.35, abs(f));
    float body = 1.0 - smoothstep(-0.5, 0.3, f);
    float glow = exp(-max(f, 0.0) / 4.5) * 0.5 * (1.0 - body);
    half3 c = half3(0.93, 0.10, 0.14) * edge + half3(0.878, 0.063, 0.122) * glow;
    return half4(c * e, body * min(1.0, e * 1.8));
}""")
    private val paint = Paint().apply { shader = s }

    /** [grow] 0..1 = how far it has come from [ax],[ay]; [w] = its half width at the root (dp) */
    fun set(ax: Float, ay: Float, bx: Float, by: Float, w: Float, step: Int, grow: Float, e: Float, bend: Float = 0.16f) {
        val len = max(1f, hypot(bx - ax, by - ay))
        val nx = -(by - ay) / len; val ny = (bx - ax) / len
        val sway = (Noise.hash(1, step) - 0.5f) * 2 * bend * len
        x0 = 1e9f; y0 = 1e9f; x1 = -1e9f; y1 = -1e9f
        for (i in 0 until n) {
            val t = i / (n - 1f) * grow
            val o = sin(t * 3.1416f) * sway + (if (i == 0) 0f else (Noise.hash(i + 3, step) - 0.5f) * min(22f, len * 0.16f) * (1 - t * t))
            val x = lerp(ax, bx, t) + nx * o; val y = lerp(ay, by, t) + ny * o
            pts[i * 2] = x; pts[i * 2 + 1] = y
            wid[i] = w * (0.35f + 0.9f * Noise.hash(i + 40, step)) * (1 - t * 0.7f)
            x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y)
        }
        send(step, e)
    }

    /** an arm that lies along a circle, from angle [a0] over [sweep] (radians) */
    fun arc(cx: Float, cy: Float, r: Float, a0: Float, sweep: Float, w: Float, step: Int, e: Float) {
        x0 = 1e9f; y0 = 1e9f; x1 = -1e9f; y1 = -1e9f
        for (i in 0 until n) {
            val t = i / (n - 1f)
            val a = a0 + sweep * t
            val q = r + (Noise.hash(i, step) - 0.4f) * 11f
            val x = cx + q * kotlin.math.cos(a); val y = cy + q * sin(a)
            pts[i * 2] = x; pts[i * 2 + 1] = y
            wid[i] = w * sin(t * 3.1416f) * (0.4f + Noise.hash(i + 20, step))
            x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y)
        }
        send(step, e)
    }

    private fun send(step: Int, e: Float) {
        s.setFloatUniform("pts", pts); s.setFloatUniform("wid", wid)
        s.setFloatUniform("k", d); s.setFloatUniform("seed", (step % 97).toFloat()); s.setFloatUniform("e", e)
    }

    fun draw(c: Canvas) = c.drawRect((x0 - 62) * d, (y0 - 62) * d, (x1 + 62) * d, (y1 + 62) * d, paint)
}

/** The wound the power comes out of: fire with a black, eaten edge. */
class Burst(private val d: Float) {
    private val s = RuntimeShader("""
uniform float2 mid;
uniform float r;
uniform float k;
uniform float t;
uniform float seed;
uniform float e;
$NOISE
half4 main(float2 p) {
    float2 q = p / k - mid;
    float f = length(q * float2(1.12, 0.78) + float2(0.0, r * 0.16)) / r;
    float2 u = q * 0.075 + float2(seed * 3.7, t * 2.2 + seed);
    float n = noise(u) * 0.55 + noise(u * 2.3) * 0.3 + noise(u * 5.1) * 0.15;
    float v = 1.0 - f + (n - 0.5) * 1.25;
    float soot = smoothstep(0.02, 0.20, v);
    float fire = smoothstep(0.24, 0.46, v);
    half3 c = mix(half3(0.878, 0.063, 0.122), half3(1.0, 0.33, 0.22), smoothstep(0.45, 0.85, v));
    float glow = exp(-max(0.0, f - 0.5) * 2.4) * 0.38 * (1.0 - soot);
    return half4((c * fire + half3(0.878, 0.063, 0.122) * glow) * e, soot * 0.94 * min(1.0, e * 1.6));
}""")
    private val paint = Paint().apply { shader = s }
    private var x = 0f; private var y = 0f; private var r = 1f

    fun set(x: Float, y: Float, r: Float, t: Float, e: Float) {
        this.x = x; this.y = y; this.r = max(1f, r)
        s.setFloatUniform("mid", x, y); s.setFloatUniform("r", this.r); s.setFloatUniform("k", d); s.setFloatUniform("t", t)
        s.setFloatUniform("seed", ((t * STEP).toInt() % 53).toFloat() * 0.31f); s.setFloatUniform("e", e)
    }

    fun draw(c: Canvas) = c.drawRect((x - r * 3.2f) * d, (y - r * 3.2f) * d, (x + r * 3.2f) * d, (y + r * 3.2f) * d, paint)
}

/** The eye that opens when the phone does: a slit of light, then rings; the clock is its pupil. */
class Eye(private val d: Float) {
    private val s = RuntimeShader("""
uniform float2 mid;
uniform float k;
uniform float iris;    // radius of the eye
uniform float halo;    // radius of the ring that runs away from it
uniform float slit;    // half width of the slit
uniform float tall;    // half height of the slit
uniform float e;       // the light
uniform float fill;    // how much of the iris covers what is behind it
$NOISE
half4 main(float2 p) {
    float2 q = p / k - mid;
    float r = length(q);
    float in1 = 1.0 - smoothstep(iris - 0.8, iris + 0.8, r);
    float a = atan(q.y, q.x);
    float fib = noise(float2(a * 13.0, r * 0.035)) * 0.6 + noise(float2(a * 41.0, r * 0.02 + 9.0)) * 0.4;
    half3 c = half3(0.478, 0.027, 0.063) * in1 * (0.25 + 1.1 * fib * smoothstep(0.1, 1.0, r / max(iris, 1.0))) * fill;
    c += half3(0.95, 0.10, 0.15) * (exp(-abs(r - iris) / 1.5) + 0.35 * exp(-abs(r - iris) / 9.0));
    c += half3(0.878, 0.063, 0.122) * (0.9 * exp(-abs(r - halo) / 2.2) + 0.35 * exp(-abs(r - halo) / 14.0)) * smoothstep(620.0, 260.0, halo);
    float h = 1.0 - (q.y * q.y) / max(1.0, tall * tall);
    float sd = abs(q.x) - slit * max(0.0, h);
    float vis = smoothstep(0.0, 0.35, h);
    c += (half3(1.0, 0.62, 0.55) * (1.0 - smoothstep(-0.4, 0.5, sd)) + half3(1.0, 0.16, 0.18) * exp(-max(sd, 0.0) / 5.0) * 0.8) * vis;
    return half4(c * e, in1 * fill * 0.96);
}""")
    private val paint = Paint().apply { shader = s }

    fun draw(c: Canvas, w: Float, h: Float, x: Float, y: Float, iris: Float, halo: Float, slit: Float, tall: Float, e: Float, fill: Float) {
        s.setFloatUniform("mid", x, y); s.setFloatUniform("k", d); s.setFloatUniform("iris", iris); s.setFloatUniform("halo", halo)
        s.setFloatUniform("slit", slit); s.setFloatUniform("tall", tall); s.setFloatUniform("e", e); s.setFloatUniform("fill", fill)
        c.drawRect(0f, 0f, w * d, h * d, paint)
    }
}

/** What the power lifts from the ground: black splinters, and cells of it in their red line. They float up and turn. */
class Debris(private val w: Float, private val top: Float, private val bottom: Float, private val hole: P, private val holeR: Float, count: Int = 30, seed: Int = 3) {
    private class Bit(val x: Float, val y: Float, val z: Float, val spin: Float, val path: Path, val cell: Boolean)
    private val bits: List<Bit>

    init {
        val r = Rng(seed)
        bits = List(count) { i ->
            val cell = i % 5 < 2
            val z = r.f(0.35f, 1f)
            val q = (if (cell) r.f(3f, 7f) else r.f(1.4f, 6.5f)) * z
            val long = r.f(1f, 2.1f)
            Bit(r.f(0f, w), r.f(0f, 1f), z, r.f(-50f, 50f), Path().poly(List(if (cell) 9 else 5) { k ->
                val a = k * 6.283f / (if (cell) 9 else 5); val m = q * r.f(if (cell) 0.75f else 0.45f, 1.25f)
                P(m * kotlin.math.cos(a), m * long * sin(a))
            }), cell)
        }
    }

    fun draw(c: Canvas, t: Float, e: Float) {
        val h = bottom - top
        for (b in bits) {
            var y = b.y - t * 0.055f * (0.5f + b.z)
            y -= kotlin.math.floor(y)
            val px = b.x + 9f * sin(t * 0.7f + b.x); val py = top + y * h
            // never over the clock and the date
            val far = min(hypot(px - hole.x, py - hole.y) - holeR, max(abs(px - hole.x) - 78f, abs(py - hole.y - holeR - 20) - 16f))
            val a = min(1f, min(y / 0.12f, (1 - y) / 0.2f)) * min(1f, e * 1.4f) * smooth(0f, 14f, far)
            if (a <= 0.02f) continue
            val s = c.save()
            c.translate(px, py)
            c.rotate(b.spin * t + b.x)
            BLACK.alpha = (255 * a).toInt()
            c.drawPath(b.path, BLACK)
            if (b.cell) { LINE.alpha = (255 * a).toInt(); c.drawPath(b.path, LINE) }
            c.restoreToCount(s)
        }
    }

    private companion object {
        val BLACK = fill(0xFF040304.toInt())
        val LINE = line(Pal.CRIMSON, 1.1f)
    }
}
