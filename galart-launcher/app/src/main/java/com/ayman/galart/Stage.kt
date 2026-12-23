package com.ayman.galart

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.OverScroller
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import com.ayman.galart.art.*
import kotlin.math.abs
import kotlin.math.ceil

/**
 * Home and the drawer: one view that draws everything and gets every touch. A frame is asked for only while [step] says
 * that something moves; at rest there is none.
 */
@SuppressLint("ViewConstructor")
class Stage(context: Context, val l: Layout, val d: Float, val fonts: Fonts, private val host: Host) : FrameLayout(context) {
    interface Host {
        fun open(a: AppItem, from: Rect): Boolean
        fun choices(a: AppItem, slot: Int): List<Choice>
        fun swap(a: Int, b: Int)
        fun settings()
    }

    val power = Power(l)
    private val state = HomeState()
    private val arms = List(5) { AntiMagic(d) }
    private val burst = Burst(d)
    private val eye = Eye(d)
    private var scene: HomeScene? = null
    private var drawer: DrawerScene? = null
    private val ds = DrawerState()
    private var plan = DrawerPlan(l, 4)
    private val edge = Spring(plan.closedY)
    private val slots = arrayOfNulls<AppItem>(Slots.N)
    private val there = BooleanArray(Slots.N)
    private var all: List<AppItem> = emptyList()
    private var shown: List<AppItem> = emptyList()
    private var railAt = IntArray(0)
    var haptics = true
    /** the phone was locked: black until the eye opens */
    var dark = false
        set(v) { field = v; run() }

    private var menu: OrbMenu? = null
    private var menuPlates: List<android.graphics.Bitmap>? = null
    private var menuItem: AppItem? = null
    private var menuIndex = -1; private var menuHome = false
    private var menuX = 0f; private var menuY = 0f
    private var menuT = 0f; private var shutT = -1f; private var pressed = -1
    private var slash: Slash? = null

    private var last = 0L
    private var visible = false
    private var ime = 0f
    private val bars = maxOf(l.bottom, 0f)
    private val scroller = OverScroller(context)
    private var bestT = 9f
    private var hint = "ابحث عن تطبيق"
    /** calm: he switched motion off, or the phone saves power */
    private val snap get() = power.level == Power.Level.OFF

    // ---- the words he searches with: a real text field lying on the plate
    private val field = EditText(context).apply {
        background = null
        setTextColor(Pal.TEXT); setHintTextColor(Pal.mix(Pal.EDGE, Pal.TEXT, 0.62f)); textSize = 15f; typeface = fonts.arabic
        this.hint = this@Stage.hint
        gravity = Gravity.CENTER_VERTICAL or Gravity.RIGHT; textDirection = View.TEXT_DIRECTION_ANY_RTL
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_VARIATION_FILTER
        imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        setSingleLine(); setPadding(0, 0, 0, 0); visibility = View.INVISIBLE; importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        highlightColor = Pal.alpha(Pal.CRIMSON, 0.4f)
        setOnEditorActionListener { _, _, _ -> if (ds.found > 0) launchFromDrawer(0); true }
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = search(s.toString())
        })
    }

    init {
        setWillNotDraw(false)
        layoutDirection = View.LAYOUT_DIRECTION_LTR // everything is placed by hand, right to left
        isMotionEventSplittingEnabled = false
        field.setPadding(0, 0, (36 * d).toInt(), 0) // the glass is part of it: touching it opens the keyboard too
        addView(field, LayoutParams(((l.w - 26 - 26) * d).toInt(), (48 * d).toInt()).apply { leftMargin = (26 * d).toInt() })
        state.debris = Debris(l.w, 20f, l.favY(0) + 6, P(l.w / 2, l.ringY), l.ringR + 18)
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, i -> if (!imeMoves) keyboard(i.getInsets(WindowInsetsCompat.Type.ime())); i }
        ViewCompat.setWindowInsetsAnimationCallback(this, object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_STOP) {
            override fun onPrepare(a: WindowInsetsAnimationCompat) { imeMoves = true }
            override fun onProgress(i: WindowInsetsCompat, r: MutableList<WindowInsetsAnimationCompat>): WindowInsetsCompat { keyboard(i.getInsets(WindowInsetsCompat.Type.ime())); return i }
            override fun onEnd(a: WindowInsetsAnimationCompat) { imeMoves = false; ViewCompat.getRootWindowInsets(this@Stage)?.let { keyboard(it.getInsets(WindowInsetsCompat.Type.ime())) } }
        })
        place()
    }

    private var imeMoves = false
    private val born = android.os.SystemClock.uptimeMillis()
    private val waiting = Label("نحضّر في الواجهة، مرّة وحدة برك…", fonts, 300f, 14f)
    private fun keyboard(i: Insets) { val v = i.bottom / d; if (v != ime) { ime = v; place(); run() } }

    /** the search plate: over the keyboard when it is there; the field lies on it */
    private fun place() {
        ds.floor = l.h - maxOf(bars, ime) - 76f
        field.translationY = (ds.floor + 18) * d
        val a = smooth(0.35f, 0.7f, open)
        ds.open = a
        field.alpha = a
        val v = if (a > 0.6f && menu == null) View.VISIBLE else View.INVISIBLE
        if (field.visibility != v) field.visibility = v
    }

    /** 0 = closed, 1 = the drawer is there */
    private val open get() = ((plan.closedY - edge.at) / (plan.closedY - plan.openY)).coerceIn(0f, 1.05f)
    val isOpen get() = open > 0.5f

    // ---- what the activity gives

    fun show(s: HomeScene) { scene = s; for (i in slots.indices) s.put(i, slots[i]?.tile); run() }
    val ready get() = scene != null
    fun drawer(s: DrawerScene) { drawer = s; plan = s.plan; if (!edge.moving && !isOpen) edge.jump(plan.closedY); list(all); run() }
    fun plates(p: List<android.graphics.Bitmap>) { menuPlates = p }
    fun slots(v: List<AppItem?>) { for (i in slots.indices) { slots[i] = v[i]; there[i] = v[i] != null; scene?.put(i, v[i]?.tile) }; run() }
    fun change(f: HomeScene.() -> Unit) { scene?.let { it.f(); run() } }

    fun list(v: List<AppItem>) {
        all = v
        val at = ArrayList<Int>(); val names = ArrayList<String>()
        v.forEachIndexed { i, a -> val c = Search.letter(a.name); if (names.lastOrNull() != c && c !in names) { names.add(c); at.add(i) } }
        railAt = at.toIntArray(); drawer?.letters(names)
        search(field.text.toString(), again = true)
    }

    private fun search(q: String, again: Boolean = false) {
        val (v, n) = Search.order(all, q, { it.name }, { it.cn.packageName })
        val first = shown.firstOrNull()
        shown = v; drawer?.tiles = v.map { it.tile }
        ds.found = n
        if (!again) { scroller.forceFinished(true); ds.scroll = 0f }
        ds.scroll = ds.scroll.coerceIn(0f, maxScroll())
        if (n < 0) { ds.sink = 0f; ds.best = 0f; bestT = 9f } else if (n > 0 && (first !== v.first() || bestT > 8f)) bestT = 0f
        if (menu != null && !menuHome) shut(now = true)
        run()
    }

    /** a frame, now that something changed */
    fun run() { if (visible) invalidate() }

    // ---- life

    override fun onVisibilityAggregated(v: Boolean) {
        super.onVisibilityAggregated(v)
        visible = v
        if (v) { last = 0; invalidate(); if (scene == null) postDelayed({ invalidate() }, 650) } else rest()
    }

    /** hidden: nothing goes on, and when he comes back Home is as it should be */
    fun rest() {
        power.still(); tilt(false); slash = null; menu = null; shutT = -1f; state.away = -1; ds.away = -1; mode = NONE; last = 0
        removeCallbacks(longPress); scroller.forceFinished(true)
        edge.jump(if (isOpen) plan.openY else plan.closedY)
        place()
    }

    /** the home button: everything that is open closes. [slow] = he sees it */
    fun home(slow: Boolean) {
        if (menu != null) shut(now = !slow)
        hideKeyboard()
        if (edge.at < plan.closedY || edge.moving) { if (slow && !snap) edge.go(plan.closedY, 0f) else closed() }
        run()
    }

    private fun closed() { edge.jump(plan.closedY); ds.scroll = 0f; if (field.length() > 0) field.text.clear(); field.clearFocus(); place() }

    /** the back button; Home itself has nothing behind it */
    fun back() {
        when {
            menu != null -> shut()
            field.length() > 0 -> { field.text.clear(); hideKeyboard() }
            isOpen -> { hideKeyboard(); if (snap) closed() else edge.go(plan.closedY, 0f) }
        }
        run()
    }

    fun openDrawer() { if (snap) edge.jump(plan.openY) else edge.go(plan.openY, 0f); run() }

    private fun hideKeyboard() { if (ime > 0f || field.hasFocus()) { field.clearFocus(); context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0) } }

    // ---- the tilt: only while there is life

    private val sensors = context.getSystemService(SensorManager::class.java)
    private val gravity: Sensor? = sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private var tilting = false
    private var gx = 0f; private var gy = 0f; private var gy0 = Float.NaN
    private val feel = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) { gx = e.values[0]; gy = e.values[1]; if (gy0.isNaN()) gy0 = gy }
        override fun onAccuracyChanged(s: Sensor?, a: Int) {}
    }

    private fun tilt(on: Boolean) {
        if (on == tilting || gravity == null) return
        tilting = on
        if (on) sensors!!.registerListener(feel, gravity, SensorManager.SENSOR_DELAY_GAME) else sensors!!.unregisterListener(feel)
    }

    // ---- time

    private fun step(dt: Float): Boolean {
        var more = power.step(dt)
        val live = power.live > 0f && power.level == Power.Level.FULL && !isOpen
        tilt(live)
        if (live && tilting && !gy0.isNaN()) {
            // how he holds it is the middle: it follows slowly
            gy0 += (gy - gy0) * dt * 0.25f
            val k = minOf(1f, dt * 6f) * power.live
            state.tiltX += ((-gx * 2.6f).coerceIn(-12f, 12f) - state.tiltX) * k
            state.tiltY += (((gy - gy0) * 2.6f).coerceIn(-12f, 12f) - state.tiltY) * k
        }
        if (edge.step(dt)) more = true else if (edge.at >= plan.closedY && ds.scroll > 0f && mode == NONE) ds.scroll = 0f
        if (scroller.computeScrollOffset()) { ds.scroll = (scroller.currY / d).coerceIn(0f, maxScroll()); more = true }
        if (ds.found >= 0) {
            val was = ds.sink
            ds.sink = if (snap) 1f else minOf(1f, ds.sink + dt * 6f); if (ds.sink != was) more = true
            if (bestT < 0.9f) { bestT += dt; more = true }
            ds.best = if (snap) 0.7f else 0.7f * smooth(0f, 0.15f, bestT) + 0.3f * smooth(0.05f, 0.15f, bestT) * (1 - smooth(0.2f, 0.8f, bestT))
        }
        if (menu != null) {
            menuT += if (snap) 9f else dt
            if (menuT < 0.9f) more = true
            if (shutT >= 0f) { shutT += if (snap) 9f else dt; if (shutT >= 0.13f) gone() else more = true }
        }
        return more
    }

    override fun onDraw(c: Canvas) {
        val s = scene
        if (s == null || dark) {
            c.drawColor(0xFF000000.toInt())
            // only the very first time (and after another picture or screen size) is there so much to draw
            if (s == null && android.os.SystemClock.uptimeMillis() - born > 600) c.saved { scale(d, d); waiting.draw(this, l.w / 2, l.ringY, 0.8f) }
            return
        }
        val now = System.nanoTime()
        val dt = if (last == 0L) 1 / 120f else ((now - last) / 1e9f).coerceIn(0f, 0.05f)
        val more = frame(c, dt)
        last = if (more) now else 0L
        if (!more || !visible) return
        // when only the slow fire moves, every second frame is enough
        if (power.quiet && !edge.moving && mode == NONE && menu == null && scroller.isFinished && !isOpen) postInvalidateDelayed(9) else postInvalidateOnAnimation()
    }

    /** one frame, [dt] after the last; false = nothing moves any more. The tests film the launcher with this. */
    fun frame(c: Canvas, dt: Float): Boolean { val more = step(dt); scene?.let { paint(c, it) }; return more }

    private fun paint(c: Canvas, s: HomeScene) {
        power.frame(state, arms, burst, there)
        val o = open.coerceAtMost(1f)
        place()
        state.dim = 1 - 0.45f * o
        if (o > 0f && o < 1f) state.rest = maxOf(state.rest, 0.1f + 0.35f * kotlin.math.sin(o * Math.PI.toFloat()))
        state.away = if (menu != null && menuHome || mode == CARRY) menuIndex else -1
        ds.away = if (menu != null && !menuHome) menuIndex else -1
        val cut = power.cut
        val k = slash
        if (cut > 0f && k != null) c.saved { scale(d, d); k.draw(this, cut) { saved { scale(1 / d, 1 / d); world(this, s, o) } } } else world(c, s, o)
        if (mode == CARRY) slots.getOrNull(menuIndex)?.let { s.orb(c, it.tile, menuIndex, carryX, carryY, 0.9f) }
        menu?.let { m ->
            val shut = if (shutT < 0f) 0f else smooth(0f, 0.13f, shutT)
            m.draw(c, menuT, shut, pressed) { if (menuHome) s.orb(this, menuItem!!.tile, menuIndex, menuX, menuY, 0.9f) else drawer?.orb(this, menuItem!!.tile, menuIndex, menuX, menuY) }
        }
        val u = power.eye
        if (u >= 0f && u < 1.3f) {
            val iris = lerp(26f, l.ringR + 6, smooth(0.05f, 0.5f, u))
            eye.draw(c, l.w, l.h, l.w / 2, l.ringY, iris, iris + 6 + 620 * smooth(0.3f, 1.15f, u), lerp(0.6f, 5.5f, smooth(0f, 0.35f, u)) * (1 - smooth(0.5f, 0.8f, u)), lerp(6f, iris * 0.86f, smooth(0f, 0.28f, u)), smooth(0f, 0.08f, u) * (1 - smooth(0.8f, 1.2f, u)), 1 - smooth(0.55f, 0.9f, u))
        }
    }

    private fun world(c: Canvas, s: HomeScene, o: Float) {
        if (o <= 0f) { s.draw(c, state); return }
        // under the cloth nothing is worth drawing
        c.saved { clipRect(0f, 0f, l.w * d, (edge.at + 90) * d); s.draw(this, state) }
        val w = drawer ?: return
        ds.y = edge.at
        ds.e = lerp(0.9f, 0.25f, smooth(0.8f, 1f, o))
        w.draw(c, ds)
        if (ds.found > 0 && bestT < 0.42f && power.level == Power.Level.FULL && o > 0.9f) {
            val st = (bestT * STEP).toInt()
            // up between two columns of names, into the side of the orb
            arms[2].set(plan.x(0) - plan.cw / 2 - 2, ds.floor + 20, plan.x(0) - plan.r, edge.at + plan.first - ds.scroll + 4, 7f, st * 7 + shown.size + ds.found, smooth(0f, 0.12f, bestT), 1 - smooth(0.25f, 0.42f, bestT), 0.2f)
            arms[2].draw(c)
            w.best(c, ds)
        }
    }

    // ---- touch

    private var mode = NONE
    private var x0 = 0f; private var y0 = 0f; private var from = 0f
    private var slot = -1; private var cell = -1
    private var carryX = 0f; private var carryY = 0f
    private var speed: VelocityTracker? = null
    private val slop = ViewConfiguration.get(context).scaledTouchSlop / d
    private val longPress = Runnable { held() }

    private fun maxScroll() = plan.maxScroll(shown.size, minOf(edge.at, plan.openY + 1), ds.floor)
    fun tick(what: Int) { if (haptics) performHapticFeedback(what) }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (scene == null) return true
        if (dark) dark = false
        val x = e.x / d; val y = e.y / d
        val v = speed ?: VelocityTracker.obtain().also { speed = it }
        v.addMovement(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> down(x, y)
            MotionEvent.ACTION_MOVE -> move(x, y)
            MotionEvent.ACTION_UP -> { v.computeCurrentVelocity(1000); up(x, y, v.yVelocity / d); end() }
            MotionEvent.ACTION_CANCEL -> {
                if (mode == DRAG) settle(0f)
                pressed = -1
                end()
            }
        }
        run()
        return true
    }

    private fun end() { removeCallbacks(longPress); power.release(); if (mode == CARRY) menuIndex = -1; mode = NONE; ds.letter = -1; speed?.recycle(); speed = null }

    private fun down(x: Float, y: Float) {
        x0 = x; y0 = y; slot = -1; cell = -1; mode = PRESS
        val m = menu
        if (m != null) { mode = MENU; pressed = if (shutT < 0f) m.hit(x, y) else -1; return }
        // almost there: a quick finger already means what it touches, not the drawer
        if (edge.moving && kotlin.math.abs(edge.at - edge.to) < 40f) { if (edge.to >= plan.closedY) closed() else edge.jump(edge.to) }
        if (edge.moving) { from = edge.at; edge.hold(edge.at); mode = DRAG; return }
        if (isOpen) {
            power.poke()
            if (!scroller.isFinished) { scroller.forceFinished(true); mode = SCROLL; from = ds.scroll; return }
            if (x < 44f && ds.found < 0 && railAt.isNotEmpty() && y > edge.at + plan.clip && y < ds.floor) { mode = RAIL; rail(y); return }
            cell = plan.hit(x, y, edge.at, ds.scroll, ds.floor, shown.size)
            if (cell >= 0) postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
        } else {
            slot = l.orbAt(x, y).let { if (it >= 0 && there[it]) it else -1 }
            power.touch(x, y)
            postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong() + if (slot < 0) 250 else 0)
        }
    }

    private fun move(x: Float, y: Float) {
        val dx = x - x0; val dy = y - y0
        when (mode) {
            PRESS -> {
                power.move(x, y)
                if (abs(dx) < slop && abs(dy) < slop) return
                removeCallbacks(longPress)
                if (isOpen) {
                    if (abs(dy) < abs(dx)) { mode = FREE; return }
                    hideKeyboard()
                    if (dy > 0 && ds.scroll <= 0f) { mode = DRAG; from = edge.at; y0 = y } else { mode = SCROLL; from = ds.scroll; y0 = y }
                } else if (dy < 0 && abs(dy) > abs(dx)) { mode = DRAG; from = plan.closedY; y0 = y; power.release() } else mode = FREE
            }
            FREE -> if (!isOpen) power.move(x, y)
            DRAG -> edge.hold((from + dy).coerceIn(plan.openY, plan.closedY))
            SCROLL -> {
                val s = from - dy
                if (s < 0f && ds.found < 0) { ds.scroll = 0f; mode = DRAG; from = edge.at; y0 = y } else ds.scroll = s.coerceIn(0f, maxScroll())
            }
            RAIL -> rail(y)
            HELD -> if (menuHome && kotlin.math.hypot(dx, dy) > 14f) { menu = null; shutT = -1f; mode = CARRY; carryX = x; carryY = y; place() }
            CARRY -> { carryX = x; carryY = y }
            MENU -> menu?.let { val h = it.hit(x, y); if (h != pressed) pressed = if (pressed >= 0 || h < 0) h else pressed }
        }
    }

    private fun up(x: Float, y: Float, vy: Float) {
        when (mode) {
            PRESS -> if (slot >= 0) launchHome(slot) else if (cell >= 0) launchFromDrawer(cell) else if (isOpen) hideKeyboard()
            DRAG -> settle(vy)
            SCROLL -> scroller.fling(0, (ds.scroll * d).toInt(), 0, (-vy * d).toInt(), 0, 0, 0, ceil(maxScroll() * d).toInt())
            CARRY -> drop(x, y)
            MENU -> {
                val m = menu ?: return
                val h = if (shutT < 0f) m.hit(x, y) else -1
                if (h >= 0 && h == pressed) { tick(HapticFeedbackConstants.CONTEXT_CLICK); val go = m.choices[h].run; shut(); go() } else if (h < 0) shut()
                pressed = -1
            }
        }
    }

    /** let go: a flick decides, else where it is */
    private fun settle(vy: Float) {
        val was = from >= plan.closedY - 1
        val opens = if (vy < -420f) true else if (vy > 420f) false else if (was) open > 0.22f else open > 0.8f
        if (snap) { if (opens) edge.jump(plan.openY) else closed() } else edge.go(if (opens) plan.openY else plan.closedY, vy)
        if (opens) tick(HapticFeedbackConstants.GESTURE_END) else if (field.length() > 0) field.text.clear()
    }

    private fun rail(y: Float) {
        val i = plan.railAt(y, railAt.size, edge.at, ds.floor)
        if (i < 0 || i == ds.letter) return
        ds.letter = i
        ds.scroll = (plan.row(railAt[i]) * plan.cellH).coerceIn(0f, maxScroll())
        tick(HapticFeedbackConstants.CLOCK_TICK)
    }

    private fun launchHome(i: Int) { val a = slots[i] ?: return; val p = scene!!.spots[i]; go(a, i, p.x, p.y, l.orbR) }

    private fun launchFromDrawer(i: Int) {
        val a = shown.getOrNull(i) ?: return
        hideKeyboard()
        go(a, -1, plan.x(i), edge.at + plan.first + plan.row(i) * plan.cellH - ds.scroll, plan.r)
    }

    private fun go(a: AppItem, i: Int, x: Float, y: Float, r: Float) {
        // first the app, then the show: nothing here ever delays it
        val ok = host.open(a, Rect(((x - r) * d).toInt(), ((y - r) * d).toInt(), ((x + r) * d).toInt(), ((y + r) * d).toInt()))
        tick(if (ok) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.REJECT)
        if (ok && !snap) { slash = Slash(x, y, l.w, l.h); power.launch(i, x, y) }
    }

    // ---- the menu

    private fun held() {
        if (mode != PRESS) return
        if (slot < 0 && cell < 0) { mode = FREE; power.release(); tick(HapticFeedbackConstants.LONG_PRESS); host.settings(); return }
        val p = menuPlates ?: return
        val a = (if (slot >= 0) slots[slot] else shown.getOrNull(cell)) ?: return
        tick(HapticFeedbackConstants.LONG_PRESS)
        menuHome = slot >= 0; menuItem = a; menuIndex = if (menuHome) slot else cell
        if (menuHome) { val q = scene!!.spots[slot]; menuX = q.x; menuY = q.y } else { menuX = plan.x(cell); menuY = edge.at + plan.first + plan.row(cell) * plan.cellH - ds.scroll; hideKeyboard() }
        menu = OrbMenu(l, d, fonts, menuX, menuY, if (menuHome) l.orbR else plan.r, host.choices(a, if (menuHome) slot else -1), p, l.h - bars)
        menuT = 0f; shutT = -1f; pressed = -1; mode = HELD
        power.release(); place(); run()
    }

    private fun shut(now: Boolean = false) { if (menu == null) return; if (now || snap) gone() else if (shutT < 0f) shutT = 0f; run() }
    private fun gone() { menu = null; shutT = -1f; menuItem = null; place() }

    private fun drop(x: Float, y: Float) {
        val to = l.orbAt(x, y)
        if (to >= 0 && to != menuIndex) { host.swap(menuIndex, to); tick(HapticFeedbackConstants.CONFIRM) }
    }

    private companion object { const val NONE = 0; const val PRESS = 1; const val FREE = 2; const val DRAG = 3; const val SCROLL = 4; const val RAIL = 5; const val HELD = 6; const val CARRY = 7; const val MENU = 8 }
}
