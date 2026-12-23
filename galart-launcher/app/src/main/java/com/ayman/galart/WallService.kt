package com.ayman.galart

import android.graphics.Canvas
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceHolder
import com.ayman.galart.art.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The world without clock and apps, as a frame of a wallpaper. */
class WallScene(private val l: Layout, private val d: Float, base: android.graphics.Bitmap, light: android.graphics.Bitmap) {
    private val shader = ArmorShader(base, light)
    private val state = HomeState().apply { debris = Debris(l.w, 20f, l.h * 0.66f, P(l.w / 2, l.h * 0.5f), 70f) }
    private val arms = List(5) { AntiMagic(d) }
    private val burst = Burst(d)
    private val none = BooleanArray(12)

    fun draw(c: Canvas, p: Power) {
        val s = state
        p.frame(s, arms, burst, none)
        shader.rest(s.rest); shader.touch(s.touchX * d, s.touchY * d, s.touchR * d, s.touchE); shader.rise(s.riseY * d, s.riseE); shader.dim(1f)
        shader.live(s.time, s.live, 0f, d, l.h * d)
        c.drawRect(0f, 0f, l.w * d, l.h * d, shader.paint)
        if (s.debrisE > 0f) c.saved { scale(d, d); s.debris?.draw(this, s.time, s.debrisE) }
        s.burst?.draw(c)
    }
}

/** The living wallpaper: awake when the screen comes on or is touched, then a still picture that costs nothing. */
class WallService : WallpaperService() {
    override fun onCreateEngine(): Engine = Wall()

    private inner class Wall : Engine(), Choreographer.FrameCallback {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        private var scene: WallScene? = null
        private var power: Power? = null
        private var set = Settings()
        private var w = 0; private var h = 0
        private val d = resources.displayMetrics.density
        private var asked = false
        private var last = 0L
        private var making: Job? = null

        override fun onCreate(s: SurfaceHolder) {
            super.onCreate(s)
            setTouchEventsEnabled(true)
            scope.launch {
                val p = (application as App).prefs
                withContext(Dispatchers.IO) { p.gift() }
                p.flow.collect { n -> val o = set; set = n; obey(); if (scene != null && (n.picture != o.picture || n.zoom != o.zoom || n.cx != o.cx || n.cy != o.cy)) make() }
            }
        }

        override fun onSurfaceChanged(s: SurfaceHolder, f: Int, w: Int, h: Int) { super.onSurfaceChanged(s, f, w, h); if (w != this.w || h != this.h || scene == null) { this.w = w; this.h = h; make() } else frame() }
        override fun onSurfaceRedrawNeeded(s: SurfaceHolder) { super.onSurfaceRedrawNeeded(s); draw(0f) }
        override fun onSurfaceDestroyed(s: SurfaceHolder) { super.onSurfaceDestroyed(s); stop(); making?.cancel(); scene = null }
        override fun onDestroy() { stop(); scope.cancel(); super.onDestroy() }

        private fun make() {
            if (w <= 0 || h <= 0) return
            making?.cancel()
            making = scope.launch {
                delay(30) // his picture may just be changing in several steps
                val l = Layout(w / d, h / d)
                val v = withContext(Dispatchers.Default) {
                    val k = Disk(java.io.File(cacheDir, "wall"), World.stamp(this@WallService, l, d, set))
                    val (a, b) = HomeArt.bare(l, d, { World.backdrop(this@WallService, l, d, set) }, k::keep)
                    k.flush(); WallScene(l, d, Disk.up(a), Disk.up(b))
                }
                power = Power(l); obey(); scene = v
                power?.poke(); frame()
            }
        }

        private fun obey() { power?.level = World.level(this@WallService, set) }

        /** dark, so that the phone writes its own clock in light on it */
        override fun onComputeColors() = android.app.WallpaperColors(android.graphics.Color.valueOf(Pal.BG), android.graphics.Color.valueOf(Pal.CRIMSON), null)

        override fun onVisibilityChanged(v: Boolean) { super.onVisibilityChanged(v); if (v) { obey(); power?.poke(); last = 0; frame() } else stop() }

        override fun onTouchEvent(e: MotionEvent) {
            val p = power ?: return
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> p.touch(e.x / d, e.y / d)
                MotionEvent.ACTION_MOVE -> p.move(e.x / d, e.y / d)
                else -> p.release()
            }
            frame()
        }

        private fun frame() { if (!asked && isVisible) { asked = true; Choreographer.getInstance().postFrameCallback(this) } }
        private fun stop() { asked = false; Choreographer.getInstance().removeFrameCallback(this); power?.still(); last = 0 }

        override fun doFrame(t: Long) {
            asked = false
            // the slow fire needs no more than 60 frames
            if (last != 0L && t - last < 15_000_000 && power?.quiet == true) { frame(); return }
            val dt = if (last == 0L) 1 / 60f else ((t - last) / 1e9f).coerceIn(0f, 0.05f)
            last = t
            if (draw(dt)) frame() else last = 0
        }

        private fun draw(dt: Float): Boolean {
            val s = scene; val p = power
            val more = p?.step(dt) == true
            val c = runCatching { surfaceHolder.lockHardwareCanvas() }.getOrNull() ?: return false
            try { if (s == null || p == null) c.drawColor(0xFF050505.toInt()) else s.draw(c, p) } finally { runCatching { surfaceHolder.unlockCanvasAndPost(c) } }
            return more
        }
    }
}
