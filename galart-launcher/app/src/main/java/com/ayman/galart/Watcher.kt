package com.ayman.galart

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.ayman.galart.art.LockArt
import com.ayman.galart.art.Pal
import com.ayman.galart.art.Sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One notification, as much of it as he allows on a locked screen. */
class Note(val key: String, val app: String, val title: String, val text: String, val at: Long, val icon: Bitmap?)

/** What plays now. */
class Tune(val pkg: String, val title: String, val artist: String, val cover: Bitmap?, val app: Bitmap?, val playing: Boolean, val length: Long, val at: Long, val since: Long, val speed: Float)

/**
 * The only thing that hears notifications and music. Nothing it hears is stored or leaves the phone: it is kept in
 * memory for our lock screen. It also puts that screen there when the phone goes dark.
 */
class Watcher : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var set = Settings()
    private var heard = false
    private val main = Handler(Looper.getMainLooper())

    private val dark = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { if (set.lock) cover() } }

    override fun onListenerConnected() {
        if (heard) return
        heard = true; me = this
        registerReceiver(dark, IntentFilter(Intent.ACTION_SCREEN_OFF), Context.RECEIVER_NOT_EXPORTED)
        scope.launch { (application as App).prefs.flow.collect { val t = it.texts != set.texts; set = it; if (t) read() } }
        val msm = getSystemService(MediaSessionManager::class.java)
        runCatching {
            msm.addOnActiveSessionsChangedListener(sessions, ComponentName(this, Watcher::class.java), main)
            follow(msm.getActiveSessions(ComponentName(this, Watcher::class.java)))
        }
        read()
    }

    override fun onListenerDisconnected() = deaf()
    override fun onDestroy() { deaf(); scope.cancel(); super.onDestroy() }

    private fun deaf() {
        if (!heard) return
        heard = false; if (me === this) me = null
        runCatching { unregisterReceiver(dark) }
        runCatching { getSystemService(MediaSessionManager::class.java).removeOnActiveSessionsChangedListener(sessions) }
        follow(emptyList())
        scope.coroutineContext[Job]?.children?.forEach { it.cancel() }
        notes = emptyList(); tell()
    }

    // ---- our screen over the lock

    private fun cover() {
        if ((application as App).guard.plain || !android.provider.Settings.canDrawOverlays(this)) return
        // a call darkens the screen at the ear: that is no lock
        if (getSystemService(AudioManager::class.java).mode != AudioManager.MODE_NORMAL) return
        runCatching { startActivity(LockActivity.intent(this)) }
    }

    // ---- notifications

    override fun onNotificationPosted(n: StatusBarNotification?) = read()
    override fun onNotificationRemoved(n: StatusBarNotification?) = read()
    override fun onNotificationRankingUpdate(r: RankingMap?) = read()

    private var reading: Job? = null
    private var stale = false
    /** many come at once: one reading for all of them. Never put off for ever by one that changes all the time (a download) */
    private fun read() {
        stale = true
        if (reading?.isActive == true) return
        reading = scope.launch { while (stale) { delay(150); stale = false; val v = withContext(Dispatchers.IO) { runCatching { all() }.onFailure { android.util.Log.w("GalArt", "notifications", it) }.getOrDefault(emptyList()) }; notes = v; tell() } }
    }

    private fun all(): List<Note> {
        val rank = currentRanking; val r = Ranking()
        val v = activeNotifications.orEmpty().toList()
        val groups = v.filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }.map { it.groupKey }.toSet()
        return v.filter { s ->
            val n = s.notification
            val seen = rank.getRanking(s.key, r)
            shows(n.flags, n.visibility, if (seen) r.lockscreenVisibilityOverride else Notification.VISIBILITY_PUBLIC, if (seen) r.importance else 3, seen && r.isSuspended,
                music = n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION), childless = s.groupKey !in groups) && s.packageName != packageName
        }.sortedByDescending { it.postTime }.map { s ->
            val e = s.notification.extras
            val seen = rank.getRanking(s.key, r)
            val hide = !set.texts || seen && r.lockscreenVisibilityOverride == Notification.VISIBILITY_PRIVATE
            val app = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(s.packageName, 0)).toString() }.getOrDefault("تطبيق")
            fun t(k: String) = e.getCharSequence(k)?.toString()?.replace('\n', ' ')?.trim().orEmpty()
            Note(s.key, app, if (hide) app else t(Notification.EXTRA_TITLE), if (hide) "إشعار جديد" else t(Notification.EXTRA_TEXT).ifEmpty { t(Notification.EXTRA_BIG_TEXT) }, s.postTime, sign(s))
        }
    }

    private fun sign(s: StatusBarNotification): Bitmap? = runCatching {
        val i = s.notification.smallIcon.loadDrawable(this)!!.mutate()
        i.setTint(Pal.TEXT); Icons.plain(i, (22 * resources.displayMetrics.density).toInt())
    }.getOrNull()

    /** what a tap on it does; the lock is open by now */
    private fun go(key: String) {
        val n = activeNotifications?.firstOrNull { it.key == key }?.notification ?: return
        if (send(this, n.contentIntent) && n.flags and Notification.FLAG_AUTO_CANCEL != 0) cancelNotification(key)
    }

    // ---- music

    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { follow(it.orEmpty()) }
    private var players: List<MediaController> = emptyList()
    private val ear = object : MediaController.Callback() {
        override fun onMetadataChanged(m: MediaMetadata?) = listen()
        override fun onPlaybackStateChanged(s: PlaybackState?) = listen()
        override fun onSessionDestroyed() = listen()
    }

    private fun follow(v: List<MediaController>) {
        for (p in players) p.unregisterCallback(ear)
        players = v
        for (p in v) p.registerCallback(ear, main)
        listen()
    }

    private var listening: Job? = null
    private var lastCover: Bitmap? = null; private var round: Bitmap? = null
    private fun listen() {
        listening?.cancel()
        if (players.isEmpty()) { player = null; tune = null; tell(); return }
        listening = scope.launch {
            delay(60)
            fun on(p: MediaController) = p.playbackState?.state.let { it == PlaybackState.STATE_PLAYING || it == PlaybackState.STATE_BUFFERING }
            fun there(p: MediaController) = on(p) || p.playbackState?.state == PlaybackState.STATE_PAUSED
            val p = players.firstOrNull { on(it) && it.metadata != null } ?: player?.takeIf { q -> players.any { it.sessionToken == q.sessionToken } && there(q) } ?: players.firstOrNull { there(it) && it.metadata != null }
            val m = p?.metadata
            if (p == null || m == null) { player = null; tune = null; tell(); return@launch }
            player = p
            val d = resources.displayMetrics.density
            fun s(vararg k: String) = k.firstNotNullOfOrNull { x -> m.getText(x)?.toString()?.trim()?.takeIf { it.isNotEmpty() } }.orEmpty()
            val art = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            val st = p.playbackState
            val pair = withContext(Dispatchers.IO) {
                if (art !== lastCover || round == null) { round = art?.let { a -> runCatching { LockArt.cover(a, d) }.getOrNull() }; lastCover = art }
                val app = application as App
                val icon = app.apps.list.ifEmpty { app.apps.remembered() }.firstOrNull { it.cn.packageName == p.packageName }?.let { app.apps.icon(it, d, true) }
                    ?: runCatching { Icons.plain(packageManager.getApplicationIcon(p.packageName), (30 * d).toInt()).let { b -> Bitmap.createBitmap((Icons.SIZE * d).toInt(), (Icons.SIZE * d).toInt(), Bitmap.Config.ARGB_8888).also { o -> android.graphics.Canvas(o).drawBitmap(b, (o.width - b.width) / 2f, (o.height - b.height) / 2f, null) } } }.getOrNull()
                round to icon
            }
            tune = Tune(p.packageName, s(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE).ifEmpty { "موسيقى" }, s(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, MediaMetadata.METADATA_KEY_ALBUM),
                pair.first, pair.second, on(p), m.getLong(MediaMetadata.METADATA_KEY_DURATION), st?.position ?: 0, st?.lastPositionUpdateTime?.takeIf { it > 0 } ?: SystemClock.elapsedRealtime(), st?.playbackSpeed?.takeIf { it > 0 } ?: 1f)
            tell()
        }
    }

    companion object {
        private var me: Watcher? = null
        private var player: MediaController? = null
        var notes: List<Note> = emptyList(); private set
        var tune: Tune? = null; private set
        /** on the main thread, when one of the two is another */
        var changed: (() -> Unit)? = null
        private fun tell() { changed?.invoke() }

        fun name(c: Context) = ComponentName(c, Watcher::class.java)
        fun allowed(c: Context) = c.getSystemService(android.app.NotificationManager::class.java).isNotificationListenerAccessGranted(name(c))
        /** after an update the phone sometimes forgets to connect it again */
        fun wakeUp(c: Context) { if (me == null && allowed(c)) runCatching { requestRebind(name(c)) } }

        fun open(key: String) { me?.go(key) }
        fun dismiss(key: String) { runCatching { me?.cancelNotification(key) } }
        fun music(s: Sign) {
            val t = player?.transportControls ?: return
            when (s) { Sign.PLAY -> t.play(); Sign.PAUSE -> t.pause(); Sign.NEXT -> t.skipToNext(); Sign.BACK -> t.skipToPrevious() }
        }

        /** the app that plays */
        fun player(c: Context) {
            val p = player ?: return
            if (!send(c, p.sessionActivity)) runCatching { c.startActivity(c.packageManager.getLaunchIntentForPackage(p.packageName)!!) }
        }

        private fun send(c: Context, i: PendingIntent?): Boolean = i != null && runCatching {
            val o = ActivityOptions.makeBasic()
            if (android.os.Build.VERSION.SDK_INT >= 34) o.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            i.send(c, 0, null, null, null, null, o.toBundle())
        }.isSuccess

        /** whether a notification belongs on a locked screen: not the music (it has its own place), not what only runs, not what is secret */
        fun shows(flags: Int, visibility: Int, override: Int, importance: Int, suspended: Boolean, music: Boolean, childless: Boolean): Boolean = when {
            music || suspended || importance < 2 -> false
            visibility == Notification.VISIBILITY_SECRET || override == Notification.VISIBILITY_SECRET -> false
            flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0 -> false
            else -> flags and Notification.FLAG_GROUP_SUMMARY == 0 || childless
        }
    }
}
