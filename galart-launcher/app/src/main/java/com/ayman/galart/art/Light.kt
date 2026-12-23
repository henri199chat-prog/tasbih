package com.ayman.galart.art

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import kotlin.math.max

/**
 * A light map: where light CAN be, baked once. Red = the vein itself, green = the glow near it, blue = the wide one.
 * Nothing is ever redrawn to make it brighter: a shader multiplies it by the energy.
 */
object LightMap {
    /** three passes of a box: as good as a gaussian, and only additions */
    fun blur(a: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        var s = a.copyOf()
        var d = FloatArray(a.size)
        repeat(3) {
            box(s, d, w, h, r); val t = s; s = d; d = t
            boxV(s, d, w, h, r); val u = s; s = d; d = u
        }
        return s
    }

    private fun box(s: FloatArray, d: FloatArray, w: Int, h: Int, r: Int) {
        val k = 1f / (2 * r + 1)
        for (y in 0 until h) {
            val o = y * w
            var sum = 0f
            for (x in -r..r) sum += s[o + x.coerceIn(0, w - 1)]
            for (x in 0 until w) { d[o + x] = sum * k; sum += s[o + minOf(w - 1, x + r + 1)] - s[o + max(0, x - r)] }
        }
    }

    private fun boxV(s: FloatArray, d: FloatArray, w: Int, h: Int, r: Int) {
        val k = 1f / (2 * r + 1)
        for (x in 0 until w) {
            var sum = 0f
            for (y in -r..r) sum += s[y.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) { d[y * w + x] = sum * k; sum += s[minOf(h - 1, y + r + 1) * w + x] - s[max(0, y - r) * w + x] }
        }
    }

    /**
     * Bakes what [draw] paints in white (in dp) into a light map of [pw] x [ph] pixels; [quiet] are places where no
     * light may ever be: behind words.
     */
    fun bake(pw: Int, ph: Int, density: Float, quiet: List<RectF> = emptyList(), near: Float = 1f, wide: Float = 1f, sky: Bitmap? = null, embers: Bitmap? = null, draw: Canvas.() -> Unit): Bitmap {
        val full = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        Canvas(full).apply { scale(density, density); draw() }
        if (quiet.isNotEmpty()) Canvas(full).apply {
            scale(density, density)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { blendMode = android.graphics.BlendMode.DST_OUT; maskFilter = android.graphics.BlurMaskFilter(5f, android.graphics.BlurMaskFilter.Blur.NORMAL) }
            quiet.forEach { drawRoundRect(it, 3f, 3f, p); drawRoundRect(it, 3f, 3f, p) }
        }
        val q = 4
        val sw = (pw + q - 1) / q
        val sh = (ph + q - 1) / q
        val px = IntArray(pw * ph)
        full.getPixels(px, 0, pw, 0, 0, pw, ph)
        val small = FloatArray(sw * sh)
        for (y in 0 until ph) for (x in 0 until pw) small[(y / q) * sw + x / q] += (px[y * pw + x] ushr 24) / (255f * q * q)
        val g = blur(small, sw, sh, max(1, (1.6f * density / q).toInt()))
        val b = blur(small, sw, sh, max(2, (8f * density / q).toInt()))
        val mask = FloatArray(sw * sh) { 1f }
        for (r in quiet) for (y in 0 until sh) for (x in 0 until sw) {
            val dx = max(0f, max(r.left - x * q / density, x * q / density - r.right))
            val dy = max(0f, max(r.top - y * q / density, y * q / density - r.bottom))
            val far = kotlin.math.hypot(dx, dy)
            if (far > 40f) continue
            // round a long line of words the fire ends as fire does, not along a box
            val soft = if (r.width() > 120 && r.height() < 40) 14f + 24f * Noise.cloud(x * q / density / 26f, y * q / density / 26f, 5) else 9f
            mask[y * sw + x] = minOf(mask[y * sw + x], smooth(0f, soft, far))
        }
        fun at(a: FloatArray, fx: Float, fy: Float): Float {
            val x = fx.coerceIn(0f, sw - 1.001f); val y = fy.coerceIn(0f, sh - 1.001f)
            val i = x.toInt(); val j = y.toInt(); val u = x - i; val v = y - j
            val o = j * sw + i
            val i1 = if (i + 1 < sw) 1 else 0
            val j1 = if (j + 1 < sh) sw else 0
            return lerp(lerp(a[o], a[o + i1], u), lerp(a[o + j1], a[o + i1 + j1], u), v)
        }
        for (i in g.indices) { g[i] *= mask[i]; b[i] *= mask[i] }
        // what glows by itself in a picture ([embers]: opaque = burns)
        if (embers != null) {
            val o = Bitmap.createScaledBitmap(embers, sw, sh, true)
            val sp = IntArray(sw * sh)
            o.getPixels(sp, 0, sw, 0, 0, sw, sh)
            val raw = FloatArray(sw * sh) { (sp[it] ushr 24) / 255f }
            val big = blur(raw, sw, sh, max(2, (9f * density / q).toInt()))
            for (i in sp.indices) {
                val v = raw[i] * mask[i]
                g[i] = max(g[i], v * 0.62f / 2.6f / near)
                b[i] = max(b[i], smooth(0.12f, 0.6f, big[i]) * mask[i] * 0.9f / 7f / wide)
            }
        }
        // where the sky is open, smoke waits for the light ([sky] = opaque where something stands before it)
        if (sky != null) {
            val o = Bitmap.createScaledBitmap(sky, sw, sh, true)
            val sp = IntArray(sw * sh)
            o.getPixels(sp, 0, sw, 0, 0, sw, sh)
            for (y in 0 until sh) for (x in 0 until sw) {
                val i = y * sw + x
                val open = (1 - (sp[i] ushr 24) / 255f) * mask[i]
                if (open <= 0f) continue
                val fx = x * q / density; val fy = y * q / density
                val warp = Noise.cloud(fx / 90f, fy / 90f, 3)
                val c = smooth(0.34f, 0.72f, Noise.cloud(fx / 74f + warp * 1.9f, fy / 58f - warp, 9))
                g[i] = max(g[i], open * (0.06f + 0.34f * c * c) / 2.6f / near)
                b[i] = max(b[i], open * (0.10f + 0.9f * c) / 7f / wide)
            }
        }
        for (y in 0 until ph) for (x in 0 until pw) {
            val o = y * pw + x
            val fx = (x + 0.5f) / q - 0.5f
            val fy = (y + 0.5f) / q - 0.5f
            val gv = (at(g, fx, fy) * 2.6f * near).coerceIn(0f, 1f)
            val bv = (at(b, fx, fy) * 7f * wide).coerceIn(0f, 1f)
            px[o] = (0xFF shl 24) or (((px[o] ushr 24)) shl 16) or ((gv * 255).toInt() shl 8) or (bv * 255).toInt()
        }
        full.setPixels(px, 0, pw, 0, 0, pw, ph)
        return full
    }
}

/** The one light of the app: energy in, colour out. Shared by the armor, the orbs, the ring and the cloak. */
private const val RAMP = """
half3 fire(float v) {
    half3 a = half3(0.478, 0.027, 0.063);
    half3 b = half3(0.878, 0.063, 0.122);
    half3 c = half3(1.0, 0.290, 0.239);
    float x = clamp(v, 0.0, 1.35);
    return x < 0.45 ? a * (x / 0.45) : (x < 0.85 ? mix(a, b, (x - 0.45) / 0.4) : mix(b, c, min(1.0, (x - 0.85) / 0.35)));
}
half3 lit(float3 l, float e) {
    float k = e <= 0.001 ? 0.0 : 0.13 + 1.04 * pow(e, 0.8);
    float over = max(0.0, e - 0.6) * 2.5;
    half3 o = fire(l.r * k);
    o = max(o, fire(l.g * k * 0.80) * smoothstep(0.02, 0.5, e));
    o += half3(0.42, 0.018, 0.04) * l.b * pow(e, 1.25) * 0.9;
    return o + half3(1.0, 0.29, 0.24) * l.r * l.g * over * 0.10;
}
"""

/** The same light on the CPU, for what is baked with it: [l] is a pixel of a light map; answers r, g, b in 0..255 packed. */
object Glow {
    private val A = floatArrayOf(0.478f, 0.027f, 0.063f)
    private val B = floatArrayOf(0.878f, 0.063f, 0.122f)
    private val C = floatArrayOf(1f, 0.290f, 0.239f)

    private fun fire(v: Float, i: Int): Float {
        val x = v.coerceIn(0f, 1.35f)
        return if (x < 0.45f) A[i] * (x / 0.45f) else if (x < 0.85f) lerp(A[i], B[i], (x - 0.45f) / 0.4f) else lerp(B[i], C[i], minOf(1f, (x - 0.85f) / 0.35f))
    }

    fun lit(l: Int, e: Float, i: Int): Float {
        val r = ((l shr 16) and 255) / 255f; val g = ((l shr 8) and 255) / 255f; val b = (l and 255) / 255f
        val k = if (e <= 0.001f) 0f else 0.13f + 1.04f * Math.pow(e.toDouble(), 0.8).toFloat()
        val wide = when (i) { 0 -> 0.42f; 1 -> 0.018f; else -> 0.04f }
        return max(fire(r * k, i), fire(g * k * 0.8f, i) * smooth(0.02f, 0.5f, e)) + wide * b * Math.pow(e.toDouble(), 1.25).toFloat() * 0.9f
    }

    /** [body] with the light of [light] at energy [e] on it, once and for all: for a black ground */
    fun onto(body: Bitmap, light: Bitmap, e: Float): Bitmap {
        val w = body.width; val h = body.height
        val p = IntArray(w * h); val q = IntArray(w * h)
        body.getPixels(p, 0, w, 0, 0, w, h); light.getPixels(q, 0, w, 0, 0, w, h)
        for (i in p.indices) {
            val a = (p[i] ushr 24) / 255f
            val r = ((p[i] shr 16) and 255) / 255f * a + lit(q[i], e, 0)
            val g = ((p[i] shr 8) and 255) / 255f * a + lit(q[i], e, 1)
            val b = (p[i] and 255) / 255f * a + lit(q[i], e, 2)
            val o = maxOf(a, r, maxOf(g, b)).coerceIn(0f, 1f)
            if (o <= 0f) { p[i] = 0; continue }
            fun c(v: Float) = (v / o * 255).toInt().coerceIn(0, 255)
            p[i] = ((o * 255).toInt() shl 24) or (c(r) shl 16) or (c(g) shl 8) or c(b)
        }
        return Bitmap.createBitmap(p, w, h, Bitmap.Config.ARGB_8888)
    }
}

/** The armor and the light in its cracks, in one pass over the screen. */
class ArmorShader(base: Bitmap, light: Bitmap) {
    private val s = RuntimeShader("""
uniform shader steel;
uniform shader veins;
uniform float2 par;      // tilt, px: the world lies deeper than the clock and the apps
uniform float rest;      // the sealed energy
uniform float3 touch;    // finger x, y and how far its energy has come (px)
uniform float touchE;
uniform float3 wave;     // a front that travels: centre x, y and its radius (px)
uniform float2 waveE;    // energy at the front, and behind it
uniform float2 rise;     // charging: height of the wave (px) and its energy
uniform float t;         // seconds, while it lives
uniform float live;      // how much what burns moves
uniform float black;     // the instant of a blow: all colour gone but the light
uniform float px;        // pixels in a dp
uniform float ground;    // below this nothing sways (px)
uniform float dim;       // how far the armor sinks behind the drawer
$RAMP
$NOISE
half4 main(float2 p) {
    float2 w = p + par;
    float3 l = veins.eval(w).rgb;
    float2 q = w;
    float flick = 1.0;
    if (live > 0.0) {
        // only what burns moves: it is pushed about by air that rises
        float2 u = p / px;
        float a = noise(u * 0.022 + float2(0.0, t * 0.85)) + 0.5 * noise(u * 0.06 + float2(3.0, t * 1.7));
        float c = noise(u * 0.022 + float2(17.0, t * 0.75)) + 0.5 * noise(u * 0.06 + float2(9.0, t * 1.9));
        float m = smoothstep(0.12, 0.75, l.b) * live * (1.0 - smoothstep(ground - 60.0, ground, p.y));
        q += float2(a - 0.75, (c - 0.75) * 1.5 + 0.12) * 15.0 * px * m;
        flick = 1.0 + (noise(u * 0.018 + float2(5.0, t * 1.3)) - 0.42) * 1.5 * live;
        l = mix(l, veins.eval(q).rgb, m);
    }
    float3 b = steel.eval(q).rgb;
    float e = rest;
    float seen = 1.0;
    if (touchE > 0.0) {
        float d = distance(p, touch.xy) / max(1.0, touch.z);
        e = max(e, rest + touchE * (1.0 - smoothstep(0.25, 1.0, d)));
    }
    if (wave.z > 0.0) {
        float d = (distance(p, wave.xy) - wave.z) / px;
        float front = exp(-d * d / 660.0);
        seen = 1.0 - smoothstep(-68.0, 25.0, d);
        e = d > 0.0 ? waveE.x * front : max(waveE.y, waveE.x * exp(d / 117.0));
    }
    if (rise.y > 0.0) {
        float d = (p.y - rise.x) / (78.0 * px);
        e = max(e, rise.y * exp(-d * d));
    }
    e *= flick;
    b = mix(b, float3(dot(b, float3(0.3, 0.5, 0.2)) * 0.22), black);
    e *= 1.0 - 0.85 * black;
    // light falls on the steel beside it: the plates are seen only where there is something to see them by
    half3 o = half3(b) * seen * (1.0 + half3(5.0, 0.5, 0.7) * l.b * pow(e, 1.1));
    o += lit(l, e);
    return half4(o * dim, 1.0);
}""")
    val paint = Paint().apply { shader = s }

    init {
        s.setInputShader("steel", BitmapShader(base, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR))
        s.setInputBuffer("veins", BitmapShader(light, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR })
        rest(0.1f); touch(0f, 0f, 1f, 0f); wave(0f, 0f, 0f, 0f, 0f); rise(0f, 0f); dim(1f); live(0f, 0f, 0f, 1f); parallax(0f, 0f)
    }

    fun rest(e: Float) = s.setFloatUniform("rest", e)
    fun touch(x: Float, y: Float, r: Float, e: Float) { s.setFloatUniform("touch", x, y, r); s.setFloatUniform("touchE", e) }
    fun wave(x: Float, y: Float, r: Float, front: Float, behind: Float) { s.setFloatUniform("wave", x, y, r); s.setFloatUniform("waveE", front, behind) }
    fun rise(y: Float, e: Float) = s.setFloatUniform("rise", y, e)
    fun live(t: Float, amount: Float, black: Float, density: Float, ground: Float = 0f) { s.setFloatUniform("ground", ground); s.setFloatUniform("t", t); s.setFloatUniform("live", amount); s.setFloatUniform("black", black); s.setFloatUniform("px", density) }
    fun dim(d: Float) = s.setFloatUniform("dim", d)
    fun parallax(x: Float, y: Float) = s.setFloatUniform("par", x, y)
}

/** A light map on its own (an orb's rim, the ring, the cloak's edge), added over what is there. */
class GlowShader(light: Bitmap) {
    private val s = RuntimeShader("""
uniform shader veins;
uniform float energy;
uniform float upTo;   // the ring: its alpha-free fourth value is the angle; 2 = all of it
uniform float2 mid;
$RAMP
half4 main(float2 p) {
    float3 l = veins.eval(p).rgb;
    float k = 1.0;
    if (upTo < 1.5) {
        float2 d = p - mid;
        float a = atan(d.x, -d.y) / 6.2831853;
        a = a < 0.0 ? a + 1.0 : a;
        float slant = (length(d) / mid.x - 0.76) * 0.10;
        k = 1.0 - smoothstep(upTo - 0.002, upTo + 0.001, a + slant);
        k *= a > 0.5 ? 1.0 : smoothstep(0.0, 0.002, a + slant - 0.004);
    }
    float soft = upTo < 1.5 ? 0.35 + 0.65 * k : 1.0;
    half3 o = lit(float3(l.r * k, l.g * k, l.b * k * soft), energy);
    return half4(o, 0.0);
}""")
    val paint = Paint().apply { shader = s }

    init {
        s.setInputBuffer("veins", BitmapShader(light, Shader.TileMode.DECAL, Shader.TileMode.DECAL).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR })
        s.setFloatUniform("mid", light.width / 2f, light.height / 2f)
        set(0.1f)
    }

    fun set(e: Float, upTo: Float = 2f) { s.setFloatUniform("energy", e); s.setFloatUniform("upTo", upTo) }
}
