package com.ayman.galart

import com.ayman.galart.art.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

/**
 * A film of the power awake, drawn by the app's own code: GALART_DEMO="from-to" (frames, 24 a second) and GALART_PICTURE.
 * Not a recording of a phone: the choreography here is what stage 2 will drive with real touches.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class DemoPart(private val part: Int) {
    @Test fun film() {
        val range = System.getenv("GALART_DEMO")
        val pic = System.getenv("GALART_PICTURE")
        assumeTrue("only when asked", range != null && pic != null)
        val d = 1.875f
        val kit = Shots()
        val l = Layout(384f, 832f)
        val f = kit.fonts()
        val home = HomeScene(l, d, f, kit.home, "21:47", "الأربعاء 23 ديسمبر", 0.72f, Backdrop.Picture(android.graphics.BitmapFactory.decodeFile(pic)))
        val drawer = DrawerScene(l, d, f, kit.all, "ابحث عن تطبيق", "ابتثجحخدذرزسشصضطظعغفقكلمنهوي")
        val spots = l.favorites + l.dock
        val s = HomeState().apply { debris = Debris(l.w, 20f, l.favY(0) + 6, P(l.w / 2, l.ringY), l.ringR + 18) }
        val arms = List(5) { AntiMagic(d) }
        val burst = Burst(d)
        val eye = Eye(d)
        val m = l.w / 2
        val tap = l.favorites[2]
        val slash = Slash(tap.x, tap.y, l.w, l.h)
        val frames = if ("-" in range!!) range.split("-").let { it[0].toInt() until it[1].toInt() }.toList() else range.split(",").map { it.toInt() }
        for (n in frames) {
            if (n % 3 != part) continue
            val t = n / 24f
            val step = (t * STEP).toInt()
            s.time = t; s.arms.clear(); s.burst = null; s.black = 0f; s.waveR = 0f; s.touchE = 0f; s.dim = 1f; s.rest = 0.1f; s.clockIn = 1f; s.ringShown = 1f
            for (i in 0 until 12) { s.orbE[i] = 0.1f; s.orbIn[i] = 1f }
            s.live = 0.75f; s.debrisE = 0.8f
            var open = 0f
            var cut = 0f

            // 1. the eye opens
            val u = t - 0.25f
            if (u < 1.5f) {
                val front = 40f + 900f * smooth(0.55f, 1.35f, u)
                s.rest = 0f; s.waveR = front; s.waveFront = if (u < 0.5f) 0f else 1f; s.waveBehind = lerp(0.75f, 0.1f, smooth(0.9f, 1.5f, u))
                if (u < 0.5f) s.waveR = 0.01f
                s.clockIn = smooth(0.7f, 1f, u); s.ringShown = smooth(0.62f, 1.1f, u)
                s.debrisE = 0.8f * smooth(0.9f, 1.5f, u); s.live = smooth(0.6f, 1f, u)
                for (i in 0 until 12) { val q = hypot(spots[i].x - m, spots[i].y - l.ringY); s.orbIn[i] = 1 - smooth(front - 60, front, q); s.orbE[i] = s.orbIn[i] * lerp(0.1f, 1f, smooth(front - 420, front - 40, q)) }
            }
            // 2. alive and quiet: now and then an arm crawls round the clock
            if (t > 1.9f && (step / 5) % 3 != 1) {
                val k = step / 5
                val a0 = Noise.hash(k, 5) * 6.28f
                arms[4].arc(m, l.ringY, l.ringR + 17, a0 + (step % 5) * 0.16f, 0.5f + 0.5f * Noise.hash(k, 6), 6f, step, 0.85f)
                s.arms.add(arms[4])
            }
            // 3. his finger
            val g = t - 3.3f
            if (g in 0f..3.4f) {
                val hold = 1.9f
                val go = smooth(0.35f, 1.7f, g)
                val x = lerp(l.w * 0.86f, l.w * 0.2f, go); val y = l.favY(0) - 96f + 26f * sin(go * PI.toFloat())
                val e = smooth(0f, 0.12f, g) * (1 - smooth(hold, hold + 1.5f, g))
                s.touchX = x; s.touchY = y; s.touchR = lerp(40f, 260f, smooth(0f, 0.35f, g)); s.touchE = 0.62f * e
                burst.set(x, y, 42f * smooth(0f, 0.15f, g) * (0.35f + 0.65f * e), t, e); if (e > 0.03f) s.burst = burst
                val near = (0 until 4).sortedBy { hypot(spots[it].x - x, spots[it].y - y) } // the upper row: an arm never crosses a name
                if (g < hold + 0.5f) for (k in 0 until 3) {
                    if ((step + k) % 4 == 3) continue
                    val o = spots[near[k]]
                    val q = hypot(o.x - x, o.y - y)
                    arms[k].set(x, y, o.x + (x - o.x) / q * 26, o.y + (y - o.y) / q * 26, if (k == 0) 11f else 7.5f, step * 3 + k, smooth(0f, 0.2f, g - 0.05f * k), min1(e * 1.3f)); s.arms.add(arms[k])
                }
                if (g < hold && step % 3 != 0) { val w = Noise.hash(step, 9) * 6.28f; arms[3].set(x, y, x + 120 * kotlin.math.cos(w), y - 60 + 90 * sin(w), 9f, step * 5 + 1, 1f, e, 0.4f); s.arms.add(arms[3]) }
                for (i in 0 until 12) { val q = hypot(spots[i].x - x, spots[i].y - y); s.orbE[i] = 0.1f + 0.72f * e * (1 - smooth(70f, 230f, q)) }
                s.live = 0.75f + 0.5f * e
            }
            // 4. the cloak
            val w = t - 6.9f
            if (w in 0f..2.2f) open = if (w < 1.5f) smooth(0f, 0.75f, w) else 1 - smooth(1.5f, 2.1f, w)
            s.dim = 1 - 0.45f * open; s.rest = 0.1f + 0.35f * sin(open * PI.toFloat())
            // 5. a tap, one black instant, the cut
            val c = t - 9.5f
            if (c >= 0f) {
                cut = smooth(0.08f, 0.2f, c)
                s.black = if (c < 0.09f) 1f else 0f
                s.touchX = tap.x; s.touchY = tap.y; s.touchR = 420f; s.touchE = if (c < 0.09f) 0.1f else 0.9f
                for (i in 0 until 12) s.orbE[i] = if (i == 2) 1f else 0.35f
                burst.set(tap.x, tap.y, 40f * smooth(0f, 0.12f, c), t, 1f); s.burst = burst
                for (k in 0 until 3) { val q = Noise.hash(k + step, 3) * 6.28f; arms[k].set(tap.x, tap.y, tap.x + 170 * kotlin.math.cos(q), tap.y + 170 * sin(q), 12f, step * 3 + k, 1f, 1f, 0.3f); s.arms.add(arms[k]) }
            }
            kit.shot("film/%04d".format(n), d) {
                if (cut > 0f) { save(); scale(d, d); slash.draw(this, cut * (1f + 2.2f * smooth(0.25f, 0.7f, c))) { save(); scale(1 / d, 1 / d); home.draw(this, s); restore() }; restore() }
                else home.draw(this, s)
                if (u < 1.3f) {
                    val e = smooth(0f, 0.1f, u) * (1 - smooth(0.85f, 1.25f, u))
                    val iris = lerp(26f, l.ringR + 6, smooth(0.12f, 0.6f, u))
                    eye.draw(this, l.w, l.h, m, l.ringY, iris, iris + 6 + 620 * smooth(0.35f, 1.2f, u), lerp(0.6f, 5.5f, smooth(0f, 0.4f, u)) * (1 - smooth(0.55f, 0.85f, u)), lerp(6f, iris * 0.86f, smooth(0f, 0.3f, u)), e, 1 - smooth(0.6f, 0.95f, u))
                }
                if (open > 0.01f) drawer.draw(this, lerp(l.h + 100, 78f, open), lerp(0.9f, 0.25f, smooth(0.8f, 1f, open)), smooth(0.35f, 0.7f, open))
                if (c > 0.42f) drawColor(android.graphics.Color.argb((255 * smooth(0.42f, 0.75f, c)).toInt(), 0, 0, 0))
            }
        }
    }

    private fun min1(x: Float) = if (x > 1f) 1f else x
}

// three at a time, each its own process
class Demo0 : DemoPart(0)
class Demo1 : DemoPart(1)
class Demo2 : DemoPart(2)
