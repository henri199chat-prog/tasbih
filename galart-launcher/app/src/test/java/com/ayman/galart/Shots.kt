package com.ayman.galart

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.core.content.res.ResourcesCompat
import com.ayman.galart.art.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Stage 1: the real drawing code of the app, on an S25 Ultra sized screen (1080 x 2340, 450 dpi). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Shots {
    private val d = 2.8125f
    private val l = Layout(384f, 832f)

    /** stand-ins for installed apps: generic glyphs, no brand's mark */
    private fun app(name: String, v: ImageVector, tint: Int = Pal.TEXT): AppArt {
        val p = Path()
        fun walk(g: Iterable<androidx.compose.ui.graphics.vector.VectorNode>) { for (n in g) if (n is VectorPath) p.addPath(n.pathData.toPath().asAndroidPath()) else if (n is androidx.compose.ui.graphics.vector.VectorGroup) walk(n) }
        walk(v.root)
        return AppArt(name) { s -> val q = Path(p); q.transform(Matrix().apply { setTranslate(-12f, -12f); postScale(s / 24f, s / 24f) }); drawPath(q, fill(tint)) }
    }

    /** an app without a monochrome layer keeps its own icon, a little less colourful */
    private fun colour(name: String, v: ImageVector, back: Int): AppArt {
        val g = app(name, v, 0xFFE8E8E8.toInt())
        return AppArt(name) { s -> val q = s * 0.62f; drawRoundRect(RectF(-q, -q, q, q), q * 0.55f, q * 0.55f, fill(back)); g.icon(this, s * 0.82f) }
    }

    private val I = Icons.Filled
    internal val home = listOf(
        app("الرسائل", I.ChatBubble), app("المعرض", I.Photo), app("Chrome", I.Language), app("الساعة", I.Schedule),
        app("الإعدادات", I.Settings), colour("الرسم", I.Brush, 0xFF7C6A52.toInt()), app("Maps", I.LocationOn), app("الموسيقى", I.MusicNote),
        app("الهاتف", I.Call), app("البريد", I.Mail), app("المتجر", I.ShoppingBag), app("الكاميرا", I.PhotoCamera),
    )
    internal val all = listOf(
        app("الإعدادات", I.Settings), app("البريد", I.Mail), app("التقويم", I.CalendarMonth), app("الحاسبة", I.Calculate),
        colour("الرسم", I.Brush, 0xFF7C6A52.toInt()), app("الرسائل", I.ChatBubble), app("الساعة", I.Schedule), app("الطقس", I.Cloud),
        app("الكاميرا", I.PhotoCamera), app("المتجر", I.ShoppingBag), app("المعرض", I.Photo), app("الملاحظات", I.EditNote),
        app("الملفات", I.Folder), app("الموسيقى", I.MusicNote), app("الهاتف", I.Call), app("Chrome", I.Language),
    )

    internal fun fonts(): Fonts {
        val c = RuntimeEnvironment.getApplication()
        fun f(id: Int) = ResourcesCompat.getFont(c, id)!!
        return Fonts(f(R.font.poppins_medium), f(R.font.poppins_bold), android.graphics.Typeface.create(f(R.font.cairo), 600, false))
    }

    internal fun shot(name: String, d: Float = this.d, draw: Canvas.() -> Unit) {
        val b = Bitmap.createBitmap((l.w * d).toInt(), (l.h * d).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        // a software canvas refuses RuntimeShader unless told that this is wanted (tests only; a phone draws on the GPU)
        var k: Class<*>? = c.javaClass
        while (k != null) { runCatching { k!!.getDeclaredMethod("setHwFeaturesInSwModeEnabled", Boolean::class.javaPrimitiveType).apply { isAccessible = true }.invoke(c, true) }; runCatching { k!!.getDeclaredField("mAllowHwFeaturesInSwMode").apply { isAccessible = true }.setBoolean(c, true) }; k = k.superclass }
        c.draw()
        val f = File(System.getProperty("shots.dir")!!, "$name.png")
        f.parentFile!!.mkdirs()
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** other ways Home could look, for him to choose from; [GALART_PICTURE] is a picture of his own, never in the repo */
    @Test fun looks() {
        val f = fonts()
        fun awake(): HomeState { val fx = l.w * 0.5f; val fy = l.favY(0) + 40; return HomeState().apply {
            touchX = fx; touchY = l.ringY + 60; touchR = 420f; touchE = 0.55f
            for (i in 0 until 12) { val p = (l.favorites + l.dock)[i]; orbE[i] = 0.1f + 0.6f * (1 - smooth(50f, 230f, kotlin.math.hypot(p.x - fx, p.y - fy))) }
            embers = Embers(40, l.w / 2, l.ringY + 70, 180f, 190f, 4); embersE = 0.8f
        } }
        val e = HomeScene(l, d, f, home, "21:47", "الأربعاء 23 ديسمبر", 0.72f, Backdrop.Eclipse)
        shot("A1-eclipse") { e.draw(this, HomeState()) }
        shot("A2-eclipse-awake") { e.draw(this, awake()) }
        val pic = System.getenv("GALART_PICTURE") ?: return
        states(HomeScene(l, d, f, home, "21:47", "الأربعاء 23 ديسمبر", 0.72f, Backdrop.Picture(android.graphics.BitmapFactory.decodeFile(pic))), f, "B")
    }

    @Test fun all() { val f = fonts(); states(HomeScene(l, d, f, home, "21:47", "الأربعاء 23 ديسمبر", 0.72f), f, "") }

    private fun states(scene: HomeScene, f: Fonts, p: String) {
        shot(p + "1-sealed") { scene.draw(this, HomeState()) }

        val fx = l.w * 0.86f
        val fy = l.favY(0) - 112f
        val awake = HomeState().apply {
            touchX = fx; touchY = fy; touchR = 250f; touchE = 0.55f
            for (i in 0 until 12) { val p = (l.favorites + l.dock)[i]; val q = kotlin.math.hypot(p.x - fx, p.y - fy); orbE[i] = 0.1f + 0.62f * (1 - smooth(60f, 240f, q)) }
            embers = Embers(26, fx, fy, 84f, 92f, 4); embersE = 0.85f
            bolts.add(Bolt(P(fx, fy), P(l.favorites[2].x + 14, l.favorites[2].y - l.orbR + 4), 31, 4.6f)); bolts.add(Bolt(P(fx, fy), P(l.favorites[3].x, l.favorites[3].y - l.orbR), 44, 3f)); boltE = 1f
        }
        shot(p + "2-awakened") { scene.draw(this, awake) }

        val drawer = DrawerScene(l, d, f, all, "ابحث عن تطبيق", "ابتثجحخدذرزسشصضطظعغفقكلمنهوي")
        shot(p + "3-drawer-half") {
            scene.draw(this, HomeState().apply { dim = 0.6f; rest = 0.22f })
            drawer.draw(this, l.h * 0.47f, 0.62f, 1f)
        }

        val tap = l.favorites[2]
        val launch = HomeState().apply {
            touchX = tap.x; touchY = tap.y; touchR = 330f; touchE = 0.9f; rest = 0.2f
            for (i in 0 until 12) { val p = (l.favorites + l.dock)[i]; orbE[i] = if (i == 2) 1f else 0.18f + 0.4f * (1 - smooth(60f, 260f, kotlin.math.hypot(p.x - tap.x, p.y - tap.y))) }
        }
        val slash = Slash(tap.x, tap.y, l.w, l.h)
        shot(p + "4-launch-slash") {
            save(); scale(d, d)
            slash.draw(this, 1f) { save(); scale(1 / d, 1 / d); scene.draw(this, launch); restore() }
            restore()
        }

        val front = 352f
        val wake = HomeState().apply {
            rest = 0f; waveR = front; waveFront = 1f; waveBehind = 0.3f; ringShown = 0.9f
            for (i in 0 until 12) { val p = (l.favorites + l.dock)[i]; val q = kotlin.math.hypot(p.x - l.w / 2, p.y - l.ringY); val on = 1 - smooth(front - 40, front + 16, q); orbIn[i] = on; orbE[i] = on * lerp(0.5f, 1f, smooth(front - 160, front - 20, q)) }
            embers = Embers(40, l.w / 2, l.ringY, 190f, 300f, 9, up = false); embersE = 0.8f
        }
        shot(p + "5-awakening") { scene.draw(this, wake) }
    }
}
