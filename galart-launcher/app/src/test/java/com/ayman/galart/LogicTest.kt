package com.ayman.galart

import com.ayman.galart.art.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class LogicTest {
    private val l = Layout(384f, 832f)
    private fun Power.run(seconds: Float): Boolean { var m = false; var t = 0f; while (t < seconds) { m = step(1 / 60f); t += 1 / 60f }; return m }

    // ---- the energy

    @Test fun `alive after a touch, then asleep, and no frame after that`() {
        val p = Power(l)
        assertFalse("nothing happened yet", p.step(0.01f))
        p.touch(200f, 400f)
        assertTrue(p.run(3f)); assertEquals(1f, p.live, 0f)
        p.release()
        assertTrue("still alive", p.run(Power.HOLD - 0.3f))
        assertEquals(1f, p.live, 0.01f)
        assertFalse("asleep", p.run(Power.CALM + 0.6f))
        assertEquals(0f, p.live, 0f); assertEquals(0f, p.time, 0f)
        assertFalse(p.step(0.01f))
    }

    @Test fun `everything that starts ends by itself`() {
        for (level in Power.Level.entries) for (what in listOf<Power.() -> Unit>({ wake() }, { launch(2, 200f, 500f) }, { charge(true) }, { minute() }, { touch(1f, 1f); release() })) {
            val p = Power(l); p.level = level; p.what()
            assertFalse("$level", p.run(Power.CHARGE_HOLD + Power.CALM + 1f))
        }
    }

    @Test fun `off means off, reduced has no life of its own`() {
        val p = Power(l); p.level = Power.Level.OFF; p.wake(); p.touch(1f, 1f); p.launch(1, 1f, 1f)
        assertFalse(p.step(0.01f)); assertEquals(-1f, p.eye, 0f); assertEquals(0f, p.cut, 0f)
        p.level = Power.Level.REDUCED; p.touch(1f, 1f); p.run(0.5f)
        assertEquals(0f, p.live, 0f); assertTrue(p.finger > 0.9f)
        p.release(); assertFalse(p.run(Power.COOL + 0.1f))
    }

    @Test fun `the awakening is over in under a second and a touch cuts it short`() {
        val p = Power(l); p.wake(); assertTrue(p.awakening); p.run(0.95f); assertFalse(p.awakening)
        val s = HomeState(); val a = List(5) { AntiMagic(1f) }; val b = Burst(1f); val t = BooleanArray(12) { true }
        p.wake(); p.run(0.8f); p.frame(s, a, b, t)
        for (i in 0 until 12) assertTrue("orb $i at 0.8 s: ${s.orbIn[i]}", s.orbIn[i] > 0.99f)
        p.wake(); p.run(0.05f); p.touch(200f, 500f); p.frame(s, a, b, t)
        assertTrue("usable at once", s.clockIn > 0.99f && s.orbIn[0] > 0.5f)
    }

    @Test fun `the cut opens within 180 ms and closes again`() {
        val p = Power(l); p.launch(3, 200f, 500f); p.run(0.18f); assertEquals(1f, p.cut, 0.01f); assertEquals(3, p.launched)
        p.run(0.8f); assertEquals(0f, p.cut, 0f); assertEquals(-1, p.launched)
    }

    @Test fun `no arm of the power goes over a name`() {
        // from anywhere, to every orb it would choose: the way is checked, so the check itself must see names
        val f = l.favorites[1]
        assertTrue(l.crossesWords(f.x, f.y + 90, f.x, f.y))
        assertFalse(l.crossesWords(l.w / 2, l.favY(0) - 80, f.x, f.y - 26))
    }

    // ---- the drawer

    @Test fun `the drawer swings to its place and stops there`() {
        val s = Spring(900f); s.go(78f, -2000f)
        var t = 0f; var most = 900f
        while (s.step(1 / 120f)) { t += 1 / 120f; most = minOf(most, s.at); assertTrue(t < 2f) }
        assertEquals(78f, s.at, 0f); assertTrue("one small swing: $most", most in 40f..78f); assertTrue("quick: $t", t < 0.9f)
    }

    @Test fun `every app of the drawer can be hit where it is drawn, at any scroll`() {
        for (cols in 4..5) { val p = DrawerPlan(l, cols); val floor = l.h - 100
            for (n in listOf(1, 7, 40, 163)) { val y = p.openY; val max = p.maxScroll(n, y, floor)
                for (i in 0 until n) {
                    val sc = (p.row(i) * p.cellH).coerceIn(0f, max)
                    val cy = y + p.first + p.row(i) * p.cellH - sc
                    assertEquals("$cols $n $i", i, p.hit(p.x(i), cy, y, sc, floor, n))
                    assertEquals(i, p.hit(p.x(i) + 20, cy + p.r + 12, y, sc, floor, n))
                    assertTrue("seen whole", cy + p.r + 24 <= floor + 0.5f)
                }
                assertEquals(-1, p.hit(p.x(0), floor + 5, y, 0f, floor, n)); assertEquals(-1, p.hit(5f, 300f, y, 0f, floor, n))
            } }
    }

    @Test fun `all letters of the rail are on the screen and can be reached`() {
        val p = DrawerPlan(l, 4); val floor = l.h - 100
        for (n in listOf(1, 20, 54)) {
            val seen = HashSet<Int>(); var y = p.openY; while (y < floor) { seen.add(p.railAt(y, n, p.openY, floor)); y += 1f }
            assertEquals((0 until n).toSet(), seen)
            assertTrue(p.railTop(p.openY) + (n - 1) * p.railStep(n, p.openY, floor) < floor)
        }
    }

    // ---- the screens it may meet

    @Test fun `nothing overlaps on any phone`() {
        for ((w, h) in listOf(384f to 832f, 360f to 780f, 411f to 891f, 360f to 740f, 432f to 960f)) for (b in listOf(12f, 24f, 48f)) {
            val q = Layout(w, h, 34f, b)
            assertTrue("$w x $h, $b: date and apps", q.dateY + 11 < q.favorites[0].y - q.orbR)
            for (i in 0 until 12) { val p = if (i < 8) q.favorites[i] else q.dock[i - 8]; assertEquals(i, q.orbAt(p.x, p.y)); assertTrue(p.x - 32 > 0 && p.x + 32 < w && p.y + q.orbR < h - b) }
        }
    }

    // ---- search

    private fun find(q: String, vararg v: Pair<String, String>) = Search.order(v.toList(), q, { Search.norm(it.first) }, { it.second }).let { it.first.take(maxOf(0, it.second)).map { p -> p.first } }

    @Test fun `search forgives how Arabic is written`() {
        val a = arrayOf("الإعدادات" to "com.android.settings", "أذكار" to "x.y", "واتساب" to "com.whatsapp", "الرسائل" to "a.b", "Google Maps" to "com.google.android.apps.maps", "يوتيوب" to "com.google.android.youtube", "Mémo" to "c.d")
        assertEquals(listOf("الإعدادات"), find("اعداد", *a)); assertEquals(listOf("أذكار"), find("اذك", *a))
        assertEquals("الرسائل", find("رس", *a).first()); assertEquals(listOf("واتساب"), find("whats", *a)); assertEquals(listOf("يوتيوب"), find("youtu", *a))
        assertEquals("Google Maps", find("map", *a).first()); assertEquals("Google Maps", find("gm", *a).first()); assertEquals(listOf("Mémo"), find("MEM", *a))
        assertEquals(emptyList<String>(), find("zzz", *a)); assertEquals(-1, Search.order(listOf("a"), "  ", { it }, { it }).second)
    }

    @Test fun `an app stands under its own letter, not under the article`() {
        assertEquals("ر", Search.letter(Search.norm("الرسائل"))); assertEquals("ا", Search.letter(Search.norm("الإعدادات"))); assertEquals("C", Search.letter(Search.norm("Chrome")))
        assertEquals("#", Search.letter(Search.norm("2048"))); assertEquals("#", Search.letter(Search.norm("🙂"))); assertEquals("#", Search.letter(""))
    }

    // ---- places

    @Test fun `places are kept, swapped, filled and emptied`() {
        var v = Slots.parse(null); assertEquals(12, v.size)
        for (i in 0 until 8) v = Slots.add(v, "a$i", false)!!
        assertNull(Slots.add(v, "more", false)); assertEquals(v, Slots.add(v, "a3", true))
        v = Slots.add(v, "d", true)!!; assertEquals("d", v[8])
        v = Slots.swap(v, 8, 0); assertEquals("d", v[0]); assertEquals("a0", v[8])
        assertEquals(v, Slots.parse(Slots.text(v))); assertEquals("", Slots.without(v, "d")[0])
        assertEquals(12, Slots.parse("x\ny").size)
    }

    // ---- his picture

    @Test fun `the picture always covers the whole screen`() {
        for (iw in listOf(736f, 4000f)) for (ih in listOf(500f, 1308f, 6000f)) for (z in listOf(0.2f, 1f, 3f)) for (c in listOf(-1f, 0f, 0.5f, 1f, 2f)) {
            val r = Place(z, c, 1 - c).rect(iw, ih, l.w, l.h)
            assertTrue("$iw $ih $z $c $r", r.left <= 0.01f && r.top <= 0.01f && r.right >= l.w - 0.01f && r.bottom >= l.h - 0.01f)
            assertEquals(iw / ih, r.width() / r.height(), 0.01f)
        }
    }

    // ---- safety

    @Test fun `two crashes within a minute, and only then, is plain mode`() {
        val f = File.createTempFile("guard", "").also { it.delete() }
        var t = 1_000_000L; val g = Guard(f) { t }
        assertFalse(g.plain); g.crashed(); assertFalse(g.plain)
        t += 61_000; g.crashed(); assertFalse("an hour apart is bad luck", g.plain)
        t += 20_000; g.crashed(); assertTrue(g.plain); assertTrue("also after a restart", Guard(f).plain)
        g.clear(); assertFalse(g.plain)
        f.writeText("garbage\nmore"); assertFalse(g.plain)
    }

    @Test fun `what was baked comes back the same, and old worlds are thrown away`() {
        val root = File.createTempFile("disk", "").also { it.delete() }
        val b = android.graphics.Bitmap.createBitmap(7, 5, android.graphics.Bitmap.Config.ARGB_8888).apply { setPixel(3, 2, 0x80402010.toInt()); setPixel(0, 0, 0xFFE0101F.toInt()) }
        Disk(root, "old").apply { keep("x") { b }; flush() }
        Disk(root, "new").apply { keep("x") { b }; flush() }
        assertEquals(listOf("new"), root.list()!!.toList())
        val r = Disk(root, "new").keep("x") { error("not again") }
        for (x in 0 until 7) for (y in 0 until 5) assertEquals(b.getPixel(x, y), r.getPixel(x, y))
        File(root, "new/x").writeBytes(ByteArray(9)); var again = false
        Disk(root, "new").keep("x") { again = true; b }; assertTrue("a broken file is baked anew", again)
        root.deleteRecursively()
    }
}
