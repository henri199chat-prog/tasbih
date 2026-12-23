package com.ayman.galart.art

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

/** Where things are in the drawer. [y] is always the edge of the cloth, dp from the top. No Android in here: it is tested. */
class DrawerPlan(val l: Layout, val cols: Int) {
    val r = if (cols > 4) 24f else 26f
    val cellH = 98f
    val closedY = l.h + 100f
    val openY = l.top + 44f
    val first = 88f
    val rail = 30f
    val cw = (l.w - rail - 14) / cols
    /** the list is seen from here (under the edge) */
    val clip = 46f

    /** right to left, as he reads */
    fun x(i: Int) = l.w - 8 - cw * (i % cols + 0.5f)
    fun row(i: Int) = i / cols
    fun rows(n: Int) = (n + cols - 1) / cols

    /** how far the list goes when it can be seen down to [floor] */
    fun maxScroll(n: Int, y: Float, floor: Float): Float = if (n == 0) 0f else maxOf(0f, y + first + (rows(n) - 1) * cellH + r + 34 - floor)

    fun hit(px: Float, py: Float, y: Float, scroll: Float, floor: Float, n: Int): Int {
        if (py < y + clip || py > floor || px < l.w - 8 - cw * cols || px > l.w - 8) return -1
        val col = ((l.w - 8 - px) / cw).toInt().coerceIn(0, cols - 1)
        val v = (py - y - first + scroll + cellH * 0.42f) / cellH
        if (v < 0) return -1
        val i = v.toInt() * cols + col
        return if (i < n) i else -1
    }

    /** the letters of the rail are spread between these */
    fun railTop(y: Float) = y + 66f
    fun railStep(letters: Int, y: Float, floor: Float) = if (letters == 0) 0f else minOf(24f, (floor - 14 - railTop(y)) / letters)
    fun railAt(py: Float, letters: Int, y: Float, floor: Float): Int = if (letters == 0) -1 else ((py - railTop(y)) / railStep(letters, y, floor) + 0.5f).toInt().coerceIn(0, letters - 1)
}

/** What of the drawer is baked. */
class DrawerArt(val far: Bitmap, val glow: Bitmap, val cloth: Bitmap, val hem: Bitmap, val orbs: List<Bitmap>, val rims: List<Bitmap>, val plate: Bitmap) {
    companion object {
        /** how far above and below the edge the pictures reach (dp) */
        const val UP = 150f
        private const val H = 330f

        fun make(l: Layout, d: Float, r: Float, keep: (String, () -> Bitmap) -> Bitmap = { _, b -> b() }): DrawerArt {
            val cloak by lazy { Cloak(l.w, l.h, bare = true) }
            fun part(draw: Canvas.() -> Unit) = Bitmap.createBitmap((l.w * d).toInt(), (H * d).toInt(), Bitmap.Config.ARGB_8888).also { Canvas(it).apply { scale(d, d); translate(0f, UP); draw() } }
            val body by lazy { Orbs.body(r * d) }
            val rims = List(HomeArt.RIMS) { i -> keep("drim$r-$i") { Orbs.rim(r * d, 20 + i) } }
            return DrawerArt(
                keep("dfar") { part { Cloak(l.w, l.h, back = true).cloth(this) } },
                keep("dglow") { LightMap.bake((l.w * d).toInt(), (H * d).toInt(), d, near = 0.8f, wide = 1.1f) { translate(0f, UP); val w = fill(0xFFFFFFFF.toInt()); drawPath(cloak.rim, w); drawPath(cloak.shardRim, w) } },
                keep("dcloth") { part { cloak.cloth(this) } },
                keep("dhem") { part { cloak.hem(this) } },
                // an orb at rest never changes here: body and rim in one picture, so scrolling only moves pictures
                List(HomeArt.RIMS) { i -> keep("dorb$r-$i") { Glow.onto(body, rims[i], 0.1f) } },
                rims,
                keep("dplate") { plate(l, d) },
            )
        }

        private fun plate(l: Layout, d: Float): Bitmap = Bitmap.createBitmap((l.w * d).toInt(), (90 * d).toInt(), Bitmap.Config.ARGB_8888).also {
            Canvas(it).apply {
                scale(d, d)
                Plates.plate(this, listOf(P(14f, 22f), P(24f, 12f), P(l.w * 0.58f, 12f), P(l.w * 0.61f, 18f), P(l.w - 26, 18f), P(l.w - 14, 30f), P(l.w - 14, 58f), P(l.w - 25, 69f), P(l.w * 0.34f, 69f), P(l.w * 0.31f, 64f), P(24f, 64f), P(14f, 54f)), 1.12f, 903, engrave = false)
                // a glass: a cut ring and a blade for its handle
                drawCircle(l.w - 41, 38f, 6.4f, line(Pal.TEXT, 1.7f))
                drawPath(Path().taper(listOf(P(l.w - 36.6f, 42.8f), P(l.w - 29.5f, 50f)), 2.8f, 0.8f), fill(Pal.TEXT))
            }
        }
    }
}

class DrawerState {
    var y = 0f; var scroll = 0f; var e = 0.25f
    /** how much of the search plate is there, and where the list ends (the keyboard pushes it up) */
    var open = 0f; var floor = 0f
    /** searching: how many of the first are matches (-1 = not searching), how far the others have sunk, the best one's light */
    var found = -1; var sink = 0f; var best = 0f
    /** the letter under the finger on the rail, or -1 */
    var letter = -1
    var away = -1
}

/** The drawer: the cloak, and the apps that lie on it. */
class DrawerScene(private val l: Layout, private val d: Float, private val fonts: Fonts, val plan: DrawerPlan, private val art: DrawerArt, private val nothing: String) {
    var tiles: List<Tile> = emptyList()
        set(v) { for (t in v) name(t); field = v }
    /** the letters that lead somewhere, one string each */
    var letters: List<Label> = emptyList()
        private set
    private val glow = GlowShader(art.glow)
    private val rims = art.rims.map { GlowShader(it) }
    private val none = Label(nothing, fonts, 260f, 14f)
    private val half = art.orbs[0].width / 2f
    private val fadeTop = Paint().apply { shader = LinearGradient(0f, 0f, 0f, 22 * d, Cloak.INK, Cloak.INK and 0xFFFFFF, Shader.TileMode.CLAMP) }
    private val fadeLow = Paint().apply { shader = LinearGradient(0f, 0f, 0f, 36 * d, Cloak.INK and 0xFFFFFF, Cloak.INK, Shader.TileMode.CLAMP) }
    private val ink = fill(Cloak.INK)
    private val iconDst = android.graphics.RectF()

    private fun name(t: Tile) { if (t.drawer == null) t.drawer = Label(t.name, fonts, plan.cw - 6) }
    fun letters(v: List<String>) { letters = v.map { Label(it, fonts, 20f, 11f) } }

    fun draw(c: Canvas, s: DrawerState) {
        val w = l.w * d
        val top = (s.y - DrawerArt.UP) * d
        // the light is behind the cloth: first the glow, then the black over it, then the thin lit edge
        c.drawBitmap(art.far, 0f, top, null)
        glow.set(s.e)
        c.saved { translate(0f, top); drawRect(0f, 0f, w, art.glow.height.toFloat(), glow.paint) }
        c.drawBitmap(art.cloth, 0f, top, null)
        val under = top + art.cloth.height
        if (under < l.h * d) c.drawRect(0f, under - 1, w, l.h * d, ink)
        HEM.alpha = (255 * (0.2f + 0.8f * s.e)).toInt().coerceIn(0, 255)
        c.drawBitmap(art.hem, 0f, top, HEM)

        val from = s.y + plan.clip
        if (from < s.floor) c.saved {
            clipRect(0f, from * d, w, s.floor * d)
            list(this, s)
            if (s.scroll > 0f) saved { translate(0f, from * d); drawRect(0f, 0f, w, 22 * d, fadeTop) }
        }
        if (s.open <= 0f) return
        // the search plate waits at the thumb, over everything
        c.saved { translate(0f, (s.floor - 36) * d); if (s.floor - 36 > from) drawRect(0f, 0f, w, 36 * d, fadeLow); drawRect(0f, 36 * d, w, 36 * d + (l.h - s.floor) * d, ink) }
        HEM.alpha = (255 * s.open).toInt().coerceIn(0, 255)
        c.drawBitmap(art.plate, 0f, (s.floor + 2) * d, HEM)
    }

    private fun list(c: Canvas, s: DrawerState) {
        val n = tiles.size
        val base = s.y + plan.first - s.scroll
        val a = ((s.y + plan.clip - base) / plan.cellH - 1).toInt().coerceAtLeast(0) * plan.cols
        for (i in a until n) {
            val y = base + plan.row(i) * plan.cellH
            if (y - plan.r - 20 > s.floor) break
            if (i != s.away) cell(c, i, plan.x(i), y, s)
        }
        if (s.found == 0) none.draw(c.also { it.save(); it.scale(d, d) }, l.w / 2, s.y + 60, s.sink).also { c.restore() }
        if (s.found >= 0) return
        c.saved {
            scale(d, d)
            val step = plan.railStep(letters.size, s.y, s.floor)
            // when they stand too close, only every second or third is written; the finger still finds them all
            val every = if (step <= 0f) 1 else kotlin.math.ceil(13f / step).toInt().coerceAtLeast(1)
            for (i in letters.indices) if (i % every == 0 || i == s.letter) letters[i].draw(this, 17f, plan.railTop(s.y) + i * step, if (i == s.letter) 1f else 0.72f, if (i == s.letter) Pal.HOT else Pal.TEXT)
            if (s.letter in letters.indices) {
                val y = plan.railTop(s.y) + s.letter * step
                drawPath(FLAG.apply { rewind(); moveTo(34f, y); lineTo(48f, y - 24); lineTo(96f, y - 24); lineTo(104f, y - 16); lineTo(104f, y + 24); lineTo(48f, y + 24); close() }, PLATE)
                scale(2.4f, 2.4f); letters[s.letter].draw(this, 75f / 2.4f, y / 2.4f)
            }
        }
    }

    private fun cell(c: Canvas, i: Int, x: Float, y0: Float, s: DrawerState) {
        val t = tiles[i]
        val lost = s.found >= 0 && i >= s.found
        val a = if (lost) 1 - 0.84f * s.sink else 1f
        val y = if (lost) y0 + 9 * s.sink else y0
        IMG.alpha = (255 * a).toInt()
        c.drawBitmap(art.orbs[i * 5 % art.orbs.size], x * d - half, y * d - half, IMG)
        t.icon?.let { val h = it.width / 2f * plan.r / l.orbR; iconDst.set(x * d - h, y * d - h, x * d + h, y * d + h); c.drawBitmap(it, null, iconDst, IMG) }
        if (i == 0 && s.found > 0) { val g = rims[0]; g.set(s.best); c.saved { translate(x * d - half, y * d - half); drawRect(0f, 0f, half * 2, half * 2, g.paint) } }
        c.saved { scale(d, d); t.drawer?.draw(this, x, y + plan.r + 17, a) }
    }

    /** the best match once more: the bolt ran under it */
    fun best(c: Canvas, s: DrawerState) { if (tiles.isNotEmpty()) cell(c, 0, plan.x(0), s.y + plan.first - s.scroll, s) }

    /** one orb of the drawer out of its place (its menu is open) */
    fun orb(c: Canvas, t: Tile, i: Int, x: Float, y: Float) {
        c.drawBitmap(art.orbs[i * 5 % art.orbs.size], x * d - half, y * d - half, null)
        t.icon?.let { val h = it.width / 2f * plan.r / l.orbR; iconDst.set(x * d - h, y * d - h, x * d + h, y * d + h); c.drawBitmap(it, null, iconDst, null) }
    }

    private companion object {
        val HEM = Paint(Paint.FILTER_BITMAP_FLAG)
        val IMG = Paint(Paint.FILTER_BITMAP_FLAG)
        val FLAG = Path()
        val PLATE = fill(Pal.PLATE)
    }
}
