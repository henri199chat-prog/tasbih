package com.ayman.galart.art

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface

/** One app as the art needs it: its name, and how to draw its icon in a square of the given size around 0,0 (dp). */
class AppArt(val name: String, val icon: Canvas.(size: Float) -> Unit)

class Fonts(val latin: Typeface, val latinBold: Typeface, val arabic: Typeface) {
    fun of(s: String): Typeface = if (s.any { it in '\u0600'..'\u06FF' }) arabic else latin
}

/** Everything a frame of Home depends on besides what is baked. Reused, never made while drawing. */
class HomeState {
    var rest = 0.1f
    var touchX = 0f; var touchY = 0f; var touchR = 1f; var touchE = 0f
    var waveR = 0f; var waveFront = 0f; var waveBehind = 0f
    var ringShown = 1f
    var dim = 1f
    /** how much of the clock is there (the awakening) */
    var clockIn = 1f
    var embers: Embers? = null
    var embersE = 0f
    val bolts = ArrayList<Bolt>()
    var boltE = 0f
    /** the power awake: seconds, how much the fire moves, the black instant, and what is out there */
    var time = 0f; var live = 0f; var black = 0f
    val arms = ArrayList<AntiMagic>()
    var burst: Burst? = null
    var debris: Debris? = null; var debrisE = 0f
    /** each orb: its energy, and how much of it is there at all (the awakening) */
    val orbE = FloatArray(12) { 0.1f }
    val orbIn = FloatArray(12) { 1f }
}

class HomeScene(val l: Layout, private val d: Float, private val fonts: Fonts, val apps: List<AppArt>, clock: String, date: String, private val battery: Float, back: Backdrop = Backdrop.Armor) {
    private val pw = (l.w * d).toInt()
    private val ph = (l.h * d).toInt()
    private val words = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Pal.TEXT; textAlign = Paint.Align.CENTER }
    private val spots = l.favorites + l.dock
    private val quiet = ArrayList<RectF>()
    private val shader: ArmorShader
    private val body = Orbs.body(l.orbR * d)
    private val rims = List(6) { GlowShader(Orbs.rim(l.orbR * d, it)) }
    private val rimSize = body.width.toFloat()
    private val icons: List<Bitmap>
    private val ringBmp: Bitmap = Orbs.ring(l.ringR, d)
    private val ring: GlowShader = GlowShader(ringBmp)
    private val numbers: Bitmap
    private val numberLight: GlowShader

    init {
        val veins = Cracks.home(l)
        l.favorites.forEachIndexed { i, p -> quiet.add(nameBox(apps[i].name, p.x, p.y + l.labelDrop, 84f)) }
        val dateBox = nameBox(date, l.w / 2, l.ringY + l.ringR + 36f, 200f, 13f)
        quiet.add(dateBox)
        quiet.add(RectF(l.w / 2 - 80, l.ringY - 34, l.w / 2 + 80, l.ringY + 34))

        val armor = back is Backdrop.Armor
        val marks = Marks.home(l)
        val band = Marks.dock(l)
        val sky = if (armor) Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888).also { Canvas(it).apply { scale(d, d); Plates.wings(this, l); Plates.armor(this, l) } }
        else if (back is Backdrop.Eclipse) EclipseArt.sky(l, pw, ph) else null
        val base = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        Canvas(base).apply {
            scale(d, d)
            when (back) {
                is Backdrop.Armor -> {
                    drawColor(Pal.mix(Pal.BG, Pal.DARK_RED, 0.07f))
                    save(); scale(1 / d, 1 / d); drawBitmap(sky!!, 0f, 0f, null); restore()
                    burn(this, marks)
                    groove(this, veins)
                    Plates.dock(this, l)
                }
                is Backdrop.Eclipse -> EclipseArt.paint(this, l, EclipseArt.smoke(l, pw, ph))
                is Backdrop.Picture -> PictureArt.paint(this, l, back.image)
            }
            if (armor) burn(this, band) else drawPath(band, fill(Pal.mix(0xFF000000.toInt(), Pal.DARK_RED, 0.3f)))
            if (armor) {
                for (i in 0 until 8) Plates.name(this, quiet[i].left, quiet[i].top, quiet[i].width(), quiet[i].height())
                Plates.name(this, dateBox.left, dateBox.top, dateBox.width(), dateBox.height())
            }
            l.favorites.forEachIndexed { i, p -> word(this, apps[i].name, p.x, p.y + l.labelDrop, 84f) }
            word(this, date, l.w / 2, l.ringY + l.ringR + 36f, 200f, 13f)
        }
        val white = fill(0xFFFFFFFF.toInt())
        val light = LightMap.bake(pw, ph, d, quiet, near = 0.75f, wide = 0.6f, sky = sky, embers = (back as? Backdrop.Picture)?.let { PictureArt.embers(l, it.image, pw, ph) }) {
            if (armor) {
                drawPath(marks, white); drawPath(Cracks.path(veins), white)
                // the dock lies over what is under it, and has its own band
                drawRect(10f, l.dockTop + 2, l.w - 10, l.dockBottom, Paint().apply { blendMode = android.graphics.BlendMode.CLEAR })
            } else if (back is Backdrop.Eclipse) EclipseArt.light(this, l, white)
            drawPath(band, white)
        }
        shader = ArmorShader(base, light)
        icons = apps.map { iconBitmap(it, d) }

        val n = Digits(fonts.latinBold, 68f)
        val s = (l.ringR * 2 * d).toInt()
        numbers = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        var cuts = Path()
        Canvas(numbers).apply {
            scale(d, d)
            val m = l.ringR
            val (hh, mm) = clock.split(":")
            cuts = n.draw(this, hh, m, m - n.cap / 2 - 5f, 3)
            cuts.addPath(n.draw(this, mm, m, m + n.cap / 2 + 5f, 8))
        }
        numberLight = GlowShader(LightMap.bake(s, s, d, wide = 0.5f) { drawPath(cuts, white) })
    }

    /** a mark is burnt in: sunk, black around its edge, dull inside while there is no light */
    private fun burn(c: Canvas, p: Path) {
        c.drawPath(p, line(0xFF000000.toInt(), 3.4f).apply { strokeJoin = Paint.Join.ROUND })
        c.saved { translate(0.9f, 1.2f); drawPath(p, line(Pal.alpha(Pal.EDGE, 0.5f), 0.9f)) }
        c.drawPath(p, fill(Pal.mix(0xFF000000.toInt(), Pal.DARK_RED, 0.25f)))
    }

    /** the cracks are there without any light too: a black groove with one cold lip */
    private fun groove(c: Canvas, v: List<Vein>) {
        c.saved { translate(0.8f, 1f); drawPath(Cracks.path(v, 0.5f), fill(Pal.alpha(Pal.EDGE, 0.38f))) }
        c.drawPath(Cracks.path(v, 1.3f), fill(0xFF000000.toInt()))
    }

    private fun prep(s: String, max: Float, size: Float): Float {
        words.typeface = fonts.of(s)
        words.textSize = size
        val w = words.measureText(s)
        if (w > max) words.textSize = size * max / w
        return minOf(w, max)
    }

    private fun nameBox(s: String, x: Float, y: Float, max: Float, size: Float = 12f): RectF {
        val w = prep(s, max - 12, size) + 14
        return RectF(x - w / 2, y - size * 0.82f, x + w / 2, y + size * 0.82f)
    }

    private fun word(c: Canvas, s: String, x: Float, y: Float, max: Float, size: Float = 12f) {
        prep(s, max - 12, size)
        c.drawText(s, x, y - (words.ascent() + words.descent()) / 2, words)
    }

    fun draw(c: Canvas, s: HomeState) {
        shader.rest(s.rest)
        shader.touch(s.touchX * d, s.touchY * d, s.touchR * d, s.touchE)
        shader.wave(l.w / 2 * d, l.ringY * d, s.waveR * d, s.waveFront, s.waveBehind)
        shader.dim(s.dim)
        shader.live(s.time, s.live, s.black, d, l.dockTop * d)
        c.drawRect(0f, 0f, pw.toFloat(), ph.toFloat(), shader.paint)
        if (s.ringShown > 0f) {
            ring.set((if (s.waveR > 0f) 0.85f else (s.orbE.max() * 0.35f + s.rest * 2.4f).coerceIn(0f, 1f)) * s.dim, battery * s.ringShown)
            Orbs.draw(c, ringBmp, ring.paint, l.w / 2 * d, l.ringY * d)
            c.saved {
                translate(l.w / 2 * d - numbers.width / 2f, l.ringY * d - numbers.height / 2f)
                IMG.alpha = (255 * s.dim * s.clockIn).toInt()
                drawBitmap(numbers, 0f, 0f, IMG)
                numberLight.set(if (s.waveR > 0f) s.waveFront * s.clockIn else s.rest * s.dim)
                drawRect(0f, 0f, numbers.width.toFloat(), numbers.height.toFloat(), numberLight.paint)
            }
        }
        if (s.debrisE > 0f) c.saved { scale(d, d); s.debris?.draw(this, s.time, s.debrisE * s.dim) }
        s.burst?.draw(c)
        for (a in s.arms) a.draw(c)
        if (s.boltE > 0f) c.saved { scale(d, d); for (b in s.bolts) b.draw(this, s.boltE) }
        for (i in spots.indices) orb(c, i, s)
        if (s.embersE > 0f) c.saved { scale(d, d); s.embers?.draw(this, s.embersE) }
    }

    private fun orb(c: Canvas, i: Int, s: HomeState) {
        val x = spots[i].x * d
        val y = spots[i].y * d
        if (s.orbIn[i] <= 0f) return
        IMG.alpha = (255 * s.orbIn[i]).toInt()
        Orbs.draw(c, body, IMG, x, y)
        IMG.alpha = (255 * s.orbIn[i] * s.dim).toInt()
        Orbs.draw(c, icons[i], IMG, x, y)
        val g = rims[i % rims.size]
        g.set(s.orbE[i] * s.dim)
        c.saved { translate(x - rimSize / 2, y - rimSize / 2); drawRect(0f, 0f, rimSize, rimSize, g.paint) }
    }

    companion object {
        private val IMG = Paint(Paint.FILTER_BITMAP_FLAG)
        fun iconBitmap(a: AppArt, d: Float, size: Float = 27f): Bitmap {
            val n = (size * 1.2f * d).toInt()
            return Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888).also { Canvas(it).apply { translate(n / 2f, n / 2f); scale(d, d); a.icon(this, size) } }
        }
    }
}

/** The drawer: the cloak, and the apps that lie on it. [y] is where its edge is (dp from the top). */
class DrawerScene(private val l: Layout, private val d: Float, private val fonts: Fonts, private val apps: List<AppArt>, private val hint: String, letters: String) {
    private val r = 26f
    private val cols = 4
    private val cellH = 98f
    private val cloak = Cloak(l.w, l.h, bare = true)
    private val far = Cloak(l.w, l.h, back = true)
    private val glowTop = 150f
    private val glowBmp: Bitmap
    private val glow: GlowShader
    private val body = Orbs.body(r * d)
    private val rims = List(6) { GlowShader(Orbs.rim(r * d, 20 + it)) }
    private val icons = apps.map { HomeScene.iconBitmap(it, d, 25f) }
    private val words = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Pal.TEXT; textAlign = Paint.Align.CENTER; textSize = 12f }
    private val rail = letters
    private val search: Bitmap

    init {
        val white = fill(0xFFFFFFFF.toInt())
        glowBmp = LightMap.bake((l.w * d).toInt(), (260 * d).toInt(), d, near = 0.8f, wide = 1.1f) {
            translate(0f, glowTop); drawPath(cloak.rim, white); drawPath(cloak.shardRim, white)
        }
        glow = GlowShader(glowBmp)
        FADE.shader = android.graphics.LinearGradient(0f, (l.h - 136) * d, 0f, (l.h - 100) * d, 0x00040405, 0xFF040405.toInt(), android.graphics.Shader.TileMode.CLAMP)
        search = Bitmap.createBitmap((l.w * d).toInt(), (90 * d).toInt(), Bitmap.Config.ARGB_8888)
        Canvas(search).apply {
            scale(d, d)
            Plates.plate(this, listOf(P(14f, 22f), P(24f, 12f), P(l.w * 0.58f, 12f), P(l.w * 0.61f, 18f), P(l.w - 26, 18f), P(l.w - 14, 30f), P(l.w - 14, 58f), P(l.w - 25, 69f), P(l.w * 0.34f, 69f), P(l.w * 0.31f, 64f), P(24f, 64f), P(14f, 54f)), 1.12f, 903, engrave = false)
            words.typeface = fonts.of(hint); words.textSize = 14f; words.textAlign = Paint.Align.RIGHT
            words.color = Pal.mix(Pal.EDGE, Pal.TEXT, 0.62f)
            drawText(hint, l.w - 62, 41f - (words.ascent() + words.descent()) / 2, words)
            words.textAlign = Paint.Align.CENTER; words.textSize = 12f; words.color = Pal.TEXT
            // a glass: a cut ring and a blade for its handle
            drawCircle(l.w - 41, 38f, 6.4f, line(Pal.TEXT, 1.7f))
            drawPath(Path().taper(listOf(P(l.w - 36.6f, 42.8f), P(l.w - 29.5f, 50f)), 2.8f, 0.8f), fill(Pal.TEXT))
        }
    }

    fun draw(c: Canvas, y: Float, e: Float, open: Float) {
        // the light is behind the cloth: first the glow, then the black over it, then the thin lit edge
        glow.set(e)
        c.saved { translate(0f, y * d); scale(d, d); far.draw(this, e) }
        c.saved { translate(0f, (y - glowTop) * d); drawRect(0f, 0f, glowBmp.width.toFloat(), glowBmp.height.toFloat(), glow.paint) }
        c.saved { translate(0f, y * d); scale(d, d); cloak.draw(this, e) }
        val railW = 30f
        val cw = (l.w - railW - 14) / cols
        for (i in apps.indices) {
            val row = i / cols
            // right to left, as he reads
            val x = l.w - 8 - cw * (i % cols + 0.5f)
            val cy = y + 88f + row * cellH
            if (cy > l.h + 40) break
            Orbs.draw(c, body, null, x * d, cy * d)
            Orbs.draw(c, icons[i], null, x * d, cy * d)
            val g = rims[(i * 5 + row) % rims.size]
            g.set(0.1f)
            c.saved { translate(x * d - body.width / 2f, cy * d - body.height / 2f); drawRect(0f, 0f, body.width.toFloat(), body.height.toFloat(), g.paint) }
            c.saved {
                scale(d, d)
                val s = apps[i].name
                words.typeface = fonts.of(s); words.textSize = 12f; words.color = Pal.TEXT
                val w = words.measureText(s)
                if (w > cw - 6) words.textSize = 12f * (cw - 6) / w
                drawText(s, x, cy + r + 17 - (words.ascent() + words.descent()) / 2, words)
            }
        }
        c.saved {
            scale(d, d)
            words.typeface = fonts.arabic; words.textSize = 11f; words.color = Pal.mix(Pal.EDGE, Pal.TEXT, 0.55f)
            val top = y + 66f
            val step = 21f
            for (i in rail.indices) { val yy = top + i * step; if (yy < l.h - 110) drawText(rail, i, i + 1, 19f, yy, words) }
        }
        // the search plate waits at the thumb
        SEARCH.alpha = (255 * open).toInt()
        c.saved { drawRect(0f, (l.h - 100) * d, l.w * d, l.h * d, FLOOR); drawRect(0f, (l.h - 136) * d, l.w * d, (l.h - 100) * d, FADE); drawBitmap(search, 0f, (l.h - 98) * d, SEARCH) }
    }

    private companion object {
        val SEARCH = Paint(Paint.FILTER_BITMAP_FLAG)
        val FLOOR = fill(0xFF040405.toInt())
        val FADE = Paint()
    }
}
