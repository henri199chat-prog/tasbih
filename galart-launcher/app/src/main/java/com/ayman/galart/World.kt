package com.ayman.galart

import android.content.Context
import android.graphics.Typeface
import android.os.PowerManager
import android.provider.Settings.Global
import android.text.format.DateFormat
import android.view.WindowInsets
import android.view.WindowManager
import androidx.core.content.res.ResourcesCompat
import com.ayman.galart.art.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** What Home and the lock screen share: the same baked art (held once in memory), the same clock, the same rules. */
object World {
    private class Held(val stamp: String, val disk: Disk, val art: HomeArt)
    private val one = Mutex()
    private var held: Held? = null

    /** [c] must be an activity or a window context */
    fun layout(c: Context): Layout {
        val d = c.resources.displayMetrics.density
        val m = c.getSystemService(WindowManager::class.java).currentWindowMetrics
        val bars = m.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        return Layout(m.bounds.width() / d, m.bounds.height() / d, (bars.top / d).coerceIn(24f, 60f), (bars.bottom / d).coerceIn(12f, 60f))
    }

    fun fonts(c: Context): Fonts {
        fun f(id: Int) = ResourcesCompat.getFont(c, id)!!
        return Fonts(f(R.font.poppins_medium), f(R.font.poppins_bold), Typeface.create(f(R.font.cairo), 600, false))
    }

    fun digits(f: Fonts) = Digits(f.latinBold, 68f)

    fun stamp(c: Context, l: Layout, d: Float, s: Settings) =
        listOf(c.packageManager.getPackageInfo(c.packageName, 0).longVersionCode, l.w, l.h, l.top, l.bottom, d, s.picture, s.zoom, s.cx, s.cy).joinToString("_").replace('.', '-')

    fun backdrop(c: Context, l: Layout, d: Float, s: Settings): Backdrop {
        val most = 2 * maxOf(l.w * d, l.h * d).toInt()
        return (if (s.picture > 0) Prefs.open(Prefs.file(c), most) else null)?.let { Backdrop.Picture(it, Place(s.zoom, s.cx, s.cy)) } ?: Backdrop.Eclipse
    }

    /** the art of Home and the disk it is kept on; off the main thread */
    suspend fun art(c: Context, l: Layout, d: Float, s: Settings): Pair<HomeArt, Disk> = one.withLock {
        val k = stamp(c, l, d, s)
        held?.takeIf { it.stamp == k }?.let { return@withLock it.art to it.disk }
        val disk = Disk(java.io.File(c.cacheDir, "baked"), k)
        val a = HomeArt.make(l, d, { backdrop(c, l, d, s) }, disk::keep)
        val up = HomeArt(Disk.up(a.base), Disk.up(a.light), Disk.up(a.body), a.rims.map(Disk::up), Disk.up(a.ring))
        held = Held(k, disk, up)
        up to disk
    }

    fun clock(c: Context): Pair<String, String> {
        val t = Calendar.getInstance()
        val h = t.get(Calendar.HOUR_OF_DAY).let { if (DateFormat.is24HourFormat(c)) it else (it + 11) % 12 + 1 }
        return "%02d".format(Locale.ROOT, h) to "%02d".format(Locale.ROOT, t.get(Calendar.MINUTE))
    }

    fun date(): String = SimpleDateFormat("EEEE d MMMM", Locale.Builder().setLanguage("ar").setRegion("TN").setExtension('u', "nu-latn").build()).format(Date())

    /** the phone wants no motion now. (Saving power may switch animations off by itself, so then only his choice counts.) */
    fun stopped(c: Context, s: Settings): Boolean =
        if (c.getSystemService(PowerManager::class.java).isPowerSaveMode) !s.always
        else Global.getFloat(c.contentResolver, Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    fun level(c: Context, s: Settings) = if (stopped(c, s)) Power.Level.OFF else s.effects
}
