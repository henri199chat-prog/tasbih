package com.ayman.galart

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import com.ayman.galart.art.*
import kotlin.math.abs

/** The music as the lock screen needs it; [at] and [since] tell where it is now without asking again. */
class Song(val tile: SongTile, val app: Bitmap?, val playing: Boolean, val length: Long, private val at: Long, private val since: Long, private val speed: Float) {
    fun done(now: Long): Float {
        if (length <= 0) return 0f
        val t = at + if (playing) ((now - since) * speed).toLong() else 0L
        return (t.toFloat() / length).coerceIn(0f, 1f)
    }
}

/** Our screen over the phone's lock: the same world as Home, notifications as plates, the music on the dock. */
@SuppressLint("ViewConstructor")
class LockView(context: Context, val l: Layout, val d: Float, private val fonts: Fonts, private val host: Host) : View(context) {
    interface Host {
        /** up: the phone may ask for his finger now */
        fun unlock()
        fun open(key: String)
        fun dismiss(key: String)
        fun music(what: Sign)
        fun player()
    }

    val power = Power(l)
    var haptics = true
    private val state = HomeState()
    private val arms = List(5) { AntiMagic(d) }
    private val burst = Burst(d)
    private val there = BooleanArray(12)
    private var scene: HomeScene? = null
    private var art: LockArt? = null
    private var notes: List<NoteTile> = emptyList()
    private var song: Song? = null
    private val signs = Sign.entries.associateWith { Tile(it.name) }
    private val player = Tile("app")
    private var more: Label? = null
    private val hint = Label("اسحب لفوق باش تفتح", fonts, 240f, 11.5f)
    private var visible = false
    private var last = 0L
    /** 0..1 how far he has pulled the screen up */
    private val lift = Spring(0f)
    private var pushed = -1; private val push = Spring(0f); private var going: String? = null
    val ready get() = scene != null

    fun show(s: HomeScene, a: LockArt, signs: (Sign) -> Bitmap) { scene = s; art = a; for ((k, t) in this.signs) t.icon = signs(k); dock(); notes(notes); run() }
    fun change(f: HomeScene.() -> Unit) { scene?.let { it.f(); run() } }

    fun notes(v: List<NoteTile>) {
        if (going != null && v.none { it.key == going }) { going = null; push.jump(0f); pushed = -1 }
        if (mode == PUSH && going == null) { mode = FREE; push.jump(0f); pushed = -1 }
        notes = v
        val left = v.size - shown()
        more = if (left > 0) Label(when { left == 1 -> "وإشعار آخر"; left == 2 -> "وزوز إشعارات أخرى"; left < 11 -> "و $left إشعارات أخرى"; else -> "و $left إشعار آخر" }, fonts, 220f, 12f) else null
        run()
    }

    fun song(s: Song?) { song = s; dock(); notes(notes) }

    private fun dock() {
        val s = scene ?: return; val m = song
        s.put(8, if (m == null) null else signs[Sign.BACK]); s.put(9, if (m == null) null else signs[if (m.playing) Sign.PAUSE else Sign.PLAY])
        s.put(10, if (m == null) null else signs[Sign.NEXT]); player.icon = m?.app; s.put(11, if (m?.app == null) null else player)
        for (i in 8..11) there[i] = s.tiles[i] != null
    }

    private fun shown() = minOf(notes.size, art?.rows(song != null) ?: 2)
    /** the upper edge of note [i]: the newest is the highest, the pile stands on what is under it */
    private fun top(i: Int): Float { val a = art!!; return a.floor(song != null) - (if (more != null) 20f else 0f) - (shown() - i) * LockArt.STEP + 7 }

    fun run() { if (visible) invalidate() }
    override fun onVisibilityAggregated(v: Boolean) { super.onVisibilityAggregated(v); visible = v; if (v) { last = 0; invalidate() } else rest() }
    fun rest() { power.still(); lift.jump(0f); push.jump(0f); pushed = -1; going = null; mode = NONE; last = 0 }
    /** the phone's own lock was closed again without a finger */
    fun back() { lift.go(0f, 0f); run() }

    override fun onDraw(c: Canvas) {
        if (scene == null) { c.drawColor(0xFF000000.toInt()); return }
        val now = System.nanoTime()
        val dt = if (last == 0L) 1 / 120f else ((now - last) / 1e9f).coerceIn(0f, 0.05f)
        val more = frame(c, dt)
        last = if (more) now else 0L
        if (!visible) return
        if (more) { if (power.quiet && !lift.moving && !push.moving && mode == NONE) postInvalidateDelayed(9) else postInvalidateOnAnimation() }
        // asleep, only the ring of the song goes on: one quiet step now and then
        else if (song?.playing == true && song!!.length > 0) postInvalidateDelayed(1000)
    }

    fun frame(c: Canvas, dt: Float): Boolean {
        val s = scene ?: return false; val a = art ?: return false
        var go = power.step(dt)
        val snap = power.level == Power.Level.OFF
        if (snap) { if (lift.moving) lift.jump(lift.to); if (push.moving) push.jump(push.to) }
        if (lift.step(dt)) go = true
        if (push.step(dt)) go = true else if (mode != PUSH) { val k = going; if (k != null && abs(push.at) > l.w * 0.9f) { notes(notes.filter { it.key != k }); host.dismiss(k) } else if (k == null) pushed = -1 }

        power.frame(state, arms, burst, there)
        val up = lift.at.coerceIn(0f, 1f)
        state.dim = 1 - 0.7f * up
        val seen = (1 - 1.15f * up).coerceIn(0f, 1f) * state.clockIn
        s.draw(c, state)
        c.saved {
            translate(0f, -46 * up * d)
            val n = shown()
            for (i in 0 until n) {
                val dx = if (i == pushed) push.at else 0f
                a.note(this, notes[i], i, top(i), dx, seen * (1 - smooth(0.2f, 0.95f, abs(dx) / l.w)))
            }
            saved {
                scale(d, d)
                more?.draw(this, l.w / 2, a.floor(song != null) - 7, seen * 0.7f)
            }
            song?.let { m -> a.song(this, m.tile, m.done(SystemClock.elapsedRealtime()), (if (m.playing) 0.5f else 0.22f) + 0.3f * power.live * state.ringLight, seen) }
        }
        c.saved { scale(d, d); hint.draw(this, l.w / 2, l.dockBottom + 1, seen * 0.66f) }
        return go
    }

    // ---- touch

    private var mode = NONE
    private var x0 = 0f; private var y0 = 0f; private var note = -1; private var orb = -1; private var onSong = false
    private var speed: VelocityTracker? = null
    private val slop = ViewConfiguration.get(context).scaledTouchSlop / d

    fun tick(what: Int) { if (haptics) performHapticFeedback(what) }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val a = art ?: return true
        val x = e.x / d; val y = e.y / d
        val v = speed ?: VelocityTracker.obtain().also { speed = it }
        v.addMovement(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x0 = x; y0 = y; mode = PRESS; note = -1; onSong = false
                orb = l.orbAt(x, y).let { if (it >= 8 && there[it]) it else -1 }
                for (i in 0 until shown()) if (x in 16f..l.w - 16 && y >= top(i) && y < top(i) + LockArt.H) note = i
                if (song != null && y >= a.songY && y < a.songY + 92) onSong = true
                if (going == null) { push.jump(0f); pushed = -1 }
                power.touch(x, y)
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = x - x0; val dy = y - y0
                if (mode == PRESS && (abs(dx) > slop || abs(dy) > slop)) {
                    if (abs(dx) > abs(dy) && note in notes.indices && going == null) { mode = PUSH; pushed = note; going = notes[note].key; power.release() }
                    else mode = if (dy < 0 && abs(dy) >= abs(dx)) LIFT else FREE
                }
                when (mode) { LIFT -> { lift.hold((-dy / 220f).coerceIn(0f, 1f)); power.move(x, y) }; PUSH -> push.hold(dx); PRESS, FREE -> power.move(x, y) }
            }
            MotionEvent.ACTION_UP -> {
                v.computeCurrentVelocity(1000); val vx = v.xVelocity / d; val vy = v.yVelocity / d
                power.release()
                when (mode) {
                    PRESS -> tap()
                    LIFT -> if (vy < -500 || lift.at > 0.42f && vy < 300) { lift.go(1f, 0f); tick(HapticFeedbackConstants.GESTURE_END); host.unlock() } else lift.go(0f, 0f)
                    PUSH -> if (abs(vx) > 700 && vx * push.at > 0 || abs(push.at) > l.w * 0.42f) { tick(HapticFeedbackConstants.GESTURE_END); push.go(if (push.at < 0) -l.w * 1.05f else l.w * 1.05f, vx) } else { going = null; push.go(0f, vx) }
                }
                mode = NONE; speed?.recycle(); speed = null
            }
            MotionEvent.ACTION_CANCEL -> { power.release(); if (mode == LIFT) lift.go(0f, 0f); if (mode == PUSH) { going = null; push.go(0f, 0f) }; mode = NONE; speed?.recycle(); speed = null }
        }
        run()
        return true
    }

    private fun tap() {
        if (orb >= 0) {
            tick(HapticFeedbackConstants.CONTEXT_CLICK)
            when (orb) { 8 -> host.music(Sign.BACK); 9 -> host.music(if (song?.playing == true) Sign.PAUSE else Sign.PLAY); 10 -> host.music(Sign.NEXT); 11 -> host.player() }
        } else if (note in notes.indices) { tick(HapticFeedbackConstants.CONFIRM); host.open(notes[note].key) }
        else if (onSong) { tick(HapticFeedbackConstants.CONFIRM); host.player() }
    }

    private companion object { const val NONE = 0; const val PRESS = 1; const val FREE = 2; const val LIFT = 3; const val PUSH = 4 }
}
