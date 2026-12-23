package com.ayman.galart

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import com.ayman.galart.art.*
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import android.os.Looper

/** The real [Stage] in a window, with fingers and a clock of its own. */
class Rig(val d: Float = 2.8125f, cols: Int = 4, picture: Bitmap? = System.getenv("GALART_PICTURE")?.let { BitmapFactory.decodeFile(it) }) : Stage.Host {
    val kit = Shots()
    val l = kit.screen
    private val me = android.os.Process.myUserHandle()
    fun item(f: Fake, i: Int) = AppItem(ComponentName("test.app$i", "test.app$i.Main"), me, 0, f.name, 1).also { it.tile.icon = f.bitmap(d) }
    val home = kit.home.mapIndexed { i, f -> item(f, i) }
    val all = kit.all.mapIndexed { i, f -> item(f, 100 + i) }
    val opened = ArrayList<String>(); var swapped: Pair<Int, Int>? = null; var settings = 0; val chosen = ArrayList<String>()
    val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    val stage: Stage
    var frames = 0
    private var down = 0L; private var now = 1000L

    init {
        Disk.gpu = false
        val f = kit.fonts()
        stage = Stage(activity, l, d, f, this)
        activity.setContentView(stage)
        stage.measure(View.MeasureSpec.makeMeasureSpec((l.w * d).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((l.h * d).toInt(), View.MeasureSpec.EXACTLY))
        stage.layout(0, 0, (l.w * d).toInt(), (l.h * d).toInt())
        val plan = DrawerPlan(l, cols)
        stage.show(kit.scene(picture?.let { Backdrop.Picture(it) } ?: Backdrop.Eclipse, d))
        stage.slots(home)
        stage.plates(OrbMenu.plates(d))
        stage.drawer(DrawerScene(l, d, f, plan, DrawerArt.make(l, d, plan.r), "ما لقيتش تطبيق بهذا الاسم"))
        stage.list(all)
    }

    override fun open(a: AppItem, from: Rect): Boolean { opened.add(a.label); return true }
    override fun choices(a: AppItem, slot: Int) = listOf("محادثة جديدة", "الكاميرا", "نحّي من الشاشة", "معلومات التطبيق", "احذف التطبيق").map { t -> Choice(t) { chosen.add(t) } }
    override fun swap(a: Int, b: Int) { swapped = a to b }
    override fun settings() { settings++ }

    fun finger(what: Int, x: Float, y: Float) {
        if (what == MotionEvent.ACTION_DOWN) down = now
        val e = MotionEvent.obtain(down, now, what, x * d, y * d, 0)
        stage.onTouchEvent(e); e.recycle()
    }

    private val sink = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
    /** lets time pass, frame by frame; [name] keeps the last one. True while something still moves. */
    fun pass(seconds: Float, name: String? = null, fps: Int = 60): Boolean {
        var more = false
        val n = maxOf(1, (seconds * fps).toInt())
        for (i in 0 until n) {
            now += 1000 / fps
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(1000L / fps))
            shadowOf(Looper.getMainLooper()).idle()
            if (i == n - 1 && name != null) kit.shot(name, d) { more = stage.frame(this, 1f / fps); stage.viewTreeObserver.dispatchOnPreDraw(); stage.words(this) }
            else more = stage.frame(kit.wild(sink), 1f / fps)
            frames++
        }
        return more
    }

    /** the words in the search field are a child view: drawn on top, as the window would */
    private fun Stage.words(c: android.graphics.Canvas) { for (i in 0 until childCount) { val v = getChildAt(i); if (v.visibility == View.VISIBLE) { c.save(); c.translate(v.x, v.y); c.clipRect(0, 0, v.width, v.height); c.translate(-v.scrollX.toFloat(), 0f); c.saveLayerAlpha(null, (255 * v.alpha).toInt()); v.draw(c); c.restore(); c.restore() } } }

    fun drag(x0: Float, y0: Float, x1: Float, y1: Float, seconds: Float = 0.2f) {
        finger(MotionEvent.ACTION_DOWN, x0, y0)
        val n = (seconds * 60).toInt()
        for (i in 1..n) { pass(1 / 60f); finger(MotionEvent.ACTION_MOVE, lerp(x0, x1, i / n.toFloat()), lerp(y0, y1, i / n.toFloat())) }
    }
    fun lift(x: Float, y: Float) = finger(MotionEvent.ACTION_UP, x, y)
    fun tap(x: Float, y: Float) { finger(MotionEvent.ACTION_DOWN, x, y); pass(0.05f); lift(x, y) }
    fun type(s: String) { (stage.getChildAt(0) as android.widget.EditText).setText(s) }
}
