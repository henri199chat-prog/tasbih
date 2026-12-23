package com.ayman.galart

import android.app.Notification
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Looper
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The real service that hears notifications and music. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "ar-w384dp-h832dp-450dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WatcherTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as App
    @Before fun soft() { Disk.gpu = false }

    private fun wait(what: () -> Boolean) {
        val end = System.nanoTime() + 20_000_000_000L
        while (!what()) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(16)); Thread.sleep(5); assertTrue("too slow", System.nanoTime() < end) }
    }
    private fun note(title: String, f: Notification.Builder.() -> Unit = {}) = Notification.Builder(app, "c").setSmallIcon(Icon.createWithResource(app, R.drawable.ic_mono)).setContentTitle(title).setContentText("سر").apply(f).build()

    @Test fun `it hears, hides the words until he allows them, and lets go`() {
        val c = Robolectric.buildService(Watcher::class.java).create(); val w = c.get(); val sh = shadowOf(w)
        val key = sh.addActiveNotification("com.x", 1, note("أمين"))
        sh.addActiveNotification("com.y", 2, note("تنزيل") { setOngoing(true) })
        w.onListenerConnected()
        wait { Watcher.notes.isNotEmpty() }
        assertEquals("the running one is left out", 1, Watcher.notes.size)
        val n = Watcher.notes[0]
        assertEquals(key, n.key); assertFalse("words are hidden at first", n.title.contains("أمين") || n.text.contains("سر")); assertNotNull(n.icon)
        kotlinx.coroutines.runBlocking { app.prefs.texts(true) }
        wait { Watcher.notes.firstOrNull()?.title == "أمين" }; assertEquals("سر", Watcher.notes[0].text)
        // one that changes all the time must not keep the others out
        sh.addActiveNotification("com.z", 3, note("جديد"))
        var seen = false; repeat(60) { w.onNotificationPosted(null); shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50)); Thread.sleep(3); seen = seen || Watcher.notes.size == 2 }
        assertTrue(seen)
        Watcher.dismiss(key); w.onNotificationRemoved(null); wait { Watcher.notes.size == 1 }
        kotlinx.coroutines.runBlocking { app.prefs.texts(false) }
        w.onListenerDisconnected(); assertTrue(Watcher.notes.isEmpty()); c.destroy()
    }

    @Test fun `what plays is known, and gone when it ends`() {
        val s = MediaSession(app, "t"); val m = MediaController(app, s.sessionToken); val sm = shadowOf(m)
        sm.setPackageName("com.music")
        val art = android.graphics.Bitmap.createBitmap(64, 40, android.graphics.Bitmap.Config.ARGB_8888)
        sm.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "Kienai Kioku").putString(MediaMetadata.METADATA_KEY_ARTIST, "OST").putLong(MediaMetadata.METADATA_KEY_DURATION, 200_000).putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art).build())
        sm.setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 50_000, 1f).build())
        shadowOf(app.getSystemService(MediaSessionManager::class.java)).addController(m)
        val c = Robolectric.buildService(Watcher::class.java).create(); c.get().onListenerConnected()
        wait { Watcher.tune != null }
        val t = Watcher.tune!!
        assertEquals("Kienai Kioku", t.title); assertEquals("OST", t.artist); assertTrue(t.playing); assertEquals(200_000L, t.length); assertNotNull(t.cover)
        sm.setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PAUSED, 60_000, 0f).build())
        sm.executeOnPlaybackStateChanged(PlaybackState.Builder().setState(PlaybackState.STATE_PAUSED, 60_000, 0f).build())
        wait { Watcher.tune?.playing == false }
        c.get().onListenerDisconnected(); assertNull(Watcher.tune); c.destroy()
    }
}
