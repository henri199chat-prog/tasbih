package com.ayman.galart

import android.content.Intent
import android.os.Looper
import android.view.View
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

/** The real activities, from start to end, with the real [App]. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "ar-w384dp-h832dp-450dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as App
    private val kit = Shots()
    @Before fun soft() { Disk.gpu = false }

    private fun wait(seconds: Int = 40, what: () -> Boolean) {
        val end = System.nanoTime() + seconds * 1_000_000_000L
        while (!what()) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(16)); Thread.sleep(10); assertTrue("too slow", System.nanoTime() < end) }
    }

    private fun shoot(v: View, name: String) {
        shadowOf(Looper.getMainLooper()).idle()
        val b = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
        v.draw(kit.wild(b))
        File("build/shots/stage").mkdirs(); File("build/shots/stage/$name.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun find(v: View): Stage? = v as? Stage ?: (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }

    @Test fun `home starts, is drawn, takes the home button and back, and stops`() {
        File(app.filesDir, "apps.tsv").writeText(kit.all.mapIndexed { i, f -> "t.a$i/t.a$i.M\t0\t1\t${f.name}" }.joinToString("\n"))
        val c = Robolectric.buildActivity(HomeActivity::class.java, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)).setup()
        val s = find(c.get().window.decorView)!!
        wait { s.ready }
        s.openDrawer(); c.get().onBackPressedDispatcher.onBackPressed(); assertFalse("back never leaves", c.get().isFinishing)
        s.openDrawer(); c.newIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        val small = android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888)
        repeat(45) { Thread.sleep(45); shadowOf(Looper.getMainLooper()).idle(); s.draw(kit.wild(small)) }
        assertFalse("the home button closes the drawer", s.isOpen)
        shoot(c.get().window.decorView, "30-home-real")
        val pm = shadowOf(app.getSystemService(android.os.PowerManager::class.java))
        c.pause().stop(); pm.turnScreenOn(false); app.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF)); shadowOf(Looper.getMainLooper()).idle(); assertTrue(s.dark)
        pm.turnScreenOn(true); c.restart().start().resume(); assertFalse("unlocked: the eye opens", s.dark); assertTrue(s.power.awakening)
        // the message that the screen went off arrives late, when it is on again
        app.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF)); shadowOf(Looper.getMainLooper()).idle(); assertFalse("not black for ever", s.dark)
        shoot(c.get().window.decorView, "31-home-again")
        c.pause().stop().destroy()
    }

    @Test fun `settings can be read and used`() {
        val c = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        wait { (c.get().findViewById<android.view.ViewGroup>(android.R.id.content)).childCount > 0 }
        var n = 0; wait { ++n > 60 }; Thread.sleep(600); n = 0; wait { ++n > 20 }
        shoot(c.get().window.decorView, "32-settings")
        c.pause().stop().destroy()
    }

    @Test fun `saving power stops the effects, unless he wants them, and he is told`() {
        val pm = shadowOf(app.getSystemService(android.os.PowerManager::class.java)); pm.setIsPowerSaveMode(true)
        val m = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        var n = 0; wait { ++n > 60 }; Thread.sleep(600); n = 0; wait { ++n > 20 }
        shoot(m.get().window.decorView, "34-settings-saving")
        val c = Robolectric.buildActivity(HomeActivity::class.java).setup(); val s = find(c.get().window.decorView)!!
        wait { s.ready }
        assertEquals(Power.Level.OFF, s.power.level)
        if (runCatching { app.assets.open("start.webp").close() }.isSuccess) assertNotNull("his picture is there from the start", Prefs.open(Prefs.file(app), 2200))
        kotlinx.coroutines.runBlocking { app.prefs.always(true) }
        wait { s.power.level == Power.Level.FULL }
        val small = android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888)
        s.power.wake(); repeat(45) { Thread.sleep(35); shadowOf(Looper.getMainLooper()).idle(); s.draw(kit.wild(small)) }
        shoot(c.get().window.decorView, "35-home-saving")
        kotlinx.coroutines.runBlocking { app.prefs.always(false) }
        wait { s.power.level == Power.Level.OFF }
        c.pause().stop().destroy(); m.pause().stop().destroy()
    }

    @Test fun `the plain mode has a list and a way out`() {
        app.guard.crashed(); app.guard.crashed(); assertTrue(app.guard.plain)
        val c = Robolectric.buildActivity(HomeActivity::class.java).setup()
        assertNull(find(c.get().window.decorView))
        shoot(c.get().window.decorView, "33-plain")
        c.pause().stop().destroy()
        app.guard.clear()
    }

    @Test fun `the phone asks for nothing it should not`() {
        val p = app.packageManager.getPackageInfo(app.packageName, android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toList()
        assertFalse(p.toString(), p.any { it.contains("INTERNET") || it.contains("QUERY_ALL") || it.contains("NETWORK") })
    }
}
