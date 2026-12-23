package com.ayman.galart

import com.ayman.galart.art.AntiMagic
import com.ayman.galart.art.Burst
import com.ayman.galart.art.HomeState
import com.ayman.galart.art.Layout
import com.ayman.galart.art.Noise
import com.ayman.galart.art.STEP
import com.ayman.galart.art.lerp
import com.ayman.galart.art.smooth
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The one ENERGY of the launcher. Things happen to it ([wake], [touch], [launch], [charge], [minute]); [step] moves it on
 * and answers whether there is anything left to draw. It is alive after a wake or a touch, for [HOLD] seconds; then it
 * goes to sleep in [CALM] more, and from then on nothing is drawn at all.
 */
class Power(private val l: Layout) {
    enum class Level { FULL, REDUCED, OFF }

    var level = Level.FULL
        set(v) { field = v; if (v != Level.FULL) { live = 0f }; if (v == Level.OFF) still() }
    var charging = false
        private set
    var low = false

    var live = 0f; private set
    var time = 0f; private set
    private var idle = 1e6f
    private var hold = HOLD
    private var wakeT = OUT
    private var launchT = OUT
    private var chargeT = OUT
    private var minuteT = OUT
    private var down = false
    private var held = 0f
    private var free = OUT
    private var x = 0f; private var y = 0f
    var launched = -1; private set
    private var lx = 0f; private var ly = 0f

    /** 0..1: how far the eye has opened and gone; under 0 = there is none */
    val eye: Float get() = if (wakeT == OUT) -1f else wakeT * SPEED
    /** how far the two halves of the screen stand apart (0..1) */
    val cut: Float get() = if (launchT == OUT) 0f else smooth(0.03f, 0.16f, launchT) * (1 - smooth(HEAL, HEAL + 0.2f, launchT))
    val awakening get() = wakeT != OUT
    /** nothing but the slow fire moves: half the frames are enough */
    val quiet get() = wakeT == OUT && launchT == OUT && chargeT == OUT && minuteT == OUT && !down && free == OUT

    fun poke(seconds: Float = HOLD) { idle = 0f; hold = seconds }
    fun wake() { if (level == Level.OFF) return; still(); wakeT = 0f; poke() }
    fun touch(x: Float, y: Float) { this.x = x; this.y = y; down = true; held = 0f; free = OUT; poke(); if (wakeT != OUT && wakeT * SPEED < 1.0f) wakeT = maxOf(wakeT, 1.0f / SPEED) }
    fun move(x: Float, y: Float) { this.x = x; this.y = y }
    /** the finger is gone, or does something else now */
    fun release() { if (!down) return; down = false; free = 0f; if (level == Level.OFF) free = OUT }
    fun launch(i: Int, x: Float, y: Float) { release(); if (level == Level.OFF) return; launched = i; lx = x; ly = y; launchT = 0f; poke() }
    fun charge(on: Boolean) { if (on && !charging && level != Level.OFF) { chargeT = 0f; poke(CHARGE_HOLD) }; charging = on }
    /** it already hangs on the cable: known, not celebrated */
    fun plugged(on: Boolean) { charging = on }
    fun minute() { if (level != Level.OFF) minuteT = 0f }

    /** everything ends now (hidden, or it may not move) */
    fun still() { wakeT = OUT; launchT = OUT; chargeT = OUT; minuteT = OUT; down = false; free = OUT; live = 0f; time = 0f; idle = 1e6f; launched = -1 }

    fun step(dt: Float): Boolean {
        if (level == Level.OFF) { still(); return false }
        fun on(t: Float, end: Float) = if (t == OUT) OUT else if (t + dt >= end) OUT else t + dt
        wakeT = on(wakeT, WAKE)
        launchT = on(launchT, HEAL + 0.25f); if (launchT == OUT) launched = -1
        chargeT = on(chargeT, 0.8f)
        minuteT = on(minuteT, 1.1f)
        free = on(free, COOL)
        if (down) { held += dt; idle = 0f } else idle += dt
        val want = if (level == Level.FULL && idle < hold) 1f else 0f
        live = if (want > live) minOf(1f, live + dt * 2.5f) else maxOf(want, live - dt / CALM)
        // asleep nothing moves, so the clock of the fire can start again unseen
        time = if (live > 0f) time + dt else 0f
        return live > 0f || down || !quiet || idle < hold && level == Level.FULL
    }

    /** the light of the finger, 0..1 */
    val finger: Float get() = when { down -> smooth(0f, 0.12f, held); free != OUT -> 1 - smooth(0f, COOL, free); else -> 0f }

    /** writes the frame into [s]; [there] tells which orbs exist */
    fun frame(s: HomeState, arms: List<AntiMagic>, burst: Burst, there: BooleanArray) {
        val m = l.w / 2
        val full = level == Level.FULL
        val step = (time * STEP).toInt()
        s.arms.clear(); s.burst = null; s.black = 0f; s.waveR = 0f; s.touchE = 0f; s.riseE = 0f; s.clockIn = 1f; s.ringShown = 1f; s.boltE = 0f; s.embersE = 0f
        s.rest = if (low) 0.045f else 0.1f
        s.ringLight = if (low) 0.5f else 1f
        if (charging) s.rest += 0.05f * live * (0.5f - 0.5f * cos(time * 1.4f))
        s.time = time
        s.live = 0.75f * live * (if (low) 0.5f else 1f)
        s.debrisE = 0.8f * live
        for (i in 0 until 12) { s.orbE[i] = s.rest; s.orbIn[i] = 1f }
        s.turn = if (minuteT == OUT) 1f else smooth(0f, 0.22f, minuteT)
        s.heal = if (minuteT == OUT) 0f else smooth(0f, 0.12f, minuteT) * (1 - smooth(0.3f, 1.1f, minuteT))

        if (chargeT != OUT) {
            val t = chargeT / 0.7f
            s.riseY = lerp(l.h + 90, -120f, t); s.riseE = 1f
            for (i in 0 until 12) { val p = spot(i); s.orbE[i] = maxOf(s.orbE[i], 1 - smooth(0f, 130f, kotlin.math.abs(p.y - s.riseY))) }
        }

        // now and then an arm of the power crawls round the clock
        if (full && live > 0.6f && wakeT == OUT && launchT == OUT && !low) {
            val k = step / 5
            if (k % 3 == 1) { arms[4].arc(m, l.ringY, l.ringR + 17, Noise.hash(k, 5) * 6.28f + (step % 5) * 0.16f, 0.5f + 0.5f * Noise.hash(k, 6), 6f, step, 0.85f * smooth(0.6f, 0.9f, live)); s.arms.add(arms[4]) }
        }

        val e = finger
        if (e > 0f) {
            s.touchX = x; s.touchY = y
            s.touchR = lerp(40f, 260f, if (down) smooth(0f, 0.35f, held) else 1f); s.touchE = 0.62f * e
            for (i in 0 until 12) { val p = spot(i); s.orbE[i] = maxOf(s.orbE[i], 0.1f + 0.72f * e * (1 - smooth(70f, 230f, hypot(p.x - x, p.y - y)))) }
            if (full && e > 0.03f) {
                burst.set(x, y, 42f * (if (down) smooth(0f, 0.15f, held) else 1f) * (0.35f + 0.65f * e), time, e); s.burst = burst
                if (down || free < 0.45f) reach(s, arms, step, e, there)
            }
            s.live = minOf(1.25f, s.live + 0.5f * e * live)
        }

        if (wakeT != OUT) awaken(s, wakeT * SPEED)

        if (launchT != OUT) {
            val c = launchT
            val fade = 1 - smooth(HEAL, HEAL + 0.25f, c)
            s.black = if (full && c < 0.045f) 1f else 0f
            s.touchX = lx; s.touchY = ly; s.touchR = 420f; s.touchE = (if (s.black > 0f) 0.1f else 0.9f) * fade
            for (i in 0 until 12) s.orbE[i] = lerp(s.rest, if (i == launched) 1f else 0.35f, fade)
            if (full) {
                burst.set(lx, ly, 40f * smooth(0f, 0.12f, c) * fade, time, fade); s.burst = burst
                s.arms.clear()
                if (c < 0.4f) for (k in 0 until 3) { val q = Noise.hash(k + step, 3) * 6.28f; arms[k].set(lx, ly, lx + 170 * cos(q), ly + 170 * sin(q), 12f, step * 3 + k, 1f, 1f, 0.3f); s.arms.add(arms[k]) }
            }
        }
    }

    /** black arms from the finger to the nearest orbs it can reach without going over a word, and one that finds nothing */
    private fun reach(s: HomeState, arms: List<AntiMagic>, step: Int, e: Float, there: BooleanArray) {
        val g = if (down) held else 1f
        var used = 0
        var after = 0f
        while (used < 3) {
            var best = -1; var at = 1e9f
            for (i in 0 until 12) { if (!there[i]) continue; val p = spot(i); val q = hypot(p.x - x, p.y - y); if (q > after && q < at) { at = q; best = i } }
            if (best < 0 || at > 250f) break
            after = at
            if (at < 44f) continue
            val o = spot(best)
            val bx = o.x + (x - o.x) / at * 26; val by = o.y + (y - o.y) / at * 26
            if (l.crossesWords(x, y, bx, by)) { if (after > 249f) break; continue }
            val k = used++
            if ((step + k) % 4 == 3) continue
            arms[k].set(x, y, bx, by, if (k == 0) 11f else 7.5f, step * 3 + k, smooth(0f, 0.2f, g - 0.05f * k), minOf(1f, e * 1.3f)); s.arms.add(arms[k])
        }
        if (down && step % 3 != 0) {
            val w = Noise.hash(step, 9) * 6.28f
            val bx = x + 120 * cos(w); val by = y - 60 + 90 * sin(w)
            if (!l.crossesWords(x, y, bx, by)) { arms[3].set(x, y, bx, by, 9f, step * 5 + 1, 1f, e, 0.4f); s.arms.add(arms[3]) }
        }
    }

    /** the eye opens, a front of light runs out of it, and what it passes is there */
    private fun awaken(s: HomeState, u: Float) {
        val front = if (u < 0.5f) 0.01f else 40f + 900f * smooth(0.5f, 1.25f, u)
        val end = smooth(1.05f, 1.35f, u)
        s.arms.clear(); s.burst = null
        s.rest = lerp(0f, s.rest, end)
        s.waveR = front; s.waveFront = if (u < 0.5f) 0f else 1f; s.waveBehind = lerp(0.75f, 0.1f, smooth(0.85f, 1.35f, u))
        s.clockIn = smooth(0.62f, 0.9f, u); s.ringShown = smooth(0.55f, 1f, u)
        s.debrisE *= smooth(0.9f, 1.35f, u); s.live *= smooth(0.6f, 1f, u)
        for (i in 0 until 12) {
            val p = spot(i); val q = hypot(p.x - l.w / 2, p.y - l.ringY)
            s.orbIn[i] = 1 - smooth(front - 60, front, q)
            s.orbE[i] = s.orbIn[i] * lerp(0.1f, 1f, smooth(front - 420, front - 40, q))
        }
    }

    private fun spot(i: Int) = if (i < 8) l.favorites[i] else l.dock[i - 8]

    companion object {
        const val HOLD = 4f
        const val CALM = 2.2f
        const val COOL = 1.5f
        const val CHARGE_HOLD = 14f
        /** the choreography of the eye was made in a film of 1.35 s; here it takes under one, and all orbs are lit by 0.75 */
        private const val SPEED = 1.5f
        private const val WAKE = 1.35f / SPEED
        private const val HEAL = 0.55f
        private const val OUT = -1f
    }
}

/** The drawer's edge: under the finger it goes where the finger goes, free it swings to its place. Positions in dp. */
class Spring(var at: Float) {
    var v = 0f
    var to = at
    var moving = false; private set

    fun hold(x: Float) { at = x; v = 0f; moving = false }
    fun go(x: Float, speed: Float) { to = x; v = speed.coerceIn(-6000f, 6000f); moving = true }
    fun jump(x: Float) { at = x; to = x; v = 0f; moving = false }

    fun step(dt: Float): Boolean {
        if (!moving) return false
        var left = dt
        while (left > 0f) {
            val h = minOf(left, 1 / 240f); left -= h
            v += (-STIFF * (at - to) - DAMP * v) * h
            at += v * h
        }
        if (kotlin.math.abs(at - to) < 0.4f && kotlin.math.abs(v) < 12f) jump(to)
        return moving
    }

    private companion object { const val STIFF = 420f; const val DAMP = 34f /* a little under critical (41): one small swing */ }
}
