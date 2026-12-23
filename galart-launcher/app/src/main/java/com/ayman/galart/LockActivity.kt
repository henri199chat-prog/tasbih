package com.ayman.galart

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.PowerManager
import android.text.format.DateFormat
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.ayman.galart.art.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date

/**
 * Our screen over the phone's lock. It unlocks nothing: it only asks the phone to, and the phone wants his finger or
 * code as always. Back, or anything that goes wrong, leaves the phone's own lock screen.
 */
class LockActivity : ComponentActivity(), LockView.Host, Phone.Events {
    private lateinit var view: LockView
    private lateinit var fonts: Fonts
    private lateinit var digits: Digits
    private val phone = Phone(this, this)
    private var set = Settings()
    private var d = 1f
    private var battery = 1f
    private var minute = ""
    private val trial get() = intent.getBooleanExtra("trial", false)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setShowWhenLocked(true)
        if ((application as App).guard.plain) { finish(); return }
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        window.isNavigationBarContrastEnforced = false
        window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }
        d = resources.displayMetrics.density
        val l = World.layout(this)
        fonts = World.fonts(this); digits = World.digits(fonts)
        view = LockView(this, l, d, fonts, this)
        setContentView(view)
        registerReceiver(open, IntentFilter(Intent.ACTION_USER_PRESENT).apply { addAction(Intent.ACTION_SCREEN_ON) }, Context.RECEIVER_NOT_EXPORTED)
        built = true
        lifecycleScope.launch {
            val app = application as App
            set = withContext(Dispatchers.IO) { app.prefs.gift(); app.prefs.flow.first() }
            saving(); view.haptics = set.haptics
            val art = async(Dispatchers.Default) { World.art(this@LockActivity, l, d, set) }
            val plates = async(Dispatchers.Default) { LockArt(l, d) }
            val signs = async(Dispatchers.Default) { Sign.entries.associateWith { LockArt.sign(it, d) } }
            val face = withContext(Dispatchers.Default) { face() }
            val s = HomeScene(l, d, fonts, art.await().first)
            s.face(face); s.date(World.date()); s.battery = battery
            val g = signs.await()
            view.show(s, plates.await()) { g[it]!! }
            Watcher.changed = hear; hear(); minute()
            view.power.poke(); view.run()
            withContext(Dispatchers.IO) { art.await().second.flush() }
        }
    }

    /** a trial that is still there when the phone really locks is a trial no more */
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i) }

    private var built = false
    /** seen: with a dark screen nothing is prepared */
    private var started = false
    private val open = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            // open already (his finger was faster, or the lock had not closed yet): out of the way
            if (i.action == Intent.ACTION_USER_PRESENT || !locked()) leave() else { view.power.poke(); view.run() }
        }
    }

    private fun locked() = getSystemService(KeyguardManager::class.java).isKeyguardLocked
    private fun leave() { if (trial) return; finish() }

    override fun finish() {
        super.finish()
        if (android.os.Build.VERSION.SDK_INT >= 34) overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0) else @Suppress("DEPRECATION") overridePendingTransition(0, 0)
    }

    override fun onStart() {
        super.onStart()
        if (!built) return
        started = true
        phone.start(); minute(); Watcher.wakeUp(this); hear()
        view.power.poke(); view.run()
    }

    override fun onResume() {
        super.onResume()
        if (built && !trial && getSystemService(PowerManager::class.java).isInteractive && !locked()) finish()
    }

    override fun onStop() { super.onStop(); started = false; phone.stop(); if (trial) finish() }

    override fun onDestroy() {
        super.onDestroy()
        if (!built) return
        unregisterReceiver(open)
        // another one may have come in between
        if (Watcher.changed === hear) Watcher.changed = null
    }

    // ---- what is on it

    private fun face(): Face { val (h, m) = World.clock(this); return Face.make(view.l, d, digits, h, m) }

    private val hear: () -> Unit = { if (started && view.ready) show() }
    private fun show() {
        val f = DateFormat.getTimeFormat(this)
        view.notes(Watcher.notes.map { NoteTile(it.key, it.app, it.title, it.text, f.format(Date(it.at)), it.icon, fonts, view.l) })
        view.song(Watcher.tune?.let { t -> Song(SongTile(t.title, t.artist, t.cover, fonts, view.l), t.app, t.playing, t.length, t.at, t.since, t.speed) })
    }

    override fun battery(v: Float, low: Boolean) {
        if (v == battery && low == view.power.low && view.ready) return
        battery = v; view.power.low = low
        view.change { this.battery = v }
    }
    override fun cable(on: Boolean, now: Boolean) { if (now) view.power.charge(on) else view.power.plugged(on); view.run() }
    override fun saving() { view.power.level = World.level(this, set); view.run() }
    override fun minute() {
        val now = World.clock(this).toString()
        if (now == minute || !view.ready) return
        minute = now
        lifecycleScope.launch { val f = withContext(Dispatchers.Default) { face() }; view.change { face(f); date(World.date()) }; view.power.minute(); view.run() }
    }

    // ---- what he does

    override fun unlock() = ask {}
    override fun open(key: String) = ask { Watcher.open(key) }
    override fun player() = ask { Watcher.player(this) }
    override fun dismiss(key: String) = Watcher.dismiss(key)
    override fun music(what: Sign) = Watcher.music(what)

    private fun ask(then: () -> Unit) {
        val k = getSystemService(KeyguardManager::class.java)
        if (!k.isKeyguardLocked) { then(); finish(); return }
        k.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() { then(); finish() }
            override fun onDismissCancelled() { view.back() }
            override fun onDismissError() { finish() }
        })
    }

    companion object {
        fun intent(c: Context, trial: Boolean = false): Intent = Intent(c, LockActivity::class.java).putExtra("trial", trial)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_NO_USER_ACTION or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
