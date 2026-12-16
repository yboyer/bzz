package app.bzz

import android.content.*
import android.os.*
import android.provider.Settings
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.json.JSONObject
import kotlin.math.*
import kotlinx.coroutines.*

class MainActivity : BzzActivity() {
    @Composable
    override fun Content() {
        Screen(this, if (Store.ready) "groups" else "guide")
    }
}

class SettingsActivity : BzzActivity() {
    @Composable override fun Content() = Screen(this, "settings")
}

class PageActivity : BzzActivity() {
    @Composable
    override fun Content() {
        Screen(
            this,
            requireNotNull(intent.getStringExtra("page")),
            intent.getStringExtra("item").orEmpty(),
        )
    }
}

// Let Android own window transitions and predictive back, including cancellation.
abstract class BzzActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        Store.accessGranted =
            getSystemService(android.app.NotificationManager::class.java)
                .isNotificationListenerAccessGranted(ComponentName(this, Listener::class.java))
    }

    @Composable abstract fun Content()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Store.init(this)
        setContent {
            val dark = isSystemInDarkTheme()
            val colors =
                if (dark)
                    darkColorScheme(
                        primary = Lime,
                        onPrimary = Ink,
                        background = Color(0xff101410),
                        surface = Color(0xff181e19),
                        surfaceVariant = Color(0xff232c24),
                        onSurfaceVariant = Color(0xffc1cbbf),
                        secondaryContainer = Lime,
                        onSecondaryContainer = Ink,
                    )
                else
                    lightColorScheme(
                        primary = Color(0xff365e21),
                        onPrimary = Color.White,
                        background = Color(0xfff5f7f1),
                        surface = Color.White,
                        surfaceVariant = Color(0xffe6ecdf),
                        onSurfaceVariant = Color(0xff44523e),
                        secondaryContainer = Lime,
                        onSecondaryContainer = Ink,
                    )
            MaterialTheme(colorScheme = colors) { Content() }
        }
    }
}

val Ink = Color(0xff152618)
val Lime = Color(0xffd3fa68)
private val grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
private val pageSpacing = 14.dp
val full = Modifier.fillMaxWidth()
val textFieldShape = RoundedCornerShape(12.dp)
val colors
    @Composable get() = MaterialTheme.colorScheme

fun Context.message(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

fun Context.open(intent: Intent) {
    runCatching { startActivity(intent) }
        .onFailure { message(tr("Settings unavailable", "Réglages indisponibles")) }
}

@Composable
fun Caption(s: String) =
    Text(s, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)

@Composable
fun Heading(s: String) =
    Text(s, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

@Composable
fun FormActions(content: @Composable ColumnScope.() -> Unit) {
    Column(
        full.padding(top = 24.dp - pageSpacing),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

@Composable
fun Panel(contentModifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(full, shape = RoundedCornerShape(24.dp), color = colors.surface) {
        Column(
            contentModifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
private fun toggleColors() =
    SwitchDefaults.colors(
        checkedTrackColor = Ink,
        checkedThumbColor = Color.White,
        checkedBorderColor = Color.Transparent,
    )

// Extend the ripple into the surrounding padding without moving the content.
fun Modifier.expandHorizontally(inset: Dp) =
    layout { measurable, constraints ->
        val extra = inset.roundToPx()
        val child = measurable.measure(constraints.offset(horizontal = 2 * extra))
        layout(child.width - 2 * extra, child.height) { child.placeRelative(-extra, 0) }
    }

@Composable
fun Toggle(
    label: String,
    on: Boolean,
    colors: SwitchColors = if (isSystemInDarkTheme()) SwitchDefaults.colors() else toggleColors(),
    change: (Boolean) -> Unit,
) {
    val inset = 8.dp
    ToggleRow(
        label,
        on,
        full.expandHorizontally(inset)
            .clip(RoundedCornerShape(16.dp))
            .toggleable(on, role = Role.Switch, onValueChange = change)
            .padding(horizontal = inset, vertical = 4.dp),
        colors,
    )
}

@Composable
fun ToggleRow(
    label: String,
    on: Boolean,
    modifier: Modifier = full,
    colors: SwitchColors = toggleColors(),
) {
    Row(
        modifier.heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(on, null, colors = colors)
    }
}

@Composable
fun Wave(
    preview: PatternPreview,
    modifier: Modifier,
    tint: Color = colors.primary,
    selected: Int? = null,
    pause: Boolean = false,
) {
    Canvas(modifier) {
        val progress = preview.progress
        val duration = preview.duration
        val unit = size.width / max(duration, 500)
        var x = 0f
        drawLine(tint.copy(alpha = .2f), Offset(0f, center.y), Offset(size.width, center.y), 2f)
        for ((index, v) in preview.pattern.pulses.withIndex()) {
            if (progress < 0 && pause && index == selected) {
                drawLine(
                    tint,
                    Offset(x, center.y),
                    Offset(x + max(2.dp.toPx(), v.gap * unit), center.y),
                    4.dp.toPx(),
                )
            }
            x += v.gap * unit
            val w = v.ms * unit
            val h = size.height * (if (v.level == 0) .75f else .12f + .88f * v.level / 100)
            val pad = min(w * .1f, 2.dp.toPx())
            drawRoundRect(
                tint.copy(
                    alpha =
                        when {
                            progress >= 0 -> if (x <= progress * duration * unit) 1f else .25f
                            selected != null && (index != selected || pause) -> .35f
                            else -> 1f
                        }
                ),
                Offset(x + pad, (size.height - h) / 2),
                Size(w - 2 * pad, h),
                CornerRadius(min(h / 2, 8.dp.toPx())),
            )
            x += w
        }
        if (progress >= 0)
            drawLine(
                tint,
                Offset(progress * duration * unit, 0f),
                Offset(progress * duration * unit, size.height),
                2.dp.toPx(),
            )
    }
}

class PatternPreview(
    val pattern: Pattern,
    private val context: Context,
    private val scope: CoroutineScope,
) {
    val duration = pattern.pulses.sumOf { it.gap + it.ms }
    var progress by mutableFloatStateOf(-1f)
        private set

    fun play(scale: Int = 100): Boolean {
        if (!context.play(pattern, scale)) {
            context.message(vibrationError())
            return false
        }
        previewAnimation = scope.launch {
            try {
                progress = 0f
                val start = withFrameMillis { it }
                do {
                    withFrameMillis {
                        progress = (it - start).toFloat() / duration
                    }
                } while (progress < 1f)
            } finally {
                if (previewAnimation === coroutineContext.job) {
                    previewAnimation = null
                }
                progress = -1f
            }
        }
        return true
    }
}

@Composable
fun rememberPreview(pattern: Pattern): PatternPreview {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(pattern, context) { PatternPreview(pattern, context, scope) }
}

@Composable
fun PreviewButton(preview: PatternPreview, group: Group? = null) {
    val p = preview.pattern
    val context = LocalContext.current
    IconButton({
        if (group == null) preview.play()
        else {
            val scale = group.vibrationScale(context.phoneUnlocked, context.motor.hasAmplitudeControl())
            when {
                !group.enabled -> context.message(tr("Group off", "Groupe désactivé"))
                scale == null -> context.message(tr("Off while unlocked", "Vibration désactivée quand le téléphone est déverrouillé."))
                else -> preview.play(scale)
            }
        }
    }) {
        Icon(
            Icons.Default.PlayArrow,
            if (p.title.isBlank()) tr("Test pattern", "Tester le motif")
            else tr("Test", "Tester") + " · " + p.title,
        )
    }
}

@Composable
fun PatternRow(p: Pattern, selected: Boolean? = null, details: List<String> = emptyList(), open: () -> Unit) {
    val preview = rememberPreview(p)
    Surface(
        open,
        if (selected == null) full else full.semantics { this.selected = selected },
        shape = RoundedCornerShape(18.dp),
        color = if (selected == true) colors.surfaceVariant else colors.surface,
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(full, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Heading(p.title)
                    Caption(durationText(preview.duration))
                }
                if (selected == true) {
                    Icon(
                        Icons.Default.CheckCircle,
                        null,
                        Modifier.padding(end = 8.dp).size(20.dp),
                        tint = colors.primary,
                    )
                }
                Wave(preview, Modifier.weight(.8f).height(32.dp))
                PreviewButton(preview)
            }
            details.forEach { Caption(it) }
        }
    }
}

fun durationText(ms: Int): String {
    if (ms < 1000) return "$ms ms"
    val fraction = (ms % 1000).toString().padStart(3, '0').trimEnd('0')
    val decimal = if (fraction.isEmpty()) "" else tr(".", ",") + fraction
    return "${ms / 1000}$decimal s"
}

@Composable
private fun Library(open: (String) -> Unit) {
    val c = Store.config
    val activity = LocalActivity.current as BzzActivity
    val prefs = activity.getSharedPreferences("pattern_drafts", Context.MODE_PRIVATE)
    var drafts by remember { mutableStateOf(prefs.all.toMap()) }
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) drafts = prefs.all.toMap()
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }
    val draft = drafts["new"] as? String
    if (draft == null) {
        Button({ open(id()) }, full) { Text(tr("+ New pattern", "+ Créer un motif")) }
    } else {
        val name = remember(draft) { JSONObject(draft).optString("name").trim() }
        Button({ open(id()) }, full) {
            Text(tr("Resume draft", "Reprendre le brouillon") + if (name.isBlank()) "" else " · $name")
        }
    }
    val names = c.patterns.groupingBy { it.title.trim().lowercase() }.eachCount()
    fun details(p: Pattern) = buildList {
        if ("pattern:${p.key}" in drafts) add(tr("Draft available", "Brouillon disponible"))
        if (names.getValue(p.title.trim().lowercase()) > 1)
            add(tr("Duplicate name", "Nom en double"))
        val groups = c.groups.filter { it.pattern == p.key }
        if (groups.isNotEmpty())
            add(tr("Used by", "Utilisé par") + " · " + groups.joinToString { it.title })
    }
    if (c.custom.isNotEmpty()) {
        Heading(tr("My patterns", "Mes motifs"))
        c.custom.forEach { p -> PatternRow(p, details = details(p)) { open(p.key) } }
    }
    Heading(tr("Presets", "Motifs prédéfinis"))
    presets.forEach { p -> PatternRow(p, details = details(p)) { open(p.key) } }
}

@Composable
private fun BzzLogo(modifier: Modifier) {
    val tint = colors.primary
    Canvas(modifier.size(28.dp)) {
        listOf(.4f, .9f, .55f).forEachIndexed { index, h ->
            val x = size.width * (index + 1) / 4
            drawLine(
                tint,
                Offset(x, center.y * (1 - h)),
                Offset(x, center.y * (1 + h)),
                4.dp.toPx(),
                StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun PatternLibrary(count: Int, open: () -> Unit) {
    Surface(
        open,
        full,
        shape = RoundedCornerShape(22.dp),
        color = colors.surfaceVariant,
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            val tint = colors.primary
            Canvas(Modifier.padding(end = 14.dp).size(28.dp)) {
                val unit = size.width / 28
                val points = listOf(
                    Offset(1f, 14f),
                    Offset(6f, 14f),
                    Offset(10f, 3f),
                    Offset(15f, 25f),
                    Offset(19f, 9f),
                    Offset(22f, 14f),
                    Offset(27f, 14f),
                )
                for (i in 1..points.lastIndex) {
                    drawLine(
                        tint,
                        points[i - 1] * unit,
                        points[i] * unit,
                        2.dp.toPx(),
                        StrokeCap.Round,
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Heading(tr("Pattern library", "Bibliothèque de motifs"))
                Caption(tr("$count patterns available", "$count motifs disponibles"))
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@Composable
private fun UnlockedSummary(group: Group, amplitude: Boolean) {
    val mode = when {
        group.mode == Mode.OFF -> tr("Off", "Désactivée")
        group.mode == Mode.SOFT && amplitude ->
            tr("Soft", "Douce") + " · ${group.strength} %"
        else -> tr("Normal", "Normale")
    }
    Caption(tr("Unlocked", "Téléphone déverrouillé") + " · " + mode)
}

@Composable
private fun Screen(
    activity: BzzActivity,
    page: String,
    key: String = "",
) {
    val c = Store.config
    val home = page == "groups"
    val guide = page == "guide"
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = guide && step > 0) { step-- }
    var tested by rememberSaveable { mutableStateOf(false) }
    fun go(dest: String, item: String = "") {
        val target =
            if (dest == "settings") SettingsActivity::class.java else PageActivity::class.java
        activity.startActivity(
            Intent(activity, target)
                .putExtra("page", dest)
                .putExtra("item", item)
        )
        if (page == "editor" && dest == "editor") activity.finish()
    }
    fun back() = activity.finish()
    val canBack = !home && (page != "guide" || step > 0 || Store.ready)
    val groups = tr("Groups", "Groupes")
    val patterns = tr("Patterns", "Motifs")
    val settings = tr("Settings", "Réglages")
    val title =
        when (page) {
            "groups",
            "guide" -> "Bzz"
            "patterns" -> patterns
            "settings" -> settings
            "apps" -> "Applications"
            "group" -> tr("Group", "Groupe")
            "history" -> tr("History", "Historique")
            "diagnostics" -> tr("Diagnostics", "Diagnostic")
            else -> tr("Editor", "Éditeur")
        }
    val windowInsets = ScaffoldDefaults.contentWindowInsets
    val scrollInsets = windowInsets.only(WindowInsetsSides.Bottom)
    Scaffold(contentWindowInsets = windowInsets.exclude(scrollInsets)) { insets ->
        Box(
            Modifier.fillMaxSize().padding(insets).imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val pagePadding = 16.dp
            Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
                Row(
                    full.padding(horizontal = pagePadding).padding(top = 8.dp, bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (canBack)
                        IconButton({ activity.onBackPressedDispatcher.onBackPressed() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Back", "Retour"))
                        }
                    else if (guide) Spacer(Modifier.size(48.dp))
                    val isAppName = title == "Bzz"
                    if (isAppName) BzzLogo(Modifier.padding(end = 10.dp))
                    Text(
                        title,
                        Modifier.weight(1f),
                        fontSize = if (isAppName) 30.sp else 24.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = if (isAppName) (-1).sp else 0.sp,
                    )
                    if (home) {
                        TextButton({ go("diagnostics") }) { Text(tr("Diagnostics", "Diagnostic")) }
                        IconButton({ go("settings") }) { Icon(Icons.Default.Settings, settings) }
                    }
                    if (page == "history" && Store.events.isNotEmpty()) ClearHistoryButton()
                }
                key(page, key) {
                    if (guide) {
                        Column(
                            full.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(pageSpacing),
                        ) {
                            Guide(step, tested, pagePadding) { tested = it }
                        }
                    } else if (page == "apps") {
                        Column(full.padding(horizontal = pagePadding)) {
                            Apps(key, activity, scrollInsets.asPaddingValues())
                        }
                    } else
                        Column(
                            full.weight(1f).verticalScroll(rememberScrollState())
                                .padding(horizontal = pagePadding)
                                .then(if (home) Modifier else Modifier.windowInsetsPadding(scrollInsets))
                                .padding(bottom = if (home) 14.dp else 30.dp),
                            verticalArrangement = Arrangement.spacedBy(pageSpacing),
                        ) {
                            when (page) {
                                "groups" -> {
                                    ServiceStatus()
                                    Row(full, verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            groups,
                                            Modifier.weight(1f),
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        TextButton({ go("group", id()) }) {
                                            Text(tr("+ New group", "+ Créer un groupe"))
                                        }
                                    }
                                    val amplitude = activity.motor.hasAmplitudeControl()
                                    c.groups.forEach { g ->
                                        val p = c.pattern(g)
                                        val preview = rememberPreview(p)
                                        val apps = c.assignments.filterValues { it == g.key }.keys
                                        Surface(
                                            { go("group", g.key) },
                                            if (g.enabled) full else full.graphicsLayer {
                                                colorFilter = grayscale
                                                alpha = .72f
                                            },
                                            shape = RoundedCornerShape(22.dp),
                                            color = colors.surface,
                                        ) {
                                            Column(Modifier.padding(18.dp)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(Modifier.weight(1f)) {
                                                        Heading(g.title)
                                                        Caption(
                                                            if (g.key == "default")
                                                                tr(
                                                                    "All other apps",
                                                                    "Toutes les autres applications",
                                                                )
                                                            else if (apps.size == 1) "1 application"
                                                            else "${apps.size} applications"
                                                        )
                                                    }
                                                    Switch(
                                                        g.enabled,
                                                        { enabled ->
                                                            Store.save(
                                                                c.copy(
                                                                    groups =
                                                                        c.groups.map {
                                                                            if (it == g)
                                                                                g.copy(
                                                                                    enabled =
                                                                                        enabled
                                                                                )
                                                                            else it
                                                                        }
                                                                )
                                                            )
                                                        },
                                                        modifier =
                                                            Modifier.semantics {
                                                                contentDescription = g.title
                                                            },
                                                    )
                                                }
                                                if (apps.isNotEmpty()) GroupIcons(apps)
                                                Spacer(Modifier.height(12.dp))
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Wave(
                                                        preview,
                                                        Modifier.width(90.dp).height(25.dp),
                                                    )
                                                    Text(
                                                        p.title,
                                                        Modifier.weight(1f).padding(start = 12.dp),
                                                    )
                                                    PreviewButton(preview, g)
                                                }
                                                UnlockedSummary(g, amplitude)
                                            }
                                        }
                                    }
                                }
                                "patterns" -> Library { go("editor", it) }
                                "group" -> GroupForm(key, ::back)
                                "editor" -> Editor(key, { back() }, { go("editor", it) })
                                "settings" -> Preferences { go(it) }
                                "history" -> History()
                                "diagnostics" -> Diagnostics { go(it) }
                            }
                        }
                }
                if (home || guide) {
                    Box(full.windowInsetsPadding(scrollInsets).padding(horizontal = pagePadding, vertical = 10.dp)) {
                        if (home) PatternLibrary(c.patterns.size) { go("patterns") }
                        else GuideNavigation(step, tested) {
                            when {
                                step < 2 -> step++
                                else -> {
                                    val target =
                                        if (Store.ready) SettingsActivity::class.java
                                        else MainActivity::class.java
                                    Store.ready = true
                                    activity.startActivity(
                                        Intent(activity, target)
                                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
