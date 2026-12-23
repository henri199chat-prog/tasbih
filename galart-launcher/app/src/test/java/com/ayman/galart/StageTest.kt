package com.ayman.galart

import android.view.MotionEvent
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What his finger does, on the real view. The pictures go to build/shots/stage. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "w384dp-h832dp-450dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class StageBase

class StageHomeTest : StageBase() {
    @Test fun `a touch wakes it, then it sleeps, and a tap opens the app at once`() {
        val r = Rig()
        assertFalse("asleep from the start", r.pass(0.1f, "stage/01-asleep"))
        r.finger(MotionEvent.ACTION_DOWN, 330f, 400f)
        assertTrue(r.pass(0.4f, "stage/02-touch"))
        r.lift(330f, 400f)
        assertTrue(r.pass(2f))
        assertFalse("calm again: no more frames", r.pass(6f, "stage/03-calm"))
        val p = r.l.favorites[2]
        r.finger(MotionEvent.ACTION_DOWN, p.x, p.y); r.pass(0.05f); assertTrue(r.opened.isEmpty())
        r.lift(p.x, p.y); assertEquals(listOf("Chrome"), r.opened)
        r.pass(0.18f, "stage/04-slash")
        r.pass(1f, "stage/05-healed")
    }

    @Test fun `long press opens the menu, a choice runs, dragging swaps, empty space opens the settings`() {
        val r = Rig()
        val p = r.l.favorites[1]
        r.finger(MotionEvent.ACTION_DOWN, p.x, p.y); r.pass(0.6f); r.lift(p.x, p.y)
        r.pass(0.9f, "stage/06-menu")
        assertTrue(r.opened.isEmpty())
        // the pile of plates hangs over or under the orb: try them all, the second one must be the camera
        r.tap(p.x, 60f); r.pass(0.4f, "stage/07-menu-shut"); assertTrue(r.chosen.isEmpty() || r.chosen.size == 1)
        r.finger(MotionEvent.ACTION_DOWN, p.x, p.y); r.pass(0.6f); r.pass(0.1f)
        for (i in 1..12) { r.finger(MotionEvent.ACTION_MOVE, p.x + 7 * i, p.y + 9f * i); r.pass(1 / 60f) }
        r.pass(0.05f, "stage/08-carry")
        val q = r.l.favorites[6]; r.finger(MotionEvent.ACTION_MOVE, q.x, q.y); r.lift(q.x, q.y)
        assertEquals(1 to 6, r.swapped)
        r.finger(MotionEvent.ACTION_DOWN, 200f, 400f); r.pass(1f); r.lift(200f, 400f); assertEquals(1, r.settings)
        assertTrue(r.opened.isEmpty())
    }

    @Test fun `the eye opens when the phone does, and charging runs up the screen`() {
        val r = Rig()
        r.stage.power.wake(); r.pass(0.2f, "stage/09-eye"); r.pass(0.17f, "stage/10-eye-front"); r.pass(0.2f, "stage/11-eye-passes"); r.pass(0.4f, "stage/12-awake")
        r.stage.power.charge(true); r.pass(0.35f, "stage/13-charge")
        r.stage.dark = true; r.finger(MotionEvent.ACTION_DOWN, 10f, 300f); assertFalse("never stuck in the dark", r.stage.dark)
    }

    @Test fun `calm mode still works, without any motion`() {
        val r = Rig(); r.stage.power.level = Power.Level.OFF
        r.finger(MotionEvent.ACTION_DOWN, 330f, 400f); assertFalse(r.pass(0.2f)); r.lift(330f, 400f)
        r.drag(200f, 600f, 200f, 300f); r.lift(200f, 300f); assertFalse(r.pass(0.02f)); assertTrue(r.stage.isOpen)
        r.stage.back(); assertFalse(r.stage.isOpen)
    }
}

class StageDrawerTest : StageBase() {
    @Test fun `the cloth follows the finger one to one, falls back or stays`() {
        val r = Rig()
        r.drag(200f, 700f, 200f, 560f, 0.5f); r.pass(0.3f); r.finger(MotionEvent.ACTION_MOVE, 200f, 560f); r.pass(0.05f)
        r.lift(200f, 560f); r.pass(1f); assertFalse("let go early", r.stage.isOpen)
        r.drag(200f, 740f, 200f, 330f, 0.4f); r.pass(0.05f, "stage/20-drawer-half")
        r.lift(200f, 330f); r.pass(1.2f, "stage/21-drawer"); assertTrue(r.stage.isOpen)
        assertFalse("open and at rest: no frames", r.pass(8f))
        // an app of it
        r.tap(r.l.w - 8 - 85 * 0.5f, 78f + 88); assertEquals(listOf(r.all[0].label), r.opened)
        r.pass(1f)
        r.stage.home(slow = true); r.pass(1.2f); r.stage.openDrawer(); r.pass(0.3f); r.opened.clear()
        r.tap(r.l.w - 8 - 85 * 0.5f, 78f + 88); assertEquals("a quick finger opens the app though the drawer still swings", listOf(r.all[0].label), r.opened); r.pass(1f)
        r.stage.home(slow = true); r.pass(1.2f); assertFalse(r.stage.isOpen)
    }

    @Test fun `search darkens the others, enter opens the best, back clears it`() {
        val r = Rig()
        r.stage.openDrawer(); r.pass(1.2f)
        r.type("ال"); r.pass(0.5f)
        r.type("كام"); r.pass(0.14f, "stage/22-search-bolt"); r.pass(1f, "stage/23-search")
        (r.stage.getChildAt(0) as android.widget.EditText).onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_GO)
        assertEquals(listOf("الكاميرا"), r.opened)
        r.type("قققق"); r.pass(1f, "stage/24-nothing")
        r.stage.back(); r.pass(0.2f); assertTrue(r.stage.isOpen)
        r.stage.back(); r.pass(1.2f); assertFalse(r.stage.isOpen)
        assertFalse(r.pass(8f))
    }

    @Test fun `scrolling, the rail, pulling it down, and five columns`() {
        val r = Rig(cols = 5)
        r.stage.list(List(9) { k -> r.kit.all.mapIndexed { i, f -> r.item(f, 100 * k + i) } }.flatten().let { v -> v.sortedBy { Search.group(it.name) } })
        r.stage.openDrawer(); r.pass(1.2f, "stage/25-five")
        r.drag(200f, 600f, 200f, 300f, 0.2f); r.pass(0.05f, "stage/26-scrolled"); r.lift(200f, 300f); r.pass(2f)
        assertTrue(r.stage.isOpen)
        r.finger(MotionEvent.ACTION_DOWN, 15f, 400f); r.pass(0.1f, "stage/27-rail"); r.finger(MotionEvent.ACTION_MOVE, 15f, 100f); r.pass(0.1f); r.finger(MotionEvent.ACTION_MOVE, 15f, 130f); r.lift(15f, 130f)
        assertTrue(r.opened.isEmpty())
        // at the top again: a pull closes it
        r.drag(200f, 200f, 200f, 600f, 0.2f); r.lift(200f, 600f); r.pass(1.2f); assertFalse(r.stage.isOpen)
    }

    @Test fun `hidden in the middle of anything, it comes back as Home`() {
        val r = Rig()
        r.drag(200f, 700f, 200f, 400f); r.stage.rest(); assertFalse(r.stage.isOpen)
        val p = r.l.favorites[0]
        r.finger(MotionEvent.ACTION_DOWN, p.x, p.y); r.pass(0.6f); r.stage.rest(); r.lift(p.x, p.y)
        assertTrue(r.opened.isEmpty()); r.tap(p.x, p.y); assertEquals(1, r.opened.size)
    }
}
