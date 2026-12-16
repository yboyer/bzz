package app.bzz

import android.content.*
import android.os.*
import android.provider.Settings
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlin.math.*
import kotlinx.coroutines.*

class MainActivity : BzzActivity() {
    @Composable
    override fun Content() {
        if (!Store.ready) {
            Screen(this, "guide")
            return
        }
        var tab by rememberSaveable { mutableStateOf("groups") }
        Crossfade(tab, animationSpec = tween(160), label = "Tabs") { page ->
            Screen(this, page, selectTab = { tab = it })
        }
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
            intent.getIntExtra("step", 0),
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
val full = Modifier.fillMaxWidth()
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
fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(full, shape = RoundedCornerShape(24.dp), color = colors.surface) {
        Column(
            Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun Toggle(label: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(
        full.heightIn(min = 48.dp).toggleable(on, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(
            on,
            null,
            colors =
                SwitchDefaults.colors(
                    checkedTrackColor = Ink,
                    checkedThumbColor = Color.White,
                    checkedBorderColor = Lime,
                ),
        )
    }
}

@Composable
fun Wave(
    p: Pattern,
    modifier: Modifier,
    tint: Color = colors.primary,
    progress: Float = -1f,
    selected: Int? = null,
    pause: Boolean = false,
) {
    Canvas(modifier) {
        val duration = p.pulses.sumOf { it.gap + it.ms }
        val unit = size.width / max(duration, 500)
        var x = 0f
        drawLine(tint.copy(alpha = .2f), Offset(0f, center.y), Offset(size.width, center.y), 2f)
        for ((index, v) in p.pulses.withIndex()) {
            if (pause && index == selected) {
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
                3f,
            )
    }
}

@Composable
fun PreviewButton(p: Pattern, start: () -> Unit = {}) {
    val context = LocalContext.current
    IconButton({ if (context.play(p)) start() else context.message(vibrationError()) }) {
        Icon(
            Icons.Default.PlayArrow,
            if (p.title.isBlank()) tr("Test pattern", "Tester le motif")
            else tr("Test", "Tester") + " · " + p.title,
        )
    }
}

@Composable
private fun Screen(
    activity: BzzActivity,
    page: String,
    key: String = "",
    step: Int = 0,
    selectTab: (String) -> Unit = {},
) {
    val c = Store.config
    val root = page == "groups" || page == "patterns"
    fun go(dest: String, item: String = "", nextStep: Int = 0) {
        if (dest == "groups" || dest == "patterns") {
            selectTab(dest)
            return
        }
        val target =
            if (dest == "settings") SettingsActivity::class.java else PageActivity::class.java
        activity.startActivity(
            Intent(activity, target)
                .putExtra("page", dest)
                .putExtra("item", item)
                .putExtra("step", nextStep)
        )
        if (page == "editor" && dest == "editor") activity.finish()
    }
    fun back() = activity.finish()
    val canBack = !root && (page != "guide" || Store.ready)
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
            else -> tr("Editor", "Éditeur")
        }
    Scaffold(
        bottomBar = {
            if (root)
                NavigationBar(containerColor = colors.surface) {
                    NavigationBarItem(
                        page == "groups",
                        { go("groups") },
                        { Icon(Icons.AutoMirrored.Filled.List, null) },
                        label = { Text(groups) },
                    )
                    NavigationBarItem(
                        page == "patterns",
                        { go("patterns") },
                        {
                            Canvas(Modifier.size(24.dp)) {
                                listOf(.4f, .9f, .6f).forEachIndexed { i, h ->
                                    val x = size.width * (i + 1) / 4
                                    drawLine(
                                        if (page == "patterns") Ink else Color(0xff798774),
                                        Offset(x, center.y * (1 - h)),
                                        Offset(x, center.y * (1 + h)),
                                        3.dp.toPx(),
                                        StrokeCap.Round,
                                    )
                                }
                            }
                        },
                        label = { Text(patterns) },
                    )
                }
        }
    ) { insets ->
        Box(
            Modifier.fillMaxSize().padding(insets).imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxSize().padding(horizontal = 20.dp)) {
                Row(full.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (canBack)
                        IconButton({ back() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Back", "Retour"))
                        }
                    if (title == "Bzz") {
                        val tint = colors.primary
                        Canvas(Modifier.padding(end = 10.dp).size(28.dp)) {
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
                    Text(
                        title,
                        Modifier.weight(1f),
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-1).sp,
                    )
                    if (root)
                        IconButton({ go("settings") }) { Icon(Icons.Default.Settings, settings) }
                }
                key(page, key) {
                    if (page == "apps") Apps(key, activity)
                    else
                        Column(
                            full.verticalScroll(rememberScrollState()).padding(bottom = 30.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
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
                                    c.groups.forEach { g ->
                                        val p = c.pattern(g)
                                        Surface(
                                            { go("group", g.key) },
                                            full,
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
                                                            else
                                                                "${c.assignments.values.count { it==g.key }} applications"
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
                                                Spacer(Modifier.height(12.dp))
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Wave(
                                                        p,
                                                        Modifier.width(90.dp).height(25.dp),
                                                        if (g.enabled) colors.primary
                                                        else Color.Gray,
                                                    )
                                                    Text(
                                                        p.title,
                                                        Modifier.weight(1f).padding(start = 12.dp),
                                                    )
                                                    PreviewButton(p)
                                                }
                                            }
                                        }
                                    }
                                }
                                "patterns" -> {
                                    Button({ go("editor", id()) }, full) {
                                        Text(tr("+ New pattern", "+ Créer un motif"))
                                    }
                                    c.patterns
                                        .sortedBy { it in presets }
                                        .forEach { p ->
                                            Surface(
                                                { go("editor", p.key) },
                                                full,
                                                shape = RoundedCornerShape(18.dp),
                                                color = colors.surface,
                                            ) {
                                                Row(
                                                    Modifier.padding(14.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Column(Modifier.weight(1f)) {
                                                        Heading(p.title)
                                                        Caption(
                                                            "${p.pulses.sumOf { it.ms+it.gap }} ms"
                                                        )
                                                    }
                                                    Wave(p, Modifier.weight(.8f).height(32.dp))
                                                    PreviewButton(p)
                                                }
                                            }
                                        }
                                }
                                "group" -> GroupForm(key, ::back)
                                "editor" -> Editor(key, { back() }, { go("editor", it) })
                                "settings" -> Preferences { go(it) }
                                "history" -> History()
                                "guide" ->
                                    Guide(step, ::back) {
                                        when {
                                            step < 2 -> go("guide", nextStep = step + 1)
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
}
