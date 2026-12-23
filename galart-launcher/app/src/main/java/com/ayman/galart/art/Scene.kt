package com.ayman.galart.art

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/** Everything a frame of Home depends on besides what is baked. Reused, never made while drawing. */
class HomeState {
    var rest = 0.1f
    var touchX = 0f; var touchY = 0f; var touchR = 1f; var touchE = 0f
    var waveR = 0f; var waveFront = 0f; var waveBehind = 0f
    /** charging: where the wave is (dp) and its energy */
    var riseY = 0f; var riseE = 0f
    var ringShown = 1f
    /** how much of the ring's light is left (a nearly empty battery) */
    var ringLight = 1f
    var dim = 1f
    /** how much of the clock is there (the awakening) */
    var clockIn = 1f
    /** a new minute: the old numbers go (0..1), and the light in the cut */
    var turn = 1f; var heal = 0f
    /** tilt, dp */
    var tiltX = 0f; var tiltY = 0f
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
    /** an orb that is not in its place now (it is carried, or its menu is open) */
    var away = -1
}

/** What is baked for Home: [keep] may answer with what was baked before. None of it depends on the apps or the hour. */
class HomeArt(val base: Bitmap, val light: Bitmap, val body: Bitmap, val rims: List<Bitmap>, val ring: Bitmap) {
    companion object {
        const val RIMS = 6

        fun make(l: Layout, d: Float, back: () -> Backdrop, keep: (String, () -> Bitmap) -> Bitmap = { _, b -> b() }): HomeArt {
            // the picture is opened only when something must be baked from it
            val b by lazy(back)
            return HomeArt(
                keep("base") { base(l, d, b) }, keep("light") { light(l, d, b) }, keep("body") { Orbs.body(l.orbR * d) },
                List(RIMS) { i -> keep("rim$i") { Orbs.rim(l.orbR * d, i) } }, keep("ring") { Orbs.ring(l.ringR, d) },
            )
        }

        /** the world alone, for a wallpaper: other words and another clock lie on it */
        fun bare(l: Layout, d: Float, back: () -> Backdrop, keep: (String, () -> Bitmap) -> Bitmap): Pair<Bitmap, Bitmap> { val b by lazy(back); return keep("wall") { base(l, d, b, true) } to keep("fire") { light(l, d, b, true) } }

        private fun base(l: Layout, d: Float, back: Backdrop, bare: Boolean = false): Bitmap {
            val pw = (l.w * d).toInt(); val ph = (l.h * d).toInt()
            val out = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
            Canvas(out).apply {
                scale(d, d)
                val band = Marks.dock(l)
                when (back) {
                    is Backdrop.Armor -> {
                        drawColor(Pal.mix(Pal.BG, Pal.DARK_RED, 0.07f))
                        Plates.wings(this, l); Plates.armor(this, l)
                        burn(this, Marks.home(l)); groove(this, Cracks.home(l))
                        Plates.dock(this, l)
                    }
                    is Backdrop.Eclipse -> EclipseArt.paint(this, l, EclipseArt.smoke(l, pw, ph))
                    is Backdrop.Picture -> PictureArt.paint(this, l, back, bare)
                }
                if (bare) return@apply
                if (back is Backdrop.Armor) burn(this, band) else drawPath(band, fill(Pal.mix(0xFF000000.toInt(), Pal.DARK_RED, 0.3f)))
                if (back is Backdrop.Armor) for (q in l.quiet) Plates.name(this, q.left, q.top, q.width(), q.height())
            }
            return out
        }

        private fun light(l: Layout, d: Float, back: Backdrop, bare: Boolean = false): Bitmap {
            val pw = (l.w * d).toInt(); val ph = (l.h * d).toInt()
            val white = fill(0xFFFFFFFF.toInt())
            val band = Marks.dock(l)
            val sky = when (back) {
                is Backdrop.Armor -> Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888).also { Canvas(it).apply { scale(d, d); Plates.wings(this, l); Plates.armor(this, l) } }
                is Backdrop.Eclipse -> EclipseArt.sky(l, pw, ph)
                is Backdrop.Picture -> null
            }
            return LightMap.bake(pw, ph, d, if (bare) emptyList() else l.quiet + RectF(l.w / 2 - 80, l.ringY - 34, l.w / 2 + 80, l.ringY + 34), near = 0.75f, wide = 0.6f, sky = sky, embers = (back as? Backdrop.Picture)?.let { PictureArt.embers(l, it, pw, ph, bare) }) {
                if (back is Backdrop.Armor) {
                    drawPath(Marks.home(l), white); drawPath(Cracks.path(Cracks.home(l)), white)
                    // the dock lies over what is under it, and has its own band
                    drawRect(10f, l.dockTop + 2, l.w - 10, l.dockBottom, Paint().apply { blendMode = android.graphics.BlendMode.CLEAR })
                } else if (back is Backdrop.Eclipse) EclipseArt.light(this, l, white)
                if (!bare) drawPath(band, white)
            }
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
    }
}

/** The numbers of one minute, and the light in the cut that goes through them. Made off the main thread. */
class Face(val numbers: Bitmap, val light: GlowShader) {
    companion object {
        fun make(l: Layout, d: Float, digits: Digits, hh: String, mm: String): Face {
            val s = (l.ringR * 2 * d).toInt()
            val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            val m = l.ringR
            val seed = (hh + mm).toInt()
            var cuts = Path()
            Canvas(b).apply {
                scale(d, d)
                cuts = digits.draw(this, hh, m, m - digits.cap / 2 - 5f, 3 + seed / 100)
                cuts.addPath(digits.draw(this, mm, m, m + digits.cap / 2 + 5f, 8 + seed % 100))
            }
            val white = fill(0xFFFFFFFF.toInt())
            return Face(b, GlowShader(LightMap.bake(s, s, d, wide = 0.5f) { drawPath(cuts, white) }))
        }
    }
}

class HomeScene(val l: Layout, private val d: Float, private val fonts: Fonts, private val art: HomeArt) {
    private val pw = l.w * d
    private val ph = l.h * d
    val spots = l.favorites + l.dock
    private val shader = ArmorShader(art.base, art.light)
    private val rims = art.rims.map { GlowShader(it) }
    private val rimSize = art.body.width.toFloat()
    private val ring = GlowShader(art.ring)
    private var date: Label? = null
    private var face: Face? = null
    private var old: Face? = null
    var battery = 1f
    /** 0..7 favourites, 8..11 the dock; null = nothing there */
    val tiles = arrayOfNulls<Tile>(12)

    fun put(i: Int, t: Tile?) { if (t != null && t.home == null) t.home = Label(t.name, fonts, 74f); tiles[i] = t }
    fun date(s: String) { date = Label(s, fonts, 190f, 13f) }
    fun face(f: Face) { old = face; face = f }

    fun draw(c: Canvas, s: HomeState) {
        shader.rest(s.rest)
        shader.touch(s.touchX * d, s.touchY * d, s.touchR * d, s.touchE)
        shader.wave(l.w / 2 * d, l.ringY * d, s.waveR * d, s.waveFront, s.waveBehind)
        shader.rise(s.riseY * d, s.riseE)
        shader.dim(s.dim)
        shader.parallax(-s.tiltX * 0.5f * d, -s.tiltY * 0.5f * d)
        shader.live(s.time, s.live, s.black, d, l.dockTop * d)
        c.drawRect(0f, 0f, pw, ph, shader.paint)
        if (s.ringShown > 0f) clock(c, s)
        if (s.debrisE > 0f) c.saved { scale(d, d); translate(s.tiltX, s.tiltY); s.debris?.draw(this, s.time, s.debrisE * s.dim) }
        s.burst?.draw(c)
        for (i in 0 until s.arms.size) s.arms[i].draw(c)
        if (s.boltE > 0f) c.saved { scale(d, d); for (i in 0 until s.bolts.size) s.bolts[i].draw(this, s.boltE) }
        for (i in spots.indices) if (i != s.away) tiles[i]?.let { orb(c, it, i, spots[i].x, spots[i].y, s.orbE[i] * s.dim, s.orbIn[i], s.dim) }
        // words last: nothing ever lies over them
        c.saved {
            scale(d, d)
            val a = s.dim * (1 - 0.8f * s.black)
            for (i in 0 until 8) if (i != s.away) tiles[i]?.home?.draw(this, spots[i].x, spots[i].y + l.labelDrop, a * s.orbIn[i])
            date?.draw(this, l.w / 2, l.dateY, a * s.clockIn)
        }
        if (s.embersE > 0f) c.saved { scale(d, d); s.embers?.draw(this, s.embersE) }
    }

    private fun clock(c: Canvas, s: HomeState) {
        var e = s.rest * 2.4f
        for (x in s.orbE) e = maxOf(e, x * 0.35f + s.rest * 2.4f)
        ring.set((if (s.waveR > 0f) 0.85f else e.coerceIn(0f, 1f)) * s.dim * s.ringLight, battery * s.ringShown)
        Orbs.draw(c, art.ring, ring.paint, l.w / 2 * d, l.ringY * d)
        if (s.turn < 1f) old?.let { face(c, it, s, 1 - s.turn, 0f) }
        face?.let { face(c, it, s, if (old == null) 1f else s.turn, s.heal) }
    }

    private fun face(c: Canvas, f: Face, s: HomeState, a: Float, heal: Float) {
        c.saved {
            translate(l.w / 2 * d - f.numbers.width / 2f, l.ringY * d - f.numbers.height / 2f)
            IMG.alpha = (255 * s.dim * s.clockIn * a).toInt()
            drawBitmap(f.numbers, 0f, 0f, IMG)
            f.light.set((if (s.waveR > 0f) s.waveFront * s.clockIn else maxOf(s.rest, heal) * s.dim) * a)
            drawRect(0f, 0f, f.numbers.width.toFloat(), f.numbers.height.toFloat(), f.light.paint)
        }
    }

    /** an orb anywhere (dp): in its place, carried by a finger, or cracked open under its menu */
    fun orb(c: Canvas, t: Tile, i: Int, x: Float, y: Float, e: Float, shown: Float = 1f, dim: Float = 1f) {
        if (shown <= 0f) return
        IMG.alpha = (255 * shown).toInt()
        Orbs.draw(c, art.body, IMG, x * d, y * d)
        IMG.alpha = (255 * shown * dim).toInt()
        t.icon?.let { Orbs.draw(c, it, IMG, x * d, y * d) }
        val g = rims[i % rims.size]
        g.set(e)
        c.saved { translate(x * d - rimSize / 2, y * d - rimSize / 2); drawRect(0f, 0f, rimSize, rimSize, g.paint) }
    }

    private companion object { val IMG = Paint(Paint.FILTER_BITMAP_FLAG) }
}
