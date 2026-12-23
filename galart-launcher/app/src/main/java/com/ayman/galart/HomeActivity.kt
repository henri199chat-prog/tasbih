package com.ayman.galart

import android.app.ActivityOptions
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.os.UserHandle
import android.text.format.DateFormat
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.lifecycleScope
import com.ayman.galart.art.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Home. Draws nothing itself: it brings the [Stage] what it needs, and tells it what happens to the phone. */
class HomeActivity : ComponentActivity(), Stage.Host {
    private val app get() = application as App
    private var stage: Stage? = null
    private lateinit var fonts: Fonts
    private lateinit var digits: Digits
    private var set = Settings()
    private var known = false
    private var d = 1f
    private var started = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        window.isNavigationBarContrastEnforced = false
        // there is nothing behind Home
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) { override fun handleOnBackPressed() { stage?.back() } })
        if (app.guard.plain) { setContentView(PlainScreen.make(this)); return }
        build()
    }

    // ---- making it

    private fun build() {
        d = resources.displayMetrics.density
        val m = getSystemService(WindowManager::class.java).currentWindowMetrics
        val bars = m.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        val l = Layout(m.bounds.width() / d, m.bounds.height() / d, (bars.top / d).coerceIn(24f, 60f), (bars.bottom / d).coerceIn(12f, 60f))
        fun f(id: Int) = ResourcesCompat.getFont(this, id)!!
        fonts = Fonts(f(R.font.poppins_medium), f(R.font.poppins_bold), Typeface.create(f(R.font.cairo), 600, false))
        digits = Digits(fonts.latinBold, 68f)
        val s = Stage(this, l, d, fonts, this)
        stage = s
        setContentView(s)
        wakePending = true
        app.apps.changed = ::packages
        app.apps.listen(true)
        registerReceiver(screen, IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_USER_PRESENT) }, Context.RECEIVER_NOT_EXPORTED)
        lifecycleScope.launch {
            // first what he sees first: the picture, the clock and his twelve apps; everything else after that
            val list = async(Dispatchers.IO) { app.apps.remembered().ifEmpty { app.apps.reload() } }
            set = withContext(Dispatchers.IO) { app.prefs.gift(); app.prefs.flow.first() }
            known = true
            obey()
            val face = async(Dispatchers.Default) { face() }
            val scene = async(Dispatchers.Default) { scene(l, set) }
            list.await()
            if (set.slots == null) { val u = withContext(Dispatchers.IO) { app.apps.usual() }; app.prefs.slots { u }; set = set.copy(slots = u) }
            slots()
            withContext(Dispatchers.IO) { icons(home = true) }
            val h = scene.await()
            h.face(face.await()); h.date(date()); h.battery = battery
            s.show(h)
            if (started) woken()
            withContext(Dispatchers.Default) { disk?.flush() }
            drawer(l)
            follow()
            refresh()
        }
    }

    private var disk: Disk? = null
    private val baking = Mutex()

    private fun disk(l: Layout, s: Settings): Disk {
        val v = packageManager.getPackageInfo(packageName, 0).longVersionCode
        val stamp = listOf(v, l.w, l.h, l.top, l.bottom, d, s.picture, s.zoom, s.cx, s.cy).joinToString("_").replace('.', '-')
        return Disk(java.io.File(cacheDir, "baked"), stamp).also { disk = it }
    }

    private suspend fun scene(l: Layout, s: Settings): HomeScene = baking.withLock {
        val a = HomeArt.make(l, d, {
            val most = 2 * maxOf(l.w * d, l.h * d).toInt()
            (if (s.picture > 0) Prefs.open(Prefs.file(this), most) else null)?.let { Backdrop.Picture(it, Place(s.zoom, s.cx, s.cy)) } ?: Backdrop.Eclipse
        }, disk(l, s)::keep)
        HomeScene(l, d, fonts, HomeArt(Disk.up(a.base), Disk.up(a.light), Disk.up(a.body), a.rims.map(Disk::up), Disk.up(a.ring)))
    }

    private suspend fun drawer(l: Layout) {
        val s = stage ?: return
        val plan = DrawerPlan(l, set.columns)
        val v = withContext(Dispatchers.Default) {
            baking.withLock {
                val k = disk ?: disk(l, set)
                val a = DrawerArt.make(l, d, plan.r, k::keep)
                val up = DrawerArt(Disk.up(a.far), Disk.up(a.glow), Disk.up(a.cloth), Disk.up(a.hem), a.orbs.map(Disk::up), a.rims.map(Disk::up), Disk.up(a.plate))
                Triple(DrawerScene(l, d, fonts, plan, up, "ما لقيتش تطبيق بهذا الاسم"), OrbMenu.plates(d).map(Disk::up), k)
            }
        }
        s.plates(v.second)
        for (a in app.apps.list) a.tile.drawer = null
        s.drawer(v.first); s.list(app.apps.list)
        withContext(Dispatchers.IO) { v.third.flush() }
    }

    /** whatever he changes in the settings is there when he comes back */
    private fun follow() = lifecycleScope.launch {
        app.prefs.flow.collect { n ->
            val o = set
            set = n
            obey()
            val l = stage?.l ?: return@collect
            if (n.slots != o.slots) { slots(); withContext(Dispatchers.IO) { icons(home = true) }; stage?.run() }
            if (n.mono != o.mono) { withContext(Dispatchers.IO) { for (a in app.apps.list) a.tile.icon = null; icons(home = true); icons(home = false) }; stage?.run() }
            if (n.picture != o.picture || n.zoom != o.zoom || n.cx != o.cx || n.cy != o.cy) {
                val h = withContext(Dispatchers.Default) { scene(l, n) }
                h.face(withContext(Dispatchers.Default) { face() }); h.date(date()); h.battery = battery
                stage?.show(h)
                withContext(Dispatchers.IO) { disk?.flush() }
                drawer(l)
            } else if (n.columns != o.columns) drawer(l)
        }
    }

    private fun slots() {
        val by = app.apps.list.associateBy { it.key }
        stage?.slots((set.slots ?: List(Slots.N) { "" }).map { by[it] })
    }

    /** on a background thread */
    private fun icons(home: Boolean) {
        val mono = set.mono
        val v = if (home) { val k = set.slots.orEmpty().toSet(); app.apps.list.filter { it.key in k } } else app.apps.list
        for (a in v) if (a.tile.icon == null) a.tile.icon = app.apps.icon(a, d, mono)
    }

    // ---- apps come and go

    private var loading: Job? = null

    private fun packages(gone: String?, user: UserHandle?) {
        if (gone != null) {
            val keys = app.apps.list.filter { it.cn.packageName == gone && it.user == user }.map { it.key }
            if (keys.isNotEmpty()) lifecycleScope.launch { app.prefs.slots { s -> keys.fold(s) { v, k -> Slots.without(v, k) } } }
        }
        refresh(300)
    }

    private fun refresh(wait: Long = 0) {
        loading?.cancel()
        loading = lifecycleScope.launch {
            delay(wait)
            withContext(Dispatchers.IO) { app.apps.reload(); icons(home = true) }
            slots(); stage?.list(app.apps.list)
            withContext(Dispatchers.IO) { icons(home = false); app.apps.sweep(d) }
            stage?.run()
        }
    }

    // ---- the phone

    private var battery = 1f
    private var wakePending = false
    private var present = 0L
    private var lastMinute = ""

    /** the screen went dark: the next time Home is seen, the eye opens, unless he unlocked into another app */
    private val screen = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_SCREEN_OFF) {
                // when it comes late the screen may be on again: never go dark then
                if (started && getSystemService(PowerManager::class.java).isInteractive) return
                wakePending = true; present = 0; stage?.dark = true
            } else { present = SystemClock.elapsedRealtime(); if (started) woken() }
        }
    }

    private val phone = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_BATTERY_CHANGED -> battery(i)
                Intent.ACTION_POWER_CONNECTED -> { stage?.power?.charge(true); stage?.run() }
                Intent.ACTION_POWER_DISCONNECTED -> { stage?.power?.charge(false); stage?.run() }
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> obey()
                else -> minute()
            }
        }
    }

    private fun battery(i: Intent) {
        val n = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val of = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (n < 0 || of <= 0) return
        val v = n / of.toFloat()
        val low = v < 0.15f && i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) == 0
        val s = stage ?: return
        if (v == battery && low == s.power.low && s.ready) return
        battery = v; s.power.low = low
        s.change { this.battery = v }
    }

    private fun face(): Face { val (h, m) = clock(); return Face.make(stage!!.l, d, digits, h, m) }

    private fun clock(): Pair<String, String> {
        val t = java.util.Calendar.getInstance()
        val h = t.get(java.util.Calendar.HOUR_OF_DAY).let { if (DateFormat.is24HourFormat(this)) it else (it + 11) % 12 + 1 }
        return "%02d".format(Locale.ROOT, h) to "%02d".format(Locale.ROOT, t.get(java.util.Calendar.MINUTE))
    }

    private fun date() = SimpleDateFormat("EEEE d MMMM", Locale.Builder().setLanguage("ar").setRegion("TN").setExtension('u', "nu-latn").build()).format(Date())

    private fun minute() {
        val now = clock().toString()
        if (now == lastMinute || stage?.ready != true) return
        lastMinute = now
        lifecycleScope.launch {
            val f = withContext(Dispatchers.Default) { face() }
            val s = stage ?: return@launch
            s.change { face(f); date(date()) }
            s.power.minute()
        }
    }

    /** full, reduced or off: as he chose, and never more than the phone allows now */
    private fun obey() {
        val s = stage ?: return
        s.power.level = if (stopped(this, set)) Power.Level.OFF else set.effects
        s.haptics = set.haptics
        s.run()
    }

    /** the awakening, once, when there is something to wake */
    private fun woken() {
        val s = stage ?: return
        if (!wakePending || !s.ready || getSystemService(KeyguardManager::class.java).isKeyguardLocked) return
        wakePending = false
        s.dark = false
        // he unlocked into an app and came Home later: nothing to show
        if (present == 0L || SystemClock.elapsedRealtime() - present < 2000) { s.power.wake(); s.run() }
    }

    override fun onStart() {
        super.onStart()
        val s = stage ?: return
        started = true
        val sticky = registerReceiver(phone, IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply {
            addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED); addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED); addAction(Intent.ACTION_DATE_CHANGED)
        }, Context.RECEIVER_NOT_EXPORTED)
        // already on the charger when Home comes back: no wave, only the pulse
        s.power.plugged((sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0)
        sticky?.let { battery(it) }
        if (known) obey()
        minute()
        if (s.ready) { if (wakePending) woken() else s.power.poke(2.5f); s.run() }
    }

    override fun onWindowFocusChanged(on: Boolean) { 
        super.onWindowFocusChanged(on)
        if (!on || !started) return
        woken()
        // he can touch Home, so nothing locks it: whatever signal was missed, it does not stay black
        stage?.postDelayed({ if (started && hasWindowFocus()) stage?.let { if (it.dark) { wakePending = false; it.dark = false } } }, 900)
    }

    override fun onStop() {
        super.onStop()
        if (!started) return
        started = false
        unregisterReceiver(phone)
        stage?.home(slow = false)
    }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        if (i.action == Intent.ACTION_MAIN) stage?.home(slow = started)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (stage == null) return
        unregisterReceiver(screen)
        app.apps.listen(false); app.apps.changed = null
        stage = null
    }

    // ---- what the stage asks for

    override fun open(a: AppItem, from: Rect): Boolean {
        if (a.cn.packageName == packageName) { settings(); return true }
        val v = stage!!
        val o = ActivityOptions.makeScaleUpAnimation(v, from.left, from.top, from.width(), from.height()).toBundle()
        val ok = app.apps.start(a, from, o)
        if (!ok) { say("ما نجمش نحل ${a.label}"); refresh() }
        return ok
    }

    override fun settings() = startActivity(Intent(this, SettingsActivity::class.java))

    override fun swap(a: Int, b: Int) { lifecycleScope.launch { app.prefs.slots { Slots.swap(it, a, b) } } }

    override fun choices(a: AppItem, slot: Int): List<Choice> {
        val v = ArrayList<Choice>()
        val px = (22 * d).toInt()
        for (s in app.apps.shortcuts(a)) v.add(Choice((s.shortLabel ?: s.longLabel ?: "").toString(), app.apps.shortcutIcon(s, px)?.let(Disk::up)) { if (!app.apps.start(s)) say("ما نجمتش نحلها") })
        val here = set.slots.orEmpty()
        if (a.key in here) v.add(Choice("نحّي من الشاشة") { keep { Slots.without(it, a.key) } })
        else {
            if (Slots.add(here, a.key, dock = false) != null) v.add(Choice("حطّو في الشاشة") { keep { Slots.add(it, a.key, false) ?: it } })
            if (Slots.add(here, a.key, dock = true) != null) v.add(Choice("حطّو في الشريط لوطى") { keep { Slots.add(it, a.key, true) ?: it } })
            if (v.none { it.text.startsWith("حطّو") }) v.add(Choice("الشاشة معبّية: نحّي واحد قبل") {})
        }
        v.add(Choice("معلومات التطبيق") { if (!app.apps.info(a)) say("ما نجمتش نحلها") })
        val i = runCatching { packageManager.getApplicationInfo(a.cn.packageName, 0) }.getOrNull()
        val system = i != null && i.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0
        if (!system && a.cn.packageName != packageName) v.add(Choice("احذف التطبيق") {
            runCatching { startActivity(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", a.cn.packageName, null)).putExtra(Intent.EXTRA_USER, a.user)) }.onFailure { say("ما نجمتش نحذفو") }
        })
        return v
    }

    companion object {
        /** the phone wants no motion now. (Saving power may switch animations off by itself, so then only his choice counts.) */
        fun stopped(c: Context, s: Settings): Boolean =
            if (c.getSystemService(PowerManager::class.java).isPowerSaveMode) !s.always
            else android.provider.Settings.Global.getFloat(c.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }

    private fun keep(f: (List<String>) -> List<String>) { lifecycleScope.launch { app.prefs.slots(f) } }
    private fun say(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
