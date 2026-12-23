package com.ayman.galart

import android.app.WallpaperManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.ayman.galart.art.Layout
import com.ayman.galart.art.Pal
import com.ayman.galart.art.Place
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val Cairo = FontFamily(listOf(500, 700).map { w -> Font(R.font.cairo, FontWeight(w), variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(androidx.compose.ui.text.font.FontVariation.weight(w))) })
private val Ink = Color(Pal.BG); private val Plate = Color(Pal.PLATE); private val Edge = Color(Pal.EDGE)
private val Red = Color(Pal.CRIMSON); private val Deep = Color(Pal.DARK_RED); private val Light = Color(Pal.TEXT)

/** a plate: corners cut unevenly, never round */
private val Cut = GenericShape { s, _ ->
    val c = minOf(s.height * 0.28f, 38f)
    moveTo(c, 0f); lineTo(s.width - c * 0.5f, 0f); lineTo(s.width, c * 0.5f); lineTo(s.width, s.height - c); lineTo(s.width - c, s.height); lineTo(c * 0.6f, s.height); lineTo(0f, s.height - c * 0.6f); lineTo(0f, c); close()
}

/** The settings, and the first thing he sees after installing: how to make it his Home, and how to choose his picture. */
class SettingsActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        setContent { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { Screen() } }
    }

    private fun say(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    @Composable
    private fun Screen() {
        val app = application as App
        val set by app.prefs.flow.collectAsState(null)
        var draft by remember { mutableStateOf<Bitmap?>(null) }
        var fresh by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        val home = now { isHomeNow() }
        val saving = now { getSystemService(android.os.PowerManager::class.java).isPowerSaveMode }
        LaunchedEffect(Unit) { withContext(Dispatchers.IO) { app.prefs.gift() } }
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) lifecycleScope.launch {
                busy = true
                draft = withContext(Dispatchers.IO) { if (Prefs.copy(this@SettingsActivity, uri)) Prefs.open(Prefs.draft(this@SettingsActivity), 2200) else null }
                fresh = true; busy = false
                if (draft == null) say("ما نجمتش نحل الصورة هذي")
            }
        }
        val s = set ?: return Box(Modifier.fillMaxSize().background(Ink))
        draft?.let { b ->
            Placing(b, if (fresh) Place() else Place(s.zoom, s.cx, s.cy), { draft = null }) { p ->
                lifecycleScope.launch { app.prefs.picture(p.zoom, p.cx, p.cy); draft = null; if (isHomeNow()) goHome() }
            }
            return
        }
        Column(Modifier.fillMaxSize().background(Ink).verticalScroll(rememberScrollState()).safeDrawingPadding().padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Say("GalArt", 26, FontWeight.Bold)
            // the first thing he must know: why nothing moves
            if (saving && s.effects != Power.Level.OFF && !s.always) Block(Red) {
                Say("التأثيرات واقفة: توفير الطاقة شاعل", 17, FontWeight.Bold)
                Say("تنجم تخلّيها تخدم حتى مع توفير الطاقة. تاكل شوية بطارية كي تكون الشاشة الرئيسية قدّامك وتتحرّك.", 13, dim = true)
                Press("شعّل التأثيرات", main = true) { lifecycleScope.launch { app.prefs.always(true) } }
            }
            if (!home) Block(Red) {
                Say("1. اجعل GalArt الشاشة الرئيسية", 17, FontWeight.Bold)
                Say("تنجم ترجع للقديمة وقت اللي تحب، من هنا.", 13, dim = true)
                Press("اجعلها الشاشة الرئيسية", main = true) {
                    val r = getSystemService(RoleManager::class.java)
                    runCatching { ask.launch(r.createRequestRoleIntent(RoleManager.ROLE_HOME)) }.onFailure { homeSettings() }
                }
            }
            Block(if (s.picture == 0L) Red else Edge) {
                Say(if (s.picture == 0L) "صورتك في الخلفية" else "صورتك", 17, FontWeight.Bold)
                Say("اختار صورة من تليفونك، وحرّكها بصبعك باش الوجه يجي بين الساعة والتطبيقات. الصورة ما تخرجش من التليفون.", 13, dim = true)
                Press(if (busy) "نحل في الصورة…" else if (s.picture == 0L) "اختار صورة" else "بدّل الصورة", main = s.picture == 0L) { if (!busy) pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                if (s.picture != 0L) {
                    Press("حرّكها من جديد") { lifecycleScope.launch { draft = withContext(Dispatchers.IO) { Prefs.draft(this@SettingsActivity).delete(); Prefs.open(Prefs.file(this@SettingsActivity), 2200) }; fresh = false } }
                    Press("نحّي الصورة (الشمس السوداء)") { lifecycleScope.launch { app.prefs.noPicture() } }
                }
            }
            Lock(s, app)
            Block { Say("التأثيرات", 17, FontWeight.Bold)
                Choose(listOf("كاملة" to Power.Level.FULL, "خفيفة" to Power.Level.REDUCED, "مطفية" to Power.Level.OFF), s.effects) { lifecycleScope.launch { app.prefs.effects(it) } }
                Say(when (s.effects) { Power.Level.FULL -> "حيّة كي تحل التليفون وكي تلمس، ومن بعد تهدى وحدها."; Power.Level.REDUCED -> "ضوء كي تلمس فقط، بلا نار تتحرّك ولا برق."; Power.Level.OFF -> "بلا حتى حركة." }, 13, dim = true)
            }
            if (s.effects != Power.Level.OFF) Switch("التأثيرات حتى مع توفير الطاقة", s.always) { lifecycleScope.launch { app.prefs.always(it) } }
            Block { Say("الأيقونات", 17, FontWeight.Bold); Choose(listOf("بيضاء" to true, "أصلية" to false), s.mono) { lifecycleScope.launch { app.prefs.mono(it) } }
                Say("البيضاء كان للتطبيقات اللي عندها رسم بلون واحد، والباقي يبقى بأيقونتو.", 13, dim = true) }
            Block { Say("أعمدة الدرج", 17, FontWeight.Bold); Choose(listOf("4" to 4, "5" to 5), s.columns) { lifecycleScope.launch { app.prefs.columns(it) } } }
            Switch("الاهتزاز كي تلمس", s.haptics) { lifecycleScope.launch { app.prefs.haptics(it) } }
            Block { Say("كيفاش تستعملو", 17, FontWeight.Bold)
                Say("اسحب لفوق: كل التطبيقات والبحث.\nاضغط مطوّل على تطبيق: قائمتو، وتنجم تجرّو لبلاصة أخرى.\nاضغط مطوّل على بلاصة فارغة: الإعدادات هاذي.", 14) }
            if (home) Press("بدّل الشاشة الرئيسية") { homeSettings() }
            Say("النسخة ${packageManager.getPackageInfo(packageName, 0).versionName} · بلا إنترنت، بلا إعلانات", 12, dim = true)
        }
    }

    /** the two layers of the lock screen: the wallpaper under the phone's own, and our whole screen over it */
    @Composable
    private fun Lock(s: Settings, app: App) {
        val hears = now { Watcher.allowed(this) }
        val over = now { android.provider.Settings.canDrawOverlays(this) }
        val mine = Uri.fromParts("package", packageName, null)
        Block(if (s.lock && !(hears && over)) Red else Edge) {
            Say("شاشة القفل", 17, FontWeight.Bold)
            Say("شاشة GalArt الكاملة فوق قفل التليفون: الساعة، الموسيقى والإشعارات بنفس الشكل. القفل يبقى متاع Samsung: تسحب لفوق وتحط البصمة ولا الكود.", 13, dim = true)
            Press(if (s.lock) "طفّيها" else "شعّلها", main = !s.lock) { lifecycleScope.launch { app.prefs.lock(!s.lock) } }
            if (s.lock) {
                if (!hears || !over) Say("ناقصين إذنين باش تخدم:", 14, FontWeight.Bold)
                if (!hears) {
                    Press("1. اسمح بقراءة الإشعارات والموسيقى", main = true) {
                        go(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, Watcher.name(this@SettingsActivity).flattenToString()), Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                }
                if (!over) Press("2. اسمح بالظهور فوق التطبيقات", main = true) { go(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, mine), Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION)) }
                if (!hears || !over) {
                    Say("كان التليفون قال «إعداد مقيّد» وما خلّاكش: حل معلومات التطبيق، اضغط على ⋮ الفوق، واختار «السماح بالإعدادات المقيّدة»، ومن بعد عاود.", 13, dim = true)
                    Press("حل معلومات التطبيق") { go(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, mine)) }
                }
                Press("جرّبها توّا") { startActivity(LockActivity.intent(this@SettingsActivity, trial = true)) }
            }
        }
        if (s.lock) {
            Switch("ورّي كلام الإشعارات", s.texts) { lifecycleScope.launch { app.prefs.texts(it) } }
            Say(if (s.texts) "أي واحد يشوف التليفون مقفول ينجم يقرا الإشعارات." else "توّا يبان كان اسم التطبيق، والكلام مخفي حتى تحل التليفون.", 13, dim = true)
        }
        Block { Say("خلفية حيّة", 17, FontWeight.Bold)
            Say("صورتك والنار تتحرّك كي تشعل الشاشة، تحت ساعة Samsung. تبدّل الخلفية الحالية. كان One UI ما عرضش «شاشة القفل»، تخدم كان على الشاشة الرئيسية.", 13, dim = true)
            Press("حطّ الخلفية الحيّة") {
                go(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(this@SettingsActivity, WallService::class.java)), Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
            }
        }
    }

    /** the first of these pages that this phone has */
    private fun go(vararg i: Intent) { if (i.none { runCatching { startActivity(it) }.isSuccess }) say("ما لقيتش الصفحة هذي في تليفونك") }

    /** asked again every time the screen comes back: he may have changed it outside */
    @Composable
    private fun now(ask: () -> Boolean): Boolean {
        var v by remember { mutableStateOf(ask()) }
        val o = LocalLifecycleOwner.current
        LaunchedEffect(o) { o.repeatOnLifecycle(Lifecycle.State.RESUMED) { v = ask() } }
        return v
    }

    private fun isHomeNow() = getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
    private fun goHome() { startActivity(Intent(this, HomeActivity::class.java).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish() }
    private fun homeSettings() { runCatching { startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS)) }.onFailure { say("حلّها من إعدادات التليفون: التطبيقات الافتراضية") } }
}

/** He moves the picture under the clock and the apps until it lies right. */
@Composable
private fun Placing(b: Bitmap, start: Place, back: () -> Unit, done: (Place) -> Unit) {
    var zoom by remember { mutableFloatStateOf(start.zoom) }
    var cx by remember { mutableFloatStateOf(start.cx) }
    var cy by remember { mutableFloatStateOf(start.cy) }
    val img = remember(b) { b.asImageBitmap() }
    BackHandler(onBack = back)
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val den = LocalDensity.current.density
        val w = maxWidth.value; val h = maxHeight.value
        val top = WindowInsets.systemBars.asPaddingValues().calculateTopPadding().value.coerceIn(24f, 60f)
        val low = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding().value.coerceIn(12f, 60f)
        val l = remember(w, h, top, low) { Layout(w, h, top, low) }
        Canvas(Modifier.fillMaxSize().pointerInput(b, w, h) {
            detectTransformGestures { mid, pan, z, _ ->
                val r = Place(zoom, cx, cy).rect(b.width.toFloat(), b.height.toFloat(), w, h)
                val n = (zoom * z).coerceIn(1f, 5f); val k = n / zoom
                // the point between the fingers stays between them
                val x = mid.x / den - (mid.x / den - r.left) * k + pan.x / den; val y = mid.y / den - (mid.y / den - r.top) * k + pan.y / den
                val pw = r.width() * k; val ph = r.height() * k
                zoom = n
                cx = (w / 2 - x.coerceIn(minOf(0f, w - pw), 0f)) / pw; cy = (h / 2 - y.coerceIn(minOf(0f, h - ph), 0f)) / ph
            }
        }) {
            val r = Place(zoom, cx, cy).rect(b.width.toFloat(), b.height.toFloat(), w, h)
            drawImage(img, dstOffset = IntOffset((r.left * den).toInt(), (r.top * den).toInt()), dstSize = IntSize((r.width() * den).toInt() + 1, (r.height() * den).toInt() + 1))
            drawRect(Color.Black.copy(alpha = 0.3f))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)), (l.favY(0) - 50) * den, (l.favY(0) + 56) * den))
            drawCircle(Color.Black.copy(alpha = 0.85f), (l.ringR + 12) * den, Offset(l.w / 2 * den, l.ringY * den))
            drawCircle(Red, l.ringR * den, Offset(l.w / 2 * den, l.ringY * den), style = Stroke(4 * den))
            for (p in l.favorites) { drawCircle(Color(0xFF08080A), l.orbR * den, Offset(p.x * den, p.y * den)); drawCircle(Deep, l.orbR * den, Offset(p.x * den, p.y * den), style = Stroke(1.5f * den)) }
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Say("حرّك الصورة بصبعك، وكبّرها بزوز صوابع، باش الوجه يجي تحت الساعة", 14)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { Press("حطّها هكّا", main = true) { done(Place(zoom, cx, cy)) } }
                Box(Modifier.weight(1f)) { Press("ارجع", onClick = back) }
            }
        }
    }
}

@Composable
private fun Say(t: String, size: Int, w: FontWeight = FontWeight.Medium, dim: Boolean = false, color: Color = if (dim) Color(Pal.mix(Pal.EDGE, Pal.TEXT, 0.6f)) else Light) =
    BasicText(t, style = TextStyle(color = color, fontSize = size.sp, fontFamily = Cairo, fontWeight = w, lineHeight = (size * 1.55f).sp))

@Composable
private fun Block(edge: Color = Edge.copy(alpha = 0.7f), content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().background(edge, Cut).padding(1.5.dp).background(Plate, Cut).padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp), content = content)

@Composable
private fun Press(t: String, main: Boolean = false, onClick: () -> Unit) =
    Box(Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(Cut).background(if (main) Deep else Color(Pal.mix(Pal.PLATE, Pal.EDGE, 0.28f))).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp), Alignment.Center) { Say(t, 15, FontWeight.Bold) }

@Composable
private fun <T> Choose(of: List<Pair<String, T>>, now: T, set: (T) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    for ((t, v) in of) Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(Cut).background(if (v == now) Deep else Ink).selectable(v == now, role = Role.RadioButton) { set(v) }.padding(8.dp), Alignment.Center) { Say(t, 15, if (v == now) FontWeight.Bold else FontWeight.Medium) }
}

@Composable
private fun Switch(t: String, on: Boolean, set: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().background(Edge.copy(alpha = 0.7f), Cut).padding(1.5.dp).clip(Cut).background(Plate).toggleable(on, role = Role.Switch, onValueChange = set).heightIn(min = 56.dp).padding(16.dp),
    Arrangement.SpaceBetween, Alignment.CenterVertically,
) {
    Say(t, 17, FontWeight.Bold)
    Box(Modifier.size(50.dp, 26.dp).drawBehind {
        val p = 3.dp.toPx(); val k = size.height - 2 * p
        drawRect(if (on) Deep else Ink); drawRect(if (on) Red else Edge, style = Stroke(1.5.dp.toPx()))
        drawRect(if (on) Light else Edge, Offset(if (on) p else size.width - p - k, p), Size(k, k))
    })
}
