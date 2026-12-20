package app.bzz

import android.content.*
import android.media.AudioManager
import android.os.*
import android.provider.Settings
import android.util.LruCache
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.core.content.edit
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.text.DateFormat
import java.util.Date
import kotlin.math.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest

@Composable
fun Choices(label: String, options: List<String>, selected: Int, select: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({ open = true }, full) { Text("$label · ${options[selected]}") }
        DropdownMenu(open, { open = false }) {
            options.forEachIndexed { i, s ->
                DropdownMenuItem(
                    { Text(s) },
                    {
                        open = false
                        select(i)
                    },
                )
            }
        }
    }
}

@Composable
private fun <T> FadingContent(
    state: T,
    contentKey: (T) -> Any? = { it },
    content: @Composable (T) -> Unit,
) {
    AnimatedContent(
        targetState = state,
        contentKey = contentKey,
        transitionSpec = {
            (fadeIn(tween(200)) togetherWith fadeOut(tween(200)))
                .using(SizeTransform { _, _ -> tween(200) })
        },
    ) { value ->
        // Keep both states full width, even when one has no content.
        Box(full) { content(value) }
    }
}

@Composable
private fun DelayField(delay: Int, update: (Int) -> Unit) {
    var value by remember { mutableStateOf(delay.toString()) }
    LaunchedEffect(delay) {
        if ((value.toIntOrNull() ?: 0) != delay) value = delay.toString()
    }
    OutlinedTextField(
        value,
        { s ->
            if (s.isEmpty() || s.toIntOrNull() in 0..60000) {
                value = s
                update(s.toIntOrNull() ?: 0)
            }
        },
        full,
        shape = textFieldShape,
        label = { Text(tr("Delay per app (ms)", "Délai par application (ms)")) },
        placeholder = { Text("0") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
    Caption(
        tr(
            "After each vibration, the delay applies only to the same app. Enter 0 for no delay. Maximum 60,000 ms.",
            "Après la vibration, le délai s’applique uniquement à la même application. 0 désactive le délai. Maximum 60 000 ms.",
        )
    )
}

@Composable
private fun UnlockedMode(group: Group, preview: PatternPreview, update: (Group) -> Unit) {
    val context = LocalContext.current
    val amp = context.motor.hasAmplitudeControl()
    Heading(tr("When the phone is unlocked", "Téléphone déverrouillé"))
    val modes =
        buildList<Mode> {
            add(Mode.NORMAL)
            if (amp) add(Mode.SOFT)
            add(Mode.OFF)
        }
    Choices(
        "Vibration",
        modes.map {
            when (it) {
                Mode.NORMAL -> tr("Normal", "Normale")
                Mode.SOFT -> tr("Soft", "Douce")
                Mode.OFF -> tr("Off", "Désactivée")
            }
        },
        modes.indexOf(group.mode).coerceAtLeast(0),
    ) {
        update(group.copy(mode = modes[it]))
    }
    if (!amp)
        Caption(
            tr(
                "This device only supports timing. Soft mode is unavailable.",
                "Ce téléphone gère uniquement le rythme. Le mode doux est indisponible.",
            )
        )
    else if (group.mode == Mode.SOFT) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Intensity", "Intensité"), Modifier.weight(1f))
            Text(
                "${group.strength} %",
                color = colors.primary,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        val intensity = group.strength.toFloat()
        val slider = remember { SliderState(intensity, 0, 1f..100f) }
        slider.value = intensity
        Slider(
            slider,
            { update(group.copy(strength = it.roundToInt())) },
            colors =
                if (isSystemInDarkTheme())
                    SliderDefaults.colors(
                        inactiveTrackColor = colors.primary.copy(alpha = 0.35f).compositeOver(colors.surface)
                    )
                else SliderDefaults.colors(),
        )
        OutlinedButton({ preview.play(group.strength) }, full) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(tr("Test soft vibration", "Tester la vibration douce"))
        }
    }
}

// Keep the label aligned while letting the press effect extend into the surrounding space.
private val alignedTextButton =
    Modifier.layout { measurable, constraints ->
        val padding = ButtonDefaults.TextButtonContentPadding
        val start = padding.calculateStartPadding(layoutDirection).roundToPx()
        val end = padding.calculateEndPadding(layoutDirection).roundToPx()
        val button = measurable.measure(constraints.offset(horizontal = start + end))
        layout(button.width - start - end, button.height) { button.placeRelative(-start, 0) }
    }

@Composable
fun Confirm(
    label: String,
    detail: String,
    modifier: Modifier,
    icon: ImageVector? = null,
    action: () -> Unit,
) {
    var show by remember { mutableStateOf(false) }
    TextButton({ show = true }, modifier) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp), tint = colors.error)
            Spacer(Modifier.width(8.dp))
        }
        Text(label, color = colors.error)
    }
    if (show) ConfirmationDialog(label, detail, { show = false }, action)
}

@Composable
fun ClearHistoryButton() {
    val label = tr("Clear history", "Effacer l’historique")
    var show by remember { mutableStateOf(false) }
    IconButton({ show = true }) { Icon(Icons.Default.Delete, label, tint = colors.error) }
    if (show) ConfirmationDialog(
        label,
        tr("Delete all events, including hidden ones? Recording will stay on.",
            "Supprimer tous les événements, même ceux qui sont masqués ? L’enregistrement restera actif."),
        { show = false },
    ) { Store.record(null) }
}

@Composable
private fun ConfirmationDialog(label: String, detail: String, dismiss: () -> Unit, action: () -> Unit) {
    AlertDialog(
        dismiss,
        title = { Text(label) },
        text = { Text(detail) },
        confirmButton = {
            TextButton({
                dismiss()
                action()
            }) {
                Text(label)
            }
        },
        dismissButton = { TextButton(dismiss) { Text(tr("Cancel", "Annuler")) } },
    )
}

@Composable
private fun ConfirmExit(changed: Boolean, detail: String, leave: () -> Unit) {
    var pending by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = changed) { pending = true }
    if (pending)
        AlertDialog(
            onDismissRequest = { pending = false },
            title = { Text(tr("Discard changes?", "Abandonner les changements ?")) },
            text = { Text(detail) },
            confirmButton = {
                TextButton(leave) { Text(tr("Discard", "Abandonner"), color = colors.error) }
            },
            dismissButton = {
                TextButton({ pending = false }) { Text(tr("Keep editing", "Continuer à modifier")) }
            },
        )
}

@Composable
private fun PatternPicker(selected: Pattern, create: () -> Unit, select: (Pattern) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedButton({ open = true }, full) {
        Text(tr("Pattern", "Motif") + " · " + selected.title)
    }
    if (open)
        Dialog({ open = false }) {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.background) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Heading(tr("Choose a pattern", "Choisir un motif"))
                    TextButton({
                        open = false
                        create()
                    }) { Text(tr("+ New pattern", "+ Créer un motif")) }
                    Column(
                        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Store.config.patterns.sortedBy { it in presets }.forEach { p ->
                            PatternRow(p, selected = p == selected) {
                                open = false
                                select(p)
                            }
                        }
                    }
                    TextButton({ open = false }, Modifier.align(Alignment.End)) {
                        Text(tr("Cancel", "Annuler"))
                    }
                }
            }
        }
}

@Composable
fun GroupForm(key: String, back: () -> Unit) {
    val c = Store.config
    val existing = c.groups.find { it.key == key }
    var g by rememberSaveable { mutableStateOf(existing ?: Group(key)) }
    val ctx = LocalContext.current
    var changes by rememberSaveable { mutableStateOf(Bundle()) }
    ConfirmExit(
        g != (existing ?: Group(key)) || !changes.isEmpty,
        tr("Changes to this group and its apps will be lost.",
            "Tu perdras les changements du groupe et de sa liste d’applications."),
        back,
    )
    val preview = rememberPreview(c.pattern(g))
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == android.app.Activity.RESULT_OK) {
                it.data?.getBundleExtra("changes")?.let { result -> changes = result }
            }
        }
    val patternEditor =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == android.app.Activity.RESULT_OK) {
                it.data?.getStringExtra("pattern")?.let { pattern -> g = g.copy(pattern = pattern) }
            }
        }
    val packages = knownPackages().orEmpty()
    val apps = packages.filter { (changes.getString(it) ?: c.group(it).key) == key }
    fun save() {
        val staged =
            changes.keySet().fold(c) { config, pkg ->
                config.assign(pkg, requireNotNull(changes.getString(pkg)))
            }
        Store.save(
            staged.copy(
                groups =
                    if (existing == null) c.groups + g
                    else c.groups.map { if (it.key == key) g else it }
            )
        )
    }
    Panel {
        if (key == "default") Heading(g.title)
        else
            OutlinedTextField(
                g.name,
                { g = g.copy(name = it) },
                full,
                shape = textFieldShape,
                label = { Text(tr("Group name", "Nom du groupe")) },
                singleLine = true,
            )
        Toggle(tr("Enabled", "Activé"), g.enabled) { g = g.copy(enabled = it) }
        PatternPicker(
            c.pattern(g),
            create = {
                patternEditor.launch(
                    Intent(ctx, PageActivity::class.java)
                        .putExtra("page", "editor")
                        .putExtra("item", id())
                )
            },
        ) { g = g.copy(pattern = it.key) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Wave(preview, Modifier.weight(1f).height(36.dp))
            PreviewButton(preview)
        }
        if (key != "default" && apps.isNotEmpty()) GroupIcons(apps)
        OutlinedButton(
            {
                picker.launch(
                    Intent(ctx, PageActivity::class.java)
                        .putExtra("page", "apps")
                        .putExtra("item", key)
                        .putExtra("title", g.title)
                        .putExtra("changes", changes)
                )
            },
            full,
            enabled = g.title.isNotBlank(),
        ) {
            Text(tr("Manage apps", "Gérer les applications") + " · ${apps.size}")
        }
        Caption(
            tr(
                "Save the group to apply all changes.",
                "Enregistre le groupe pour appliquer tous les changements.",
            )
        )
    }
    val delayLabel = tr("Use global delay", "Utiliser le délai global")
    val delay = g.delay
    Panel {
        Column {
            Toggle(delayLabel, delay == null) { useGlobal ->
                g = g.copy(delay = if (useGlobal) null else c.delay ?: DEFAULT_FIXED_DELAY_MS)
            }
            FadingContent(delay, contentKey = { it != null }) { value ->
                if (value != null) {
                    Column(
                        Modifier.padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        DelayField(value) { g = g.copy(delay = it) }
                    }
                }
            }
        }
    }
    Panel { UnlockedMode(g, preview) { g = it } }
    FormActions {
        Button(
            {
                save()
                back()
            },
            full,
            enabled = g.title.isNotBlank(),
        ) {
            Text(tr("Save", "Enregistrer"))
        }
        if (existing != null && key != "default")
            Confirm(
                tr("Delete group", "Supprimer le groupe"),
                tr(
                    "Apps will return to Default.",
                    "Les applications reviendront dans le groupe Par défaut.",
                ),
                modifier = full,
                icon = Icons.Default.Delete,
            ) {
                Store.save(c.remove(existing))
                back()
            }
    }
}

fun Context.label(pkg: String) =
    runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        }
        .getOrDefault(pkg)

private fun Context.loadIcon(pkg: String, pixels: Int, cache: LruCache<String, ImageBitmap>?) =
    cache?.get(pkg) ?: runCatching {
        packageManager.getApplicationIcon(pkg).toBitmap(pixels, pixels).asImageBitmap()
    }.getOrNull()?.also { cache?.put(pkg, it) }

@Composable
private fun AppIcon(
    pkg: String,
    size: Dp,
    rowLabel: String? = null,
    cache: LruCache<String, ImageBitmap>? = null,
) {
    val ctx = LocalContext.current
    val pixels = with(LocalDensity.current) { size.roundToPx() }
    val app by key(pkg, pixels, rowLabel, cache) {
        val cached = remember { cache?.get(pkg)?.let { (rowLabel ?: pkg) to it } }
        produceState<Pair<String, ImageBitmap?>?>(cached) {
            if (cached == null) value = withContext(Dispatchers.IO) {
                (rowLabel ?: ctx.label(pkg)) to ctx.loadIcon(pkg, pixels, cache)
            }
        }
    }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        val (label, icon) = app ?: return@Box
        val description = if (rowLabel == null) label else null
        if (icon != null) Image(icon, description, Modifier.fillMaxSize())
        else Box(
            Modifier.fillMaxSize().background(colors.surfaceVariant, CircleShape)
                .clearAndSetSemantics { if (description != null) contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            val name = if (label == pkg) pkg.substringAfterLast('.') else label
            Text(name.take(1).uppercase(), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun GroupIcons(apps: Collection<String>) {
    Row(
        Modifier.padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        apps.take(4).forEach { pkg ->
            key(pkg) { AppIcon(pkg, 24.dp) }
        }
        if (apps.size > 4) Caption("+${apps.size - 4}")
    }
}

@Composable
private fun knownPackages(): Set<String>? {
    val ctx = LocalContext.current
    val assignments = Store.config.assignments
    val events = Store.events
    val observed = Store.observedApps
    var installed by remember { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(Unit) {
        installed =
            withContext(Dispatchers.IO) {
                ctx.packageManager
                    .queryIntentActivities(
                        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
                        0,
                    )
                    .map { it.activityInfo.packageName }
                    .toSet()
            }
    }
    return remember(installed, assignments, events, observed, ctx) {
        installed?.let {
            val known = assignments.keys + events.map { event -> event.pkg } + observed
            it + known - ctx.packageName
        }
    }
}

@Composable
fun Apps(key: String, activity: BzzActivity, scrollInsets: WindowInsets) {
    val c = Store.config
    val packages = knownPackages()
    val title = activity.intent.getStringExtra("title").orEmpty()
    val initial = remember { activity.intent.getBundleExtra("changes") ?: Bundle() }
    var changes by rememberSaveable { mutableStateOf(initial) }
    // Both the toolbar and system Back return edits to the unsaved group.
    SideEffect {
        activity.setResult(android.app.Activity.RESULT_OK, Intent().putExtra("changes", changes))
    }
    var search by rememberSaveable { mutableStateOf("") }
    var list by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    val groups = remember(c.groups) { c.groups.associateBy { it.key } }
    fun originalGroup(pkg: String) = groups[c.assignments[pkg]] ?: c.groups.first()
    LaunchedEffect(packages, key) {
        if (packages == null) return@LaunchedEffect
        list =
            withContext(Dispatchers.IO) {
                packages.map { it to activity.label(it) }
                    .sortedBy { it.second.lowercase() }
                    .sortedByDescending { (pkg, _) -> (initial.getString(pkg) ?: originalGroup(pkg).key) == key }
            }
    }
    val count = remember(packages, changes, key, c.assignments, groups) {
        packages.orEmpty().count { (changes.getString(it) ?: originalGroup(it).key) == key }
    }
    Heading(if (list == null) title else "$title · $count")
    Caption(tr("Go back and save the group to apply your selection.",
        "Reviens au groupe et enregistre-le pour appliquer ta sélection."))
    OutlinedTextField(
        search,
        { search = it },
        full.padding(vertical = 12.dp),
        singleLine = true,
        shape = textFieldShape,
        label = { Text(tr("Search", "Rechercher")) },
    )
    val loaded = list
    if (loaded == null) {
        LinearProgressIndicator(modifier = full)
        Caption(tr("Loading apps…", "Chargement des applications…"))
        return
    }
    val query = search
    val matches by produceState(loaded, loaded, query) {
        value = if (query.isEmpty()) loaded else withContext(Dispatchers.Default) {
            loaded.filter { (pkg, label) ->
                ensureActive()
                label.contains(query, true) || pkg.contains(query, true)
            }
        }
    }
    val state = rememberLazyListState()
    val iconSize = 36.dp
    val pixels = with(LocalDensity.current) { iconSize.roundToPx() }
    val icons = remember(pixels, packages) { LruCache<String, ImageBitmap>(96) }
    LaunchedEffect(state, matches, icons) {
        snapshotFlow {
            val visible = state.layoutInfo.visibleItemsInfo
            if (state.lastScrolledBackward) visible.firstOrNull()?.index to -1
            else visible.lastOrNull()?.index to 1
        }.collectLatest { (edge, step) ->
            if (edge == null) return@collectLatest
            withContext(Dispatchers.IO) {
                for (offset in 1..8) {
                    ensureActive()
                    val pkg = matches.getOrNull(edge + offset * step)?.first ?: break
                    activity.loadIcon(pkg, pixels, icons)
                }
            }
        }
    }
    val inset = if (matches.isEmpty()) 0.dp else 8.dp
    LazyColumn(full.expandHorizontally(inset), state = state) {
        if (matches.isEmpty())
            item {
                Caption(
                    if (loaded.isEmpty()) tr("No apps available", "Aucune application disponible")
                    else tr("No matching apps", "Aucune application ne correspond à la recherche")
                )
            }
        items(matches, key = { it.first }) { (pkg, label) ->
            val original = originalGroup(pkg)
            val pending = changes.getString(pkg)
            val selected = (pending ?: original.key) == key
            val editable = key != "default" || original.key != "default"
            fun click() {
                if (!editable) return
                val destination =
                    if (!selected) key else if (original.key == key) "default" else original.key
                changes =
                    Bundle(changes).apply {
                        if (destination == original.key) remove(pkg) else putString(pkg, destination)
                    }
            }
            Row(
                full
                    .clip(RoundedCornerShape(16.dp))
                    .toggleable(selected, enabled = editable, role = Role.Checkbox) { click() }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = inset, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(pkg, iconSize, label, icons)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Heading(label)
                    val destination = if (selected) title else (groups[pending] ?: original).title
                    if (pending != null) {
                        val emphasis = SpanStyle(color = colors.primary, fontWeight = FontWeight.SemiBold)
                        Text(
                            buildAnnotatedString {
                                append(original.title)
                                append(" ")
                                appendInlineContent("arrow", "→")
                                append(" ")
                                withStyle(emphasis) { append(destination) }
                            },
                            color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            inlineContent = mapOf(
                                "arrow" to InlineTextContent(
                                    Placeholder(1.2.em, 1.2.em, PlaceholderVerticalAlign.TextCenter)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null,
                                        Modifier.fillMaxSize(), tint = colors.onSurfaceVariant)
                                }
                            ),
                        )
                    } else Caption(destination)
                }
                Checkbox(selected, null, enabled = editable)
            }
        }
        item { Spacer(Modifier.windowInsetsBottomHeight(scrollInsets)) }
    }
}

internal class PendingImport(val config: Config) {
    private val encoded = config.encode()

    fun summary(hasEvents: Boolean) = buildString {
        append("${config.groups.size} " + tr("groups", "groupes"))
        append(" · ${config.custom.size} " + tr("custom patterns", "motifs personnels"))
        if (config.custom.isNotEmpty()) append(tr(
            "\nLocal drafts for imported patterns will be deleted.",
            "\nLes brouillons locaux des motifs importés seront supprimés.",
        ))
        if (!config.history && hasEvents) append(tr(
            "\nThis backup turns off history and deletes all local events.",
            "\nCette sauvegarde désactive l’historique et efface tous les événements locaux.",
        ))
    }

    fun applyTo(context: Context) {
        context.getSharedPreferences("pattern_drafts", Context.MODE_PRIVATE).edit {
            config.custom.forEach { remove("pattern:${it.key}") }
        }
        Store.engine.reset()
        Store.save(config, encoded)
    }
}

@Composable
private fun SettingsSection(content: @Composable ColumnScope.() -> Unit) {
    Surface(full, shape = MaterialTheme.shapes.large, color = colors.surface) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
private fun SettingsHeading(title: String) {
    Text(title, color = colors.primary, style = MaterialTheme.typography.titleMedium)
}

@Composable
fun Preferences(open: (String) -> Unit) {
    val ctx = LocalContext.current
    val c = Store.config
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<PendingImport?>(null) }
    val export =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json")
        ) { uri ->
            if (uri != null) scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        requireNotNull(ctx.contentResolver.openOutputStream(uri, "wt"))
                            .bufferedWriter()
                            .use { it.write(c.encode()) }
                    }
                }
                ctx.message(
                    if (result.isSuccess) tr("Saved", "Export terminé")
                    else tr("Export failed", "Échec de l’export")
                )
            }
        }
    val importFile =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        requireNotNull(ctx.contentResolver.openInputStream(uri))
                            .bufferedReader()
                            .use { reader ->
                                val data = StringBuilder()
                                val buf = CharArray(4096)
                                while (true) {
                                    val count = reader.read(buf)
                                    if (count < 0) break
                                    data.append(buf, 0, count)
                                    require(data.length <= 2000000)
                                }
                                PendingImport(decode(data.toString()))
                            }
                    }
                }
                result.onSuccess { pending = it }
                    .onFailure { ctx.message(tr("Invalid Bzz file", "Fichier Bzz non valide")) }
            }
        }
    pending?.let { backup ->
        AlertDialog(
            { pending = null },
            title = { Text(tr("Replace settings?", "Remplacer les réglages ?")) },
            text = {
                Text(backup.summary(Store.events.isNotEmpty()))
            },
            confirmButton = {
                TextButton({
                    backup.applyTo(ctx)
                    pending = null
                }) {
                    Text(tr("Import", "Importer"))
                }
            },
            dismissButton = { TextButton({ pending = null }) { Text(tr("Cancel", "Annuler")) } },
        )
    }
    SettingsSection {
        if (Store.connected || Store.accessGranted) {
            Row(full, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SettingsHeading(tr("Notification access", "Accès aux notifications"))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (Store.connected) {
                            Icon(Icons.Default.CheckCircle, null, Modifier.size(18.dp), tint = colors.primary)
                            Spacer(Modifier.width(6.dp))
                        }
                        Caption(
                            if (Store.connected) tr("Connected", "Connecté")
                            else tr("Reconnecting…", "Reconnexion en cours…")
                        )
                    }
                }
                TextButton({ ctx.open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
                    Text(tr("Manage", "Gérer"))
                }
            }
        } else {
            SettingsHeading(tr("Notification access", "Accès aux notifications"))
            AccessButton()
        }
    }
    SettingsSection {
        SettingsHeading(tr("Delay after vibration", "Délai après la vibration"))
        Toggle(
            tr("Customize delay", "Personnaliser le délai"),
            c.delay != null,
            SwitchDefaults.colors(),
        ) {
            Store.save(c.copy(delay = if (it) DEFAULT_FIXED_DELAY_MS else null))
        }
        FadingContent(c.delay, contentKey = { it != null }) { value ->
            if (value == null) {
                Caption(
                    tr(
                        "By default, the same group can vibrate again after $VIBRATION_PAUSE_MS ms.",
                        "Par défaut, le même groupe peut vibrer à nouveau après $VIBRATION_PAUSE_MS ms.",
                    )
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DelayField(value) { Store.save(c.copy(delay = it)) }
                }
            }
        }
    }
    SettingsSection {
        SettingsHeading(tr("Local history", "Historique local"))
        Toggle(
            tr("Save events", "Enregistrer les événements"),
            c.history,
            SwitchDefaults.colors(),
        ) {
            Store.save(c.copy(history = it))
        }
        FadingContent(c.history) { history ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Caption(
                    if (history)
                        tr(
                            "Bzz keeps the last 50 events on this device. Turning this off clears them.",
                            "Bzz garde les 50 derniers événements sur ce téléphone. Désactiver cette option efface l’historique.",
                        )
                    else tr("Bzz saves no events.", "Bzz ne conserve aucun événement.")
                )
                if (history)
                    TextButton({ open("history") }, alignedTextButton) {
                        Text(tr("View history", "Voir l’historique"))
                    }
            }
        }
    }
    SettingsSection {
        SettingsHeading(tr("Backup", "Sauvegarde"))
        Caption(
            tr(
                "Includes settings, groups, app assignments and personal patterns. Excludes history and drafts.",
                "La sauvegarde contient les réglages, les groupes, les applications associées et les motifs personnels. Elle exclut l’historique et les brouillons.",
            )
        )
        Row(full, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton({ export.launch("bzz.json") }, Modifier.weight(1f)) {
                Text(tr("Export", "Exporter"))
            }
            OutlinedButton(
                { importFile.launch(arrayOf("application/json", "text/plain")) },
                Modifier.weight(1f),
            ) {
                Text(tr("Import", "Importer"))
            }
        }
    }
    SettingsSection {
        VibrationSetup(showAccessButton = false)
        TextButton({ open("guide") }, alignedTextButton) {
            Text(tr("View setup guide", "Revoir le guide"))
        }
        TextButton(
            { ctx.open(Intent(Intent.ACTION_VIEW, "https://yboyer.dev/bzz/privacy".toUri())) },
            alignedTextButton,
        ) {
            Text(tr("Privacy policy", "Politique de confidentialité"))
        }
    }
    val versionName = remember(ctx) {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
    }
    Box(full, contentAlignment = Alignment.Center) {
        Caption("Bzz ${versionName.orEmpty()}")
    }
}

@Composable
private fun EventSummary(e: Event) {
    val ctx = LocalContext.current
    val type = when (e.update) {
        true -> if (e.result == Result.UPDATE) "" else tr("Update", "Mise à jour") + " · "
        false -> tr("New notification", "Nouvelle notification") + " · "
        null -> ""
    }
    val reason = e.result.description() + if (e.result == Result.REQUESTED)
        " · " + (Store.config.patterns.find { it.key == e.pattern }?.title ?: "—")
    else ""
    Heading(remember(e.pkg) { ctx.label(e.pkg) })
    Caption(
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM)
            .format(Date(e.time)) + " · " + type + reason
    )
}

private fun Result.description() =
    when (this) {
        Result.REQUESTED -> tr("Requested", "Demande envoyée")
        Result.UPDATE -> tr("Update ignored", "Mise à jour ignorée")
        Result.DISABLED -> tr("Bzz off", "Bzz désactivé")
        Result.SILENT -> tr("Silent mode", "Mode silencieux")
        Result.FILTERED -> tr("Blocked or unknown filter", "Filtre bloquant ou inconnu")
        Result.QUIET -> tr("Quiet notification", "Notification silencieuse")
        Result.GROUP_OFF -> tr("Group off", "Groupe désactivé")
        Result.UNLOCKED -> tr("Off while unlocked", "Désactivé quand le téléphone est déverrouillé")
        Result.DELAY -> tr("Delay active", "Délai actif")
        Result.BUSY -> tr("Group already vibrating", "Vibration du groupe en cours")
        Result.FAILED -> vibrationError()
    }

private fun Result.explanation() = when (this) {
    Result.UPDATE -> tr(
        "The app updated an active notification. Bzz only vibrates for new notifications.",
        "L’application a modifié une notification active. Bzz vibre uniquement pour les nouvelles notifications.",
    )
    Result.REQUESTED -> tr(
        "Bzz requested a vibration. Android does not confirm that the phone vibrated.",
        "Bzz a demandé une vibration à Android. Android ne confirme pas si le téléphone a vibré.",
    )
    Result.DISABLED -> tr("Check the Bzz switch on the home screen.",
        "Vérifie l’interrupteur de Bzz sur l’accueil.")
    Result.SILENT -> tr("Turn off silent mode and try again.",
        "Désactive le mode silencieux et réessaie.")
    Result.FILTERED -> tr("Check Do Not Disturb and Android notification filters.",
        "Vérifie le mode « Ne pas déranger » et les filtres de notifications Android.")
    Result.QUIET -> tr("Check the alert mode and vibration for this notification category.",
        "Vérifie le mode d’alerte et le vibreur de cette catégorie de notifications.")
    Result.GROUP_OFF -> tr("Enable the app’s group on the home screen.",
        "Active le groupe de cette application sur l’accueil.")
    Result.UNLOCKED -> tr("Lock your phone or change the group’s unlocked vibration setting.",
        "Verrouille ton téléphone ou modifie le réglage « Téléphone déverrouillé » du groupe.")
    Result.DELAY -> tr("Wait before trying again or shorten the delay.",
        "Attends avant de réessayer ou réduis le délai après la vibration.")
    Result.BUSY -> tr("Wait for the current pattern to finish, then try again.",
        "Attends la fin du motif avant de réessayer.")
    Result.FAILED -> tr("Run the manual test in Diagnostics.", "Lance le test manuel dans le diagnostic.")
}

@Composable
fun History() {
    val events = Store.events
    if (events.isEmpty()) {
        Caption(tr("No events yet", "Aucun événement"))
        return
    }
    val ctx = LocalContext.current
    val apps = remember(events) {
        events.map { it.pkg }.distinct().associateWith { ctx.label(it) }
            .toList().sortedBy { it.second.lowercase() }
    }
    val results = events.map { it.result }.distinct().sortedBy { it.description() }
    var pkg by rememberSaveable { mutableStateOf<String?>(null) }
    var result by rememberSaveable { mutableStateOf<Result?>(null) }
    val appIndex = apps.indexOfFirst { it.first == pkg }
    val resultIndex = results.indexOfFirst { it == result }
    Choices("Application", listOf(tr("All", "Toutes")) + apps.map { it.second }, appIndex + 1) {
        pkg = apps.getOrNull(it - 1)?.first
    }
    Choices(tr("Result", "Résultat"), listOf(tr("All", "Tous")) + results.map { it.description() },
        resultIndex + 1) {
        result = results.getOrNull(it - 1)
    }
    var expanded by remember(pkg, result) { mutableStateOf<Event?>(null) }
    val filtered = events.filter {
        (appIndex < 0 || it.pkg == pkg) && (resultIndex < 0 || it.result == result)
    }
    if (filtered.isEmpty()) Caption(tr("No matching events", "Aucun événement pour ces filtres"))
    filtered.forEach { e ->
        val visible = expanded === e
        val label = if (visible) tr("Hide explanation", "Masquer l’explication")
            else tr("Show explanation", "Afficher l’explication")
        Column(
            full.clickable(onClickLabel = label) { expanded = if (visible) null else e }
                .heightIn(min = 48.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(full, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { EventSummary(e) }
                Icon(
                    if (visible) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    null, tint = colors.onSurfaceVariant,
                )
            }
            if (visible) Text(e.result.explanation(), style = MaterialTheme.typography.bodyMedium)
        }
        HorizontalDivider()
    }
}

@Composable
fun Diagnostics(open: (String) -> Unit) {
    val ctx = LocalContext.current
    val c = Store.config
    val last = Store.events.firstOrNull()
    val lifecycle = (LocalActivity.current as BzzActivity).lifecycle
    var silent by remember { mutableStateOf(false) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                silent = ctx.getSystemService(AudioManager::class.java).ringerMode ==
                    AudioManager.RINGER_MODE_SILENT
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    Panel {
        Heading(tr("Automatic vibrations", "Vibrations automatiques"))
        when {
            !ctx.motor.hasVibrator() ->
                Text(tr("No vibration motor detected.", "Aucun vibreur détecté."))
            !c.enabled -> Text(tr("Turn on Bzz on the home screen.", "Active Bzz sur l’accueil."))
            !Store.connected && !Store.accessGranted -> AccessButton()
            !Store.connected -> {
                Text(tr("Waiting for Android to reconnect Bzz.", "Bzz attend la reconnexion à Android."))
                TextButton({ open("settings") }) { Text(tr("Check access", "Vérifier l’accès")) }
            }
            c.groups.none { it.enabled } ->
                Text(tr("Enable a group on the home screen.", "Active un groupe sur l’accueil."))
            silent -> Text(tr(
                "Silent mode is on. Switch to vibrate or ring mode to receive automatic vibrations.",
                "Le mode silencieux est actif. Passe en mode vibreur ou sonnerie pour recevoir les vibrations.",
            ))
            else -> Text(tr("Bzz is connected and can receive notifications.",
                "Bzz est connecté et peut recevoir les notifications."))
        }
    }
    Panel {
        Heading(tr("Last notification", "Dernière notification"))
        when {
            !c.history -> {
                Caption(tr("Local history is off.", "L’historique local est désactivé."))
                TextButton({ open("settings") }) { Text(tr("Settings", "Réglages")) }
            }
            last == null -> Caption(tr(
                "No events yet. Lock your phone and have someone send you a message.",
                "Aucun événement. Verrouille ton téléphone et demande à quelqu’un de t’envoyer un message.",
            ))
            else -> {
                EventSummary(last)
                Text(last.result.explanation())
                TextButton({ open("history") }) { Text(tr("View history", "Voir l’historique")) }
            }
        }
    }
    Panel {
        Heading(tr("Manual test", "Test manuel"))
        val preview = rememberPreview(presets.first())
        Wave(preview, full.height(40.dp))
        Button({ preview.play() }, full) { Text(tr("Test Double", "Tester Double")) }
        Caption(tr(
            "No vibration? Check that media vibration is above zero. This test bypasses notification rules.",
            "Aucune vibration ? Vérifie que la vibration multimédia dépasse zéro. Ce test ignore les règles de notification.",
        ))
        OutlinedButton({ ctx.openVibrationSettings() }, full) {
            Text(tr("Open vibration settings", "Réglages des vibrations"))
        }
    }
}

@Composable
fun Guide(step: Int, tested: Boolean, pagePadding: Dp, onTest: (Boolean) -> Unit) {
    val progress by animateFloatAsState((step + 1) / 3f, tween(280), label = "Guide progress")
    val padded = full.padding(horizontal = pagePadding)
    Box(padded) { Caption("${step + 1} / 3") }
    LinearProgressIndicator(
        progress = { progress },
        modifier = padded,
        trackColor = colors.onSurface.copy(alpha = .14f),
    )
    AnimatedContent(
        targetState = step,
        modifier = full.fillMaxHeight(),
        transitionSpec = {
            val direction = if (targetState > initialState) 1 else -1
            val enter = slideInHorizontally(tween(280)) { direction * it } + fadeIn(tween(220))
            val exit = slideOutHorizontally(tween(280)) { -direction * it } + fadeOut(tween(220))
            enter togetherWith exit
        },
        label = "Guide step",
    ) { currentStep ->
        Column(padded.verticalScroll(rememberScrollState()).padding(bottom = 14.dp)) {
            GuideStep(currentStep, tested, onTest)
        }
    }
}

@Composable
private fun GuideStep(step: Int, tested: Boolean, onTest: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    Panel {
        when (step) {
            0 -> {
                Text(
                    tr("Feel the rhythm", "Reconnais le rythme"),
                    style = MaterialTheme.typography.headlineMedium,
                )
                Caption(
                    tr(
                        "Give each group of apps its own vibration. Try Double, two short pulses.",
                        "Associe un rythme à chaque groupe d’applications. Essaie Double, deux vibrations courtes.",
                    )
                )
                val preview = rememberPreview(presets.first())
                Wave(preview, full.padding(vertical = 24.dp).height(70.dp))
                val test = {
                    onTest(preview.play())
                }
                if (tested)
                    OutlinedButton(test, full) { Text(tr("Test again", "Tester à nouveau")) }
                else Button(test, full) { Text(tr("Test Double", "Tester Double")) }
            }
            1 -> {
                Heading(tr("Notification access", "Accès aux notifications"))
                Text(
                    tr(
                        "Bzz needs to detect incoming notifications. Android grants broad access. Bzz does not save message content or use the internet.",
                        "Bzz doit détecter les notifications. Android donne un accès étendu. Bzz ne conserve pas le contenu des messages et n’utilise pas Internet.",
                    )
                )
                val manageAccess = {
                    ctx.open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
                if (Store.connected || Store.accessGranted) {
                    Surface(
                        modifier = full,
                        shape = MaterialTheme.shapes.large,
                        color = colors.primary.copy(alpha = 0.10f).compositeOver(colors.surface),
                        contentColor = colors.primary,
                    ) {
                        Row(
                            Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.CheckCircle, null, Modifier.size(20.dp))
                            Text(
                                tr("Access granted", "Accès autorisé"),
                                Modifier.weight(1f).padding(start = 8.dp),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            TextButton(onClick = manageAccess) { Text(tr("Manage", "Gérer")) }
                        }
                    }
                } else {
                    Button(manageAccess, full) {
                        Text(tr("Open Android settings", "Ouvrir les réglages Android"))
                    }
                }
            }
            else -> {
                VibrationSetup()
            }
        }
    }
}

@Composable
fun GuideNavigation(step: Int, tested: Boolean, next: () -> Unit) {
    val primary = when (step) {
        0 -> tested
        1 -> Store.connected || Store.accessGranted
        else -> Store.connected
    }
    val label = if (step < 2) tr("Continue", "Continuer") else tr("Finish", "Terminer")
    if (primary) Button(next, full) { Text(label) }
    else TextButton(next, full) { Text(label) }
}

internal fun Context.openVibrationSettings() {
    val direct =
        Intent(Intent.ACTION_MAIN)
            .setClassName(
                "com.android.settings",
                "com.android.settings.Settings\$VibrationIntensitySettingsActivity",
            )
    try {
        startActivity(direct)
        return
    } catch (_: ActivityNotFoundException) {
        // Some devices do not expose a separate vibration panel.
    } catch (_: SecurityException) {
        // Some system builds restrict access to this panel.
    }
    open(
        Intent(Settings.ACTION_SOUND_SETTINGS)
            .putExtra(":settings:fragment_args_key", "vibration_and_haptics")
    )
}

@Composable
private fun DemoNotification() {
    val context = LocalContext.current
    var sent by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        sent = it && context.sendDemo()
    }
    Caption(tr(
        "Bzz can send a test notification using the default group. Permission to send notifications is optional.",
        "Bzz peut envoyer une notification de test avec le groupe par défaut. L’autorisation d’envoi est facultative.",
    ))
    Button({
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
        ) permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        else sent = context.sendDemo()
    }, full) {
        Text(tr("Send a test notification", "Envoyer une notification de test"))
    }
    when (sent) {
        true -> {
            val result = Store.demoResult
            Caption(when (result) {
                null -> tr("Notification sent. Waiting for Bzz…", "Notification envoyée. En attente de Bzz…")
                Result.REQUESTED -> tr("Bzz detected the notification and requested a vibration.",
                    "Bzz a détecté la notification et demandé une vibration.")
                else -> result.description()
            })
        }
        false -> {
            Caption(tr("Test blocked. You can finish setup without it.",
                "Test bloqué. Tu peux terminer la configuration sans ce test."))
            TextButton({
                context.open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }) { Text(tr("Notification settings", "Réglages des notifications")) }
        }
        null -> Unit
    }
}

@Composable
private fun VibrationSetup(showAccessButton: Boolean = true) {
    val context = LocalContext.current
    if (!Store.config.enabled || !Store.connected) {
        Heading(tr("Keep Android vibrations on", "Garde les vibrations Android actives"))
        Text(
            when {
                !Store.config.enabled ->
                    tr("Enable Bzz in Groups first.", "Active d’abord Bzz dans Groupes.")
                Store.accessGranted ->
                    tr("Wait for Bzz to reconnect.", "Attends que Bzz se reconnecte.")
                else ->
                    tr(
                        "Bzz needs notification access to vibrate automatically. Manual tests can still work.",
                        "Bzz a besoin d’accéder aux notifications pour vibrer automatiquement. Les tests manuels peuvent fonctionner sans cet accès.",
                    )
            }
        )
        if (showAccessButton && Store.config.enabled && !Store.accessGranted) AccessButton()
        return
    }
    Heading(tr("Test a real notification", "Teste une vraie notification"))
    if (showAccessButton) DemoNotification()
    if (!Store.ready) {
        Caption(tr("Keep Android vibrations on. You can adjust them later in Bzz settings.",
            "Garde les vibrations Android actives. Tu pourras les ajuster ensuite dans les réglages de Bzz."))
        return
    }
    Text(
        tr(
            "Keep Android vibrations on. After setup, lock your phone and have someone send a message. Check that you can feel your Bzz pattern.",
            "Garde les vibrations Android actives. Après la configuration, verrouille ton téléphone. Fais-toi envoyer un message et vérifie que tu reconnais le motif de Bzz.",
        )
    )
    Caption(
        tr(
            "This affects all apps. Restore notification vibration if you stop using Bzz.",
            "Ce réglage concerne toutes les applications. Si tu désactives Bzz, réactive la vibration des notifications.",
        )
    )
    Text(
        tr(
            "Keep Media vibration above zero so Bzz can work.\n\nIf you feel two vibrations, set Notification vibration to zero.",
            "Garde le « Vibreur des contenus multimédias » au-dessus de zéro pour que Bzz fonctionne.\n\nSi tu ressens deux vibrations, règle le « Vibreur des notifications » à zéro.",
        )
    )
    OutlinedButton({ context.openVibrationSettings() }, full) {
        Text(tr("Open vibration settings", "Réglages des vibrations"))
    }
}

fun vibrationError() =
    tr(
        "Vibration unavailable. Check your phone’s vibration settings.",
        "Vibration indisponible. Vérifie les réglages de vibration du téléphone.",
    )

@Composable
private fun AccessButton() {
    val context = LocalContext.current
    Button({ context.open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }, full) {
        Text(tr("Grant notification access", "Autoriser l’accès aux notifications"))
    }
}

@Composable
fun ServiceStatus() {
    val c = Store.config
    val active = c.enabled && Store.connected
    val showToggle = !c.enabled || Store.connected
    // Keep the first row at switch height while Android binds the listener.
    var starting by remember { mutableStateOf(!showToggle && Store.accessGranted) }
    val waiting = starting && !showToggle && Store.accessGranted
    if (starting) {
        LaunchedEffect(waiting) {
            if (waiting) delay(1000)
            starting = false
        }
    }
    val context = LocalContext.current
    val statusModifier =
        if (showToggle)
            full.toggleable(c.enabled, role = Role.Switch) {
                Store.save(c.copy(enabled = it))
                if (!it) context.stopVibration()
            }
        else full
    Surface(
        full,
        shape = MaterialTheme.shapes.extraLarge,
        color = if (active) Lime else colors.surface,
        contentColor = if (active) Ink else colors.onSurface,
    ) {
        Column(statusModifier.padding(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (Store.settingsUnreadable)
                    Caption(
                        tr(
                            "Could not read settings. Bzz and history are off. Import a backup or save new settings.",
                            "Réglages illisibles. Bzz et l’historique sont désactivés. Importe une sauvegarde ou enregistre de nouveaux réglages.",
                        )
                    )
                if (waiting) {
                    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                        Heading(tr("Reconnecting…", "Reconnexion en cours…"))
                    }
                } else if (!showToggle) {
                    Heading(
                        if (Store.accessGranted) tr("Reconnecting…", "Reconnexion en cours…")
                        else tr("Access required", "Accès requis")
                    )
                } else
                    ToggleRow(
                        if (active) tr("Bzz is active", "Bzz actif")
                        else tr("Bzz is off", "Bzz désactivé"),
                        c.enabled,
                        modifier = full,
                    )
            }
            FadingContent(if (active || waiting) null else c.enabled) { enabled ->
                if (enabled != null) {
                    Column(
                        Modifier.padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Caption(
                            when {
                                !enabled ->
                                    tr(
                                        "Restore Android notification vibration if you turned it off.",
                                        "Réactive la vibration des notifications Android si tu l’avais coupée.",
                                    )
                                Store.accessGranted ->
                                    tr(
                                        "Automatic vibrations will resume when connected.",
                                        "Les vibrations automatiques reprendront dès la connexion.",
                                    )
                                else ->
                                    tr(
                                        "Only manual tests are available. Keep Android vibrations on.",
                                        "Seuls les tests manuels sont disponibles. Garde les vibrations Android actives.",
                                    )
                            }
                        )
                        if (!enabled && (Store.connected || Store.accessGranted))
                            Caption(
                                if (c.history)
                                    tr(
                                        "Only vibrations are off. Bzz still detects apps and records notifications in local history.",
                                        "Seules les vibrations sont coupées. Bzz détecte toujours les applications et garde une trace des notifications dans l’historique local.",
                                    )
                                else
                                    tr(
                                        "Bzz still detects apps. Local history is off.",
                                        "Bzz détecte toujours les applications. L’historique local est désactivé.",
                                    )
                            )
                        if (enabled && !Store.accessGranted) AccessButton()
                        if (enabled)
                            TextButton(
                                {
                                    Store.save(c.copy(enabled = false))
                                    context.stopVibration()
                                },
                                alignedTextButton,
                            ) {
                                Text(tr("Turn off Bzz", "Désactiver Bzz"))
                            }
                    }
                }
            }
        }
    }
}
