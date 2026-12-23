package com.ayman.galart

import android.app.KeyguardManager
import android.app.Notification
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import com.ayman.galart.art.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The real activity over a locked phone, what may be seen on it, and the wallpaper. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "ar-w384dp-h832dp-450dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LockScreenTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as App
    private val kit = Shots()
    @Before fun soft() { Disk.gpu = false }

    private fun wait(what: () -> Boolean) {
        val end = System.nanoTime() + 40_000_000_000L
        while (!what()) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(16)); Thread.sleep(10); assertTrue("too slow", System.nanoTime() < end) }
    }
    private fun find(v: View): LockView? = v as? LockView ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
    private fun save(b: Bitmap, name: String) { File("build/shots/stage").mkdirs(); File("build/shots/stage/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }

    @Test fun `over a locked phone it stays, asks the phone to open, and goes when it is open`() {
        val k = shadowOf(app.getSystemService(KeyguardManager::class.java)); k.setKeyguardLocked(true)
        val c = Robolectric.buildActivity(LockActivity::class.java, LockActivity.intent(app)).setup()
        val v = find(c.get().window.decorView)!!
        wait { v.ready }
        assertFalse(c.get().isFinishing)
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(kit.wild(b)); save(b, "57-lock-real")
        app.sendBroadcast(Intent(Intent.ACTION_SCREEN_ON)); shadowOf(Looper.getMainLooper()).idle(); assertFalse("still locked: it stays", c.get().isFinishing)
        (v.parent as View).let { c.get().unlock() }; shadowOf(Looper.getMainLooper()).idle()
        assertFalse("nothing is open before the phone says so", c.get().isFinishing)
        k.setKeyguardLocked(false); app.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT)); shadowOf(Looper.getMainLooper()).idle()
        assertTrue(c.get().isFinishing)
        c.pause().stop().destroy(); assertNull(Watcher.changed)
    }

    @Test fun `after two crashes the phone's own lock is left alone`() {
        app.guard.crashed(); app.guard.crashed()
        val c = Robolectric.buildActivity(LockActivity::class.java, LockActivity.intent(app)).create()
        assertTrue(c.get().isFinishing); c.destroy(); app.guard.clear()
    }

    @Config(qualifiers = "ar-w384dp-h2100dp-320dpi")
    @Test fun `the settings tell him what is still missing`() {
        kotlinx.coroutines.runBlocking { app.prefs.lock(true) }
        val c = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        var n = 0; wait { ++n > 60 }; Thread.sleep(500); n = 0; wait { ++n > 20 }
        val v = c.get().window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(kit.wild(b)); save(b, "36-settings-lock")
        c.pause().stop().destroy(); kotlinx.coroutines.runBlocking { app.prefs.lock(false) }
    }

    @Test fun `what may be seen on a locked screen`() {
        val pub = Notification.VISIBILITY_PUBLIC; val none = -1000; val secret = Notification.VISIBILITY_SECRET
        fun s(flags: Int = 0, v: Int = pub, o: Int = none, i: Int = 3, sus: Boolean = false, music: Boolean = false, alone: Boolean = false) = Watcher.shows(flags, v, o, i, sus, music, alone)
        assertTrue(s()); assertTrue(s(v = Notification.VISIBILITY_PRIVATE)); assertTrue(s(i = 2))
        assertFalse(s(v = secret)); assertFalse(s(o = secret)); assertFalse(s(i = 1)); assertFalse(s(sus = true)); assertFalse(s(music = true))
        assertFalse(s(Notification.FLAG_ONGOING_EVENT)); assertFalse(s(Notification.FLAG_FOREGROUND_SERVICE))
        assertFalse(s(Notification.FLAG_GROUP_SUMMARY)); assertTrue(s(Notification.FLAG_GROUP_SUMMARY, alone = true))
    }

    @Test fun `the song goes on by itself, and stands when it is paused`() {
        val t = SongTile("a", "b", null, kit.fonts(), kit.screen)
        val on = Song(t, null, true, 100_000, 20_000, 1_000, 1f)
        assertEquals(0.2f, on.done(1_000), 1e-4f); assertEquals(0.3f, on.done(11_000), 1e-4f); assertEquals(1f, on.done(900_000), 0f)
        assertEquals(0.2f, Song(t, null, false, 100_000, 20_000, 1_000, 1f).done(50_000), 1e-4f)
        assertEquals("a live stream has no length", 0f, Song(t, null, true, -1, 20_000, 0, 1f).done(50_000), 0f)
    }

    @Test fun `the wallpaper burns, answers a finger, and then stands still`() {
        val d = 2f; val l = Layout(384f, 832f)
        val back = System.getenv("GALART_PICTURE")?.let { Backdrop.Picture(BitmapFactory.decodeFile(it)) } ?: Backdrop.Eclipse
        val (a, b) = HomeArt.bare(l, d, { back }, { _, f -> f() })
        val w = WallScene(l, d, a, b); val p = Power(l)
        val out = Bitmap.createBitmap((l.w * d).toInt(), (l.h * d).toInt(), Bitmap.Config.ARGB_8888); val c = kit.wild(out)
        p.poke(); repeat(90) { assertTrue(p.step(1 / 60f)) }; w.draw(c, p); save(out, "58-wall-alive")
        p.touch(190f, 600f); repeat(30) { p.step(1 / 60f) }; w.draw(c, p); save(out, "59-wall-touch"); p.release()
        var n = 0; while (p.step(1 / 60f)) assertTrue("it must calm", ++n < 60 * 9)
        w.draw(c, p); save(out, "60-wall-calm")
    }
}
