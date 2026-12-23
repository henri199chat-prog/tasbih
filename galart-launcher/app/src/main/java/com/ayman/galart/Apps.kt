package com.ayman.galart

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import com.ayman.galart.art.Pal
import com.ayman.galart.art.Tile
import java.io.File
import java.text.Collator
import java.util.Locale

class AppItem(val cn: ComponentName, val user: UserHandle, val serial: Long, val label: String, val stamp: Long) {
    val key = cn.flattenToShortString() + "#" + serial
    val name = Search.norm(label)
    val tile = Tile(label)
}

/** What is installed. Loading is slow (names come from every app), so the last list is kept and shown first. */
class Apps(private val c: Context) {
    private val la = c.getSystemService(LauncherApps::class.java)
    private val um = c.getSystemService(UserManager::class.java)
    private val saved = File(c.filesDir, "apps.tsv")
    private val icons = File(c.cacheDir, "icons")
    @Volatile var list: List<AppItem> = emptyList(); private set
    /** on the main thread, when something was installed, updated or removed: the package and its user if it is gone */
    var changed: ((gone: String?, user: UserHandle?) -> Unit)? = null

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(p: String, u: UserHandle) { changed?.invoke(p, u) }
        override fun onPackageAdded(p: String, u: UserHandle) { changed?.invoke(null, null) }
        override fun onPackageChanged(p: String, u: UserHandle) { changed?.invoke(null, null) }
        override fun onPackagesAvailable(p: Array<out String>, u: UserHandle, r: Boolean) { changed?.invoke(null, null) }
        override fun onPackagesUnavailable(p: Array<out String>, u: UserHandle, r: Boolean) { changed?.invoke(null, null) }
        override fun onPackagesSuspended(p: Array<out String>, u: UserHandle) { changed?.invoke(null, null) }
        override fun onPackagesUnsuspended(p: Array<out String>, u: UserHandle) { changed?.invoke(null, null) }
    }

    fun listen(on: Boolean) { runCatching { if (on) la.registerCallback(callback, Handler(Looper.getMainLooper())) else la.unregisterCallback(callback) } }

    private fun sorted(v: List<AppItem>): List<AppItem> {
        val col = Collator.getInstance(Locale("ar"))
        return v.map { it to col.getCollationKey(Search.bare(it.name)) }.sortedWith(compareBy({ Search.group(it.first.name) }, { it.second }, { it.first.key })).map { it.first }
    }

    /** the list of last time; empty the very first time */
    fun remembered(): List<AppItem> {
        val v = runCatching {
            saved.readLines().mapNotNull { r ->
                val p = r.split('\t'); if (p.size != 4) return@mapNotNull null
                val cn = ComponentName.unflattenFromString(p[0]) ?: return@mapNotNull null
                val serial = p[1].toLongOrNull() ?: return@mapNotNull null
                AppItem(cn, um.getUserForSerialNumber(serial) ?: return@mapNotNull null, serial, p[3], p[2].toLongOrNull() ?: 0)
            }
        }.getOrDefault(emptyList())
        list = v
        return v
    }

    /** asks the phone; an app that did not change keeps its tile, so nothing blinks */
    @Synchronized fun reload(): List<AppItem> {
        val old = list.associateBy { it.key }
        val v = ArrayList<AppItem>()
        for (u in la.profiles) {
            val serial = um.getSerialNumberForUser(u)
            val all = runCatching { la.getActivityList(null, u) }.getOrDefault(emptyList())
            for (i in all) {
                val label = i.label?.toString()?.replace('\t', ' ')?.replace('\n', ' ')?.trim().orEmpty().ifEmpty { i.componentName.packageName }
                val stamp = runCatching { c.packageManager.getPackageInfo(i.componentName.packageName, 0).lastUpdateTime }.getOrDefault(i.firstInstallTime)
                val n = AppItem(i.componentName, u, serial, label, stamp)
                v.add(old[n.key]?.takeIf { it.label == label && it.stamp == stamp } ?: n)
            }
        }
        if (v.isEmpty()) return list
        list = sorted(v)
        runCatching {
            val t = File(saved.path + ".tmp")
            t.writeText(list.joinToString("\n") { "${it.cn.flattenToString()}\t${it.serial}\t${it.stamp}\t${it.label}" }); t.renameTo(saved)
        }
        return list
    }

    // ---- icons

    private fun iconFile(a: AppItem, d: Float, mono: Boolean) = File(icons, "${Integer.toHexString(a.key.hashCode())}-${a.key.length}-${a.stamp}-${(d * 100).toInt()}-${if (mono) 'm' else 'o'}.png")

    /** the icon as it lies in an orb: from the disk, or drawn now */
    fun icon(a: AppItem, d: Float, mono: Boolean): Bitmap? {
        val f = iconFile(a, d, mono)
        android.graphics.BitmapFactory.decodeFile(f.path)?.let { return Disk.up(it) }
        val info = runCatching { la.resolveActivity(Intent().setComponent(a.cn), a.user) }.getOrNull() ?: return null
        val b = runCatching { Icons.draw(c, info, d, mono) }.getOrNull() ?: return null
        runCatching { icons.mkdirs(); val t = File(f.path + ".tmp"); t.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; t.renameTo(f) }
        return Disk.up(b)
    }

    /** icons of apps that are gone or were updated */
    fun sweep(d: Float) {
        val keep = HashSet<String>()
        for (a in list) { keep.add(iconFile(a, d, true).name); keep.add(iconFile(a, d, false).name) }
        icons.listFiles()?.forEach { if (it.name !in keep) it.delete() }
    }

    // ---- what a menu can do

    fun shortcuts(a: AppItem): List<android.content.pm.ShortcutInfo> = runCatching {
        if (!la.hasShortcutHostPermission()) return emptyList()
        val q = LauncherApps.ShortcutQuery().setActivity(a.cn).setPackage(a.cn.packageName).setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST)
        la.getShortcuts(q, a.user).orEmpty().filter { it.isEnabled }.sortedWith(compareBy({ !it.isDeclaredInManifest }, { it.rank })).take(3)
    }.getOrDefault(emptyList())

    fun shortcutIcon(s: android.content.pm.ShortcutInfo, px: Int): Bitmap? = runCatching {
        la.getShortcutIconDrawable(s, 0)?.let { Icons.plain(it, px) }
    }.getOrNull()

    fun start(s: android.content.pm.ShortcutInfo) = runCatching { la.startShortcut(s, null, null) }.isSuccess
    fun start(a: AppItem, from: android.graphics.Rect, o: android.os.Bundle?) = runCatching { la.startMainActivity(a.cn, a.user, from, o) }.isSuccess
    fun info(a: AppItem) = runCatching { la.startAppDetailsActivity(a.cn, a.user, null, null) }.isSuccess

    // ---- the first time

    /** what most people reach for, as far as it is installed: phone, messages, browser, camera below; the rest above */
    fun usual(): List<String> {
        val pm = c.packageManager
        fun by(i: Intent) = pm.queryIntentActivities(i, 0).map { it.activityInfo.packageName }
        fun cat(x: String) = by(Intent(Intent.ACTION_MAIN).addCategory(x))
        fun ask(x: String, u: String? = null) = by(Intent(x).apply { if (u != null) data = android.net.Uri.parse(u) })
        val used = HashSet<String>()
        fun pick(p: List<String>): String {
            val best = p.sortedByDescending { it.startsWith("com.samsung") || it.startsWith("com.sec") }
            for (x in best) { val a = list.firstOrNull { it.cn.packageName == x && it.user == android.os.Process.myUserHandle() && it.key !in used } ?: continue; used.add(a.key); return a.key }
            return ""
        }
        val dock = listOf(pick(ask(Intent.ACTION_DIAL)), pick(cat(Intent.CATEGORY_APP_MESSAGING)), pick(ask(Intent.ACTION_VIEW, "https://example.com")), pick(ask(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)))
        val fav = listOf(
            pick(cat(Intent.CATEGORY_APP_GALLERY)), pick(listOf("com.whatsapp")), pick(listOf("com.google.android.youtube")), pick(ask(android.provider.AlarmClock.ACTION_SHOW_ALARMS)),
            pick(listOf("com.android.settings")).ifEmpty { pick(ask(android.provider.Settings.ACTION_SETTINGS)) }, pick(cat(Intent.CATEGORY_APP_MUSIC)), pick(cat(Intent.CATEGORY_APP_MAPS)), pick(cat(Intent.CATEGORY_APP_MARKET)),
        )
        return fav + dock
    }
}

object Icons {
    /** the picture is this wide (dp), the orb 58 */
    const val SIZE = 46f

    fun draw(c: Context, info: LauncherActivityInfo, d: Float, mono: Boolean): Bitmap {
        val own = info.user == android.os.Process.myUserHandle()
        val icon = info.getIcon(0) ?: c.packageManager.defaultActivityIcon
        if (mono && own) (icon as? AdaptiveIconDrawable)?.monochrome?.let { m -> sign(m, d)?.let { return it } }
        return colour(if (own) icon else c.packageManager.getUserBadgedIcon(icon, info.user), d)
    }

    /**
     * The one-colour layer, tinted. Apps leave very different margins round it, so what is really drawn is measured and
     * brought to one size. Null when there is nothing in it, or when it fills everything: then it is no sign.
     */
    fun sign(m: Drawable, d: Float): Bitmap? {
        val g = m.mutate()
        val n = 160
        val probe = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        g.setTint(Pal.TEXT)
        g.setBounds(0, 0, n, n); g.draw(Canvas(probe))
        val px = IntArray(n * n); probe.getPixels(px, 0, n, 0, 0, n, n)
        var x0 = n; var y0 = n; var x1 = -1; var y1 = -1; var ink = 0
        for (y in 0 until n) for (x in 0 until n) if ((px[y * n + x] ushr 24) > 40) { ink++; x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y) }
        val w = x1 - x0 + 1; val h = y1 - y0 + 1
        val side = maxOf(w, h)
        if (ink < 60 || side > n * 0.94f) return null
        // a full block looks larger than a thin sign of the same size
        val want = (if (ink > w * h * 0.78f) 24f else 28f) * d
        val k = want / side
        val s = (SIZE * d).toInt()
        val out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val full = (n * k).toInt()
        val l = (s / 2f - (x0 + w / 2f) * k).toInt(); val t = (s / 2f - (y0 + h / 2f) * k).toInt()
        g.setBounds(l, t, l + full, t + full); g.draw(Canvas(out))
        return out
    }

    /** its own icon, a little less colourful, small enough to leave the orb round it */
    private fun colour(i: Drawable, d: Float): Bitmap {
        val s = (SIZE * d).toInt(); val q = (35 * d).toInt(); val o = (s - q) / 2
        val out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val soft = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0.78f) }) }
        Canvas(out).apply { saveLayer(null, soft); i.setBounds(o, o, o + q, o + q); i.draw(this); restore() }
        return out
    }

    fun plain(i: Drawable, px: Int): Bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { i.setBounds(0, 0, px, px); i.draw(Canvas(it)) }
}
