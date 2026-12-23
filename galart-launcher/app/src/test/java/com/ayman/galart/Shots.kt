package com.ayman.galart

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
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
    private fun app(name: String, v: ImageVector, tint: Int = Pal.TEXT): Fake {
        val p = Path()
        fun walk(g: Iterable<androidx.compose.ui.graphics.vector.VectorNode>) { for (n in g) if (n is VectorPath) p.addPath(n.pathData.toPath().asAndroidPath()) else if (n is androidx.compose.ui.graphics.vector.VectorGroup) walk(n) }
        walk(v.root)
        return Fake(name) { s -> val q = Path(p); q.transform(Matrix().apply { setTranslate(-12f, -12f); postScale(s / 24f, s / 24f) }); drawPath(q, fill(tint)) }
    }

    /** an app without a monochrome layer keeps its own icon, a little less colourful */
    private fun colour(name: String, v: ImageVector, back: Int): Fake {
        val g = app(name, v, 0xFFE8E8E8.toInt())
        return Fake(name) { s -> val q = s * 0.62f; drawRoundRect(RectF(-q, -q, q, q), q * 0.55f, q * 0.55f, fill(back)); g.icon(this, s * 0.82f) }
    }

    private val I = androidx.compose.material.icons.Icons.Filled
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

    /** a software canvas refuses RuntimeShader unless told that this is wanted (tests only; a phone draws on the GPU) */
    internal fun wild(b: Bitmap): Canvas {
        val c = Canvas(b)
        var k: Class<*>? = c.javaClass
        while (k != null) { runCatching { k!!.getDeclaredMethod("setHwFeaturesInSwModeEnabled", Boolean::class.javaPrimitiveType).apply { isAccessible = true }.invoke(c, true) }; runCatching { k!!.getDeclaredField("mAllowHwFeaturesInSwMode").apply { isAccessible = true }.setBoolean(c, true) }; k = k.superclass }
        return c
    }

    internal fun shot(name: String, d: Float = this.d, draw: Canvas.() -> Unit) {
        val b = Bitmap.createBitmap((l.w * d).toInt(), (l.h * d).toInt(), Bitmap.Config.ARGB_8888)
        val c = wild(b)
        c.draw()
        val f = File(System.getProperty("shots.dir")!!, "$name.png")
        f.parentFile!!.mkdirs()
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    internal val screen = l
    internal val density = d

    internal fun scene(back: Backdrop, d: Float = this.d): HomeScene {
        val f = fonts()
        return HomeScene(l, d, f, HomeArt.make(l, d, { back })).apply {
            home.forEachIndexed { i, t -> put(i, t.tile(d)) }
            face(Face.make(l, d, Digits(f.latinBold, 68f), "21", "47")); date("الأربعاء 23 ديسمبر"); battery = 0.72f
        }
    }

    /** every world Home can stand on, asleep; [GALART_PICTURE] is a picture of his own, never in the repo */
    @Test fun looks() {
        scene(Backdrop.Armor).let { shot("A-armor") { it.draw(this, HomeState()) } }
        scene(Backdrop.Eclipse).let { shot("A-eclipse") { it.draw(this, HomeState()) } }
        val pic = System.getenv("GALART_PICTURE") ?: return
        scene(Backdrop.Picture(android.graphics.BitmapFactory.decodeFile(pic))).let { shot("A-picture") { it.draw(this, HomeState()) } }
    }
}

/** an app that is drawn, for the tests */
class Fake(val name: String, val icon: Canvas.(Float) -> Unit) {
    fun tile(d: Float) = Tile(name).also { it.icon = bitmap(d) }
    fun bitmap(d: Float): Bitmap { val n = (Icons.SIZE * d).toInt(); return Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888).also { Canvas(it).apply { translate(n / 2f, n / 2f); scale(d, d); icon(this, 27f) } } }
}
