package com.ayman.galart

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import com.ayman.galart.art.*
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/** What his finger does on the lock screen, on the real view. */
class LockTest : StageBase() {
    private inner class Bench : LockView.Host {
        val kit = Shots(); val d = kit.density; val l = kit.screen; val f = kit.fonts()
        val did = ArrayList<String>()
        override fun unlock() { did.add("unlock") }
        override fun open(key: String) { did.add("open $key") }
        override fun dismiss(key: String) { did.add("dismiss $key"); v.notes(list.filter { it.key != key }.also { list = it }) }
        override fun music(what: Sign) { did.add(what.name) }
        override fun player() { did.add("player") }
        val v = LockView(Robolectric.buildActivity(ComponentActivity::class.java).setup().get(), l, d, f, this)
        fun icon(i: Int) = kit.all[i].bitmap(d)
        var list = listOf(
            NoteTile("a", "واتساب", "أمين", "وينك؟ راني نستنّى فيك في القهوة", "8:19", icon(0), f, l),
            NoteTile("b", "Gmail", "Black Clover", "New chapter is out: read it now before everyone else does it", "8:02", icon(1), f, l),
            NoteTile("c", "الهاتف", "مكالمة ما ردّيتش عليها", "الوالدة", "7:55", icon(2), f, l),
            NoteTile("d", "Instagram", "Instagram", "محتوى مخفي", "7:40", icon(3), f, l),
            NoteTile("e", "YouTube", "فيديو جديد", "AG Anime", "7:12", icon(4), f, l),
        )
        private var t = 1000L; private val sink = kit.wild(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888))

        init {
            val pic = System.getenv("GALART_PICTURE")?.let { BitmapFactory.decodeFile(it) }
            v.show(kit.scene(pic?.let { Backdrop.Picture(it) } ?: Backdrop.Eclipse, d).also { s -> for (i in 0 until 12) s.put(i, null) }, LockArt(l, d)) { LockArt.sign(it, d) }
            v.layout(0, 0, (l.w * d).toInt(), (l.h * d).toInt())
        }

        fun song(playing: Boolean = true) {
            val art = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).also { Canvas(it).apply { drawColor(0xFF1B2A44.toInt()); drawCircle(200f, 90f, 60f, fill(0xFFE8C86A.toInt())); drawRect(0f, 200f, 300f, 300f, fill(0xFF6A3B1E.toInt())) } }
            v.song(Song(SongTile("Kienai Kioku", "Black Clover OST", LockArt.cover(art, d), f, l), icon(5), playing, 200_000, 84_000, SystemClock.elapsedRealtime(), 1f))
        }

        fun pass(s: Float, name: String? = null): Boolean {
            var more = false; val n = maxOf(1, (s * 60).toInt())
            for (i in 0 until n) {
                t += 16; org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(16)); shadowOf(Looper.getMainLooper()).idle()
                if (i == n - 1 && name != null) kit.shot(name, d) { more = v.frame(this, 1 / 60f) } else more = v.frame(sink, 1 / 60f)
            }
            return more
        }
        private var down = 0L
        fun finger(a: Int, x: Float, y: Float) { if (a == MotionEvent.ACTION_DOWN) down = t; val e = MotionEvent.obtain(down, t, a, x * d, y * d, 0); v.onTouchEvent(e); e.recycle() }
        fun drag(x0: Float, y0: Float, x1: Float, y1: Float, n: Int = 12) { finger(0, x0, y0); for (i in 1..n) { pass(0.017f); finger(2, lerp(x0, x1, i / n.toFloat()), lerp(y0, y1, i / n.toFloat())) } }
        fun tap(x: Float, y: Float) { finger(0, x, y); pass(0.05f); finger(1, x, y); pass(0.02f) }
    }

    @Test fun `music is on the dock and notifications are plates that open, go and stay`() {
        val b = Bench()
        assertFalse(b.pass(0.1f, "stage/50-lock-empty"))
        b.v.notes(b.list); b.pass(0.1f, "stage/51-lock-notes")
        b.song(); b.v.power.poke(); b.pass(1.2f, "stage/52-lock-music")
        assertFalse("it calms, though the music plays", b.pass(8f, "stage/53-lock-calm"))
        for ((i, w) in listOf("BACK", "PAUSE", "NEXT", "player").withIndex()) { b.tap(b.l.dock[i].x, b.l.dock[i].y); assertEquals(w, b.did.last()) }
        b.song(false); b.tap(b.l.dock[1].x, b.l.dock[1].y); assertEquals("PLAY", b.did.last())
        // the first plate stands two steps over the floor
        val a = LockArt(b.l, b.d); val y = a.floor(true) - 20 - 2 * LockArt.STEP + 7 + 29
        b.tap(200f, y); assertEquals("open a", b.did.last())
        b.drag(300f, y, 240f, y); b.pass(0.05f); b.finger(2, 240f, y); b.finger(1, 240f, y); b.pass(0.8f); assertEquals("a little push does nothing", "open a", b.did.last())
        b.drag(320f, y, 60f, y); b.pass(0.02f, "stage/54-lock-push"); b.finger(1, 60f, y); b.pass(1f); assertEquals("dismiss a", b.did.last())
        b.tap(200f, y); assertEquals("open b", b.did.last())
        assertFalse(b.did.contains("unlock"))
    }

    @Test fun `up unlocks, a little up does not, and it comes back when he gives no finger`() {
        val b = Bench(); b.v.notes(b.list.take(2)); b.song()
        b.drag(200f, 600f, 200f, 560f); repeat(8) { b.pass(0.02f); b.finger(2, 200f, 560f) }; b.finger(1, 200f, 560f); b.pass(0.8f); assertTrue(b.did.isEmpty())
        b.drag(200f, 600f, 200f, 500f); b.pass(0.02f, "stage/55-lock-lift"); b.finger(2, 200f, 380f); b.finger(1, 200f, 380f); assertEquals(listOf("unlock"), b.did)
        b.pass(1f); b.v.back(); b.pass(1.2f, "stage/56-lock-back"); assertFalse(b.pass(8f))
    }
}
