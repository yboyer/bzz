package app.bzz

import android.content.*
import android.os.*
import android.provider.Settings
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.core.content.edit
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import java.text.DateFormat
import java.util.Date
import kotlin.math.*
import kotlinx.coroutines.*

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
fun Rules(
    delay: Int?,
    mode: Mode?,
    strength: Int?,
    group: Boolean,
    update: (Int?, Mode?, Int?) -> Unit,
) {
    val c = Store.config
    val inherit = tr("Use global delay", "Utiliser le délai global")
    if (group) Toggle(inherit, delay == null) { update(if (it) null else c.delay, mode, strength) }
    if (delay != null) {
        var value by remember { mutableStateOf(delay.toString()) }
        LaunchedEffect(delay) {
            if ((value.toIntOrNull() ?: 0) != delay) value = delay.toString()
        }
        OutlinedTextField(
            value,
            { s ->
                if (s.isEmpty() || s.toIntOrNull() in 0..60000) {
                    value = s
                    update(s.toIntOrNull() ?: 0, mode, strength)
                }
            },
            full,
            label = { Text(tr("Delay per app (ms)", "Délai par application (ms)")) },
            placeholder = { Text("0") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        Caption(
            tr(
                "0 disables the delay. Maximum 60,000 ms.",
                "0 désactive le délai. Maximum 60 000 ms.",
            )
        )
    }
    val amp = LocalContext.current.motor.hasAmplitudeControl()
    val modes =
        buildList<Mode?> {
            if (group) add(null)
            add(Mode.NORMAL)
            if (amp) add(Mode.SOFT)
            add(Mode.OFF)
        }
    Choices(
        tr("Unlocked", "Déverrouillé"),
        modes.map {
            when (it) {
                null -> tr("Global", "Global")
                Mode.NORMAL -> "Normal"
                Mode.SOFT -> tr("Soft", "Doux")
                Mode.OFF -> tr("Off", "Désactivé")
            }
        },
        modes
            .indexOf(mode)
            .coerceAtLeast(if (group && mode == null) 0 else modes.indexOf(Mode.NORMAL)),
    ) {
        update(delay, modes[it], if (modes[it] == Mode.SOFT) strength ?: c.strength else null)
    }
    if (!amp)
        Caption(
            tr(
                "This device only supports timing. Soft mode is unavailable.",
                "Ce téléphone gère uniquement le rythme. Le mode doux est indisponible.",
            )
        )
    else if (mode == Mode.SOFT) {
        Text(tr("Soft intensity", "Intensité douce") + " · ${strength ?: c.strength} %")
        val intensity = (strength ?: c.strength).toFloat()
        val slider = remember { SliderState(intensity, 0, 1f..100f) }
        slider.value = intensity
        Slider(slider, { update(delay, mode, it.roundToInt()) })
    }
}

@Composable
fun Confirm(label: String, detail: String, action: () -> Unit) {
    var show by remember { mutableStateOf(false) }
    TextButton({ show = true }) { Text(label, color = colors.error) }
    if (show)
        AlertDialog(
            { show = false },
            title = { Text(label) },
            text = { Text(detail) },
            confirmButton = {
                TextButton({
                    show = false
                    action()
                }) {
                    Text(label)
                }
            },
            dismissButton = { TextButton({ show = false }) { Text(tr("Cancel", "Annuler")) } },
        )
}

@Composable
fun GroupForm(key: String, back: () -> Unit) {
    val c = Store.config
    val existing = c.groups.find { it.key == key }
    var g by rememberSaveable { mutableStateOf(existing ?: Group(key)) }
    val ctx = LocalContext.current
    var changes by rememberSaveable { mutableStateOf(Bundle()) }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == android.app.Activity.RESULT_OK) {
                it.data?.getBundleExtra("changes")?.let { result -> changes = result }
            }
        }
    val packages = knownPackages()
    val count = packages.count { (changes.getString(it) ?: c.group(it).key) == key }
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
                label = { Text(tr("Group name", "Nom du groupe")) },
                singleLine = true,
            )
        Toggle(tr("Enabled", "Activé"), g.enabled) { g = g.copy(enabled = it) }
        Choices(
            tr("Pattern", "Motif"),
            c.patterns.map { it.title },
            c.patterns.indexOf(c.pattern(g)),
        ) {
            g = g.copy(pattern = c.patterns[it].key)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Wave(c.pattern(g), Modifier.weight(1f).height(36.dp))
            PreviewButton(c.pattern(g))
        }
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
            Text(tr("Manage apps", "Gérer les applications") + " · $count")
        }
        Caption(
            tr(
                "Save the group to apply all changes.",
                "Enregistre le groupe pour appliquer tous les changements.",
            )
        )
    }
    Panel {
        Rules(g.delay, g.mode, g.strength, true) { d, m, s ->
            g = g.copy(delay = d, mode = m, strength = s)
        }
    }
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
        ) {
            Store.save(c.remove(existing))
            back()
        }
}

fun Context.label(pkg: String) =
    runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        }
        .getOrDefault(pkg)

@Composable
private fun knownPackages(): Set<String> {
    val ctx = LocalContext.current
    val known = Store.config.assignments.keys + Store.events.map { it.pkg } + Store.observedApps
    var installed by remember { mutableStateOf(emptySet<String>()) }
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
    return installed + known - ctx.packageName
}

@Composable
fun Apps(key: String, activity: BzzActivity) {
    val c = Store.config
    val packages = knownPackages()
    val title = activity.intent.getStringExtra("title").orEmpty()
    var changes by rememberSaveable {
        mutableStateOf(activity.intent.getBundleExtra("changes") ?: Bundle())
    }
    var search by rememberSaveable { mutableStateOf("") }
    var list by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    LaunchedEffect(packages) {
        list =
            withContext(Dispatchers.IO) {
                packages.map { it to activity.label(it) }.sortedBy { it.second.lowercase() }
            }
    }
    fun assigned(pkg: String) = changes.getString(pkg) ?: c.group(pkg).key
    val count = packages.count { assigned(it) == key }
    Heading("$title · $count")
    Button(
        {
            activity.setResult(
                android.app.Activity.RESULT_OK,
                Intent().putExtra("changes", changes),
            )
            activity.finish()
        },
        full,
    ) {
        Text(tr("Use selection", "Valider la sélection"))
    }
    Caption(tr("Back cancels this selection.", "Retour annule cette sélection."))
    OutlinedTextField(
        search,
        { search = it },
        full.padding(vertical = 12.dp),
        singleLine = true,
        label = { Text(tr("Search", "Rechercher")) },
    )
    LazyColumn {
        items(
            list.filter { it.second.contains(search, true) || it.first.contains(search, true) },
            key = { it.first },
        ) { (pkg, label) ->
            val selected = assigned(pkg) == key
            val editable = key != "default" || c.group(pkg).key != "default"
            fun click() {
                if (!editable) return
                val original = c.group(pkg).key
                val destination =
                    if (!selected) key else if (original == key) "default" else original
                changes =
                    Bundle(changes).apply {
                        if (destination == original) remove(pkg) else putString(pkg, destination)
                    }
            }
            Row(
                full
                    .toggleable(selected, enabled = editable, role = Role.Checkbox) { click() }
                    .heightIn(min = 48.dp)
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Heading(label)
                    Caption(
                        if (selected) title else c.groups.first { it.key == assigned(pkg) }.title
                    )
                }
                Checkbox(selected, null, enabled = editable)
            }
        }
    }
}

internal class PendingImport(val config: Config) {
    private val encoded = config.encode()

    fun applyTo(context: Context) {
        context.getSharedPreferences("pattern_drafts", Context.MODE_PRIVATE).edit {
            config.custom.forEach { remove("pattern:${it.key}") }
        }
        Store.engine.reset()
        Store.save(config, encoded)
    }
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
        val imported = backup.config
        AlertDialog(
            { pending = null },
            title = { Text(tr("Replace settings?", "Remplacer les réglages ?")) },
            text = {
                Text(
                    "${imported.groups.size} " +
                        tr("groups", "groupes") +
                        " · ${imported.custom.size} " +
                        tr("custom patterns", "motifs personnels") +
                        if (imported.custom.isEmpty()) "" else tr(
                            "\nLocal drafts for imported patterns will be deleted.",
                            "\nLes brouillons locaux des motifs importés seront supprimés.",
                        )
                )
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
    Panel {
        Heading(tr("Defaults", "Réglages globaux"))
        Rules(c.delay, c.mode, c.strength, false) { d, m, s ->
            Store.save(c.copy(delay = d!!, mode = m!!, strength = s ?: c.strength))
        }
    }
    Panel {
        Heading(tr("Notification access", "Accès aux notifications"))
        TextButton({ ctx.open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
            Text(
                if (Store.connected) tr("Connected · Manage", "Connecté · Gérer")
                else if (Store.accessGranted) tr("Reconnecting · Manage", "Reconnexion · Gérer")
                else tr("Grant access", "Autoriser l’accès")
            )
        }
    }
    Panel {
        VibrationSetup()
        TextButton({ open("guide") }) { Text(tr("View setup guide", "Revoir le guide")) }
    }
    Panel {
        Toggle(tr("Local history", "Historique local"), c.history) {
            Store.save(c.copy(history = it))
        }
        Caption(
            tr(
                "Last 50 events. Turning this off clears them.",
                "50 derniers événements. La désactivation efface l’historique.",
            )
        )
        if (c.history)
            TextButton({ open("history") }) { Text(tr("View history", "Voir l’historique")) }
        Heading(tr("Backup", "Sauvegarde"))
        Caption(
            tr(
                "Settings only. History is excluded.",
                "Réglages uniquement. L’historique est exclu.",
            )
        )
        Row {
            TextButton({ export.launch("bzz.json") }) { Text(tr("Export", "Exporter")) }
            TextButton({ importFile.launch(arrayOf("application/json", "text/plain")) }) {
                Text(tr("Import", "Importer"))
            }
        }
    }
    Caption("Bzz 1.0 · GPLv3")
}

@Composable
fun History() {
    val ctx = LocalContext.current
    if (Store.events.isEmpty()) Caption(tr("No events yet", "Aucun événement"))
    Store.events.forEach { e ->
        val reason =
            when (e.result) {
                Result.REQUESTED ->
                    tr("Requested", "Demande envoyée") +
                        " · " +
                        (Store.config.patterns.find { it.key == e.pattern }?.title ?: "—")
                Result.DISABLED -> tr("Bzz off", "Bzz désactivé")
                Result.SILENT -> tr("Silent mode", "Mode silencieux")
                Result.FILTERED -> tr("Blocked or unknown filter", "Filtre bloquant ou inconnu")
                Result.QUIET -> tr("Quiet notification", "Notification silencieuse")
                Result.GROUP_OFF -> tr("Group off", "Groupe désactivé")
                Result.UNLOCKED -> tr("Off while unlocked", "Désactivé au déverrouillage")
                Result.DELAY -> tr("Delay active", "Délai actif")
                Result.BUSY -> tr("Group already vibrating", "Vibration du groupe en cours")
                Result.FAILED -> vibrationError()
            }
        Heading(remember(e.pkg) { ctx.label(e.pkg) })
        Caption(
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM)
                .format(Date(e.time)) + " · " + reason
        )
        HorizontalDivider()
    }
}

@Composable
fun Guide(step: Int, previous: () -> Unit, next: () -> Unit) {
    var tested by rememberSaveable { mutableStateOf(false) }
    val ctx = LocalContext.current
    Caption("${step+1} / 3")
    LinearProgressIndicator(
        progress = { (step + 1) / 3f },
        modifier = full,
        trackColor = colors.onSurface.copy(alpha = .14f),
    )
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
                Wave(presets.first(), full.padding(vertical = 24.dp).height(70.dp))
                val test = {
                    tested = ctx.play(presets.first())
                    if (!tested) ctx.message(vibrationError())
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
    if ((step == 0 && !tested) || (step == 2 && !Store.connected))
        TextButton(next, full) {
            Text(if (step == 2) tr("Finish", "Terminer") else tr("Continue", "Continuer"))
        }
    else
        Button(next, full) {
            Text(if (step < 2) tr("Continue", "Continuer") else tr("Finish", "Terminer"))
        }
    if (step > 0) TextButton(previous) { Text(tr("Previous", "Précédent")) }
}

internal fun Context.openVibrationSettings() {
    // On Pixel this opens the full vibration panel. Other handlers may only show keyboard settings.
    val direct =
        Intent("android.settings.KEYBOARD_VIBRATION_SETTINGS")
            .setClassName(
                "com.android.settings",
                "com.google.android.settings.accessibility.KeyboardVibrationSettingsActivity",
            )
    try {
        startActivity(direct)
        return
    } catch (_: ActivityNotFoundException) {
        // The Pixel panel is optional.
    } catch (_: SecurityException) {
        // Some system builds restrict access to this panel.
    }
    open(
        Intent(Settings.ACTION_SOUND_SETTINGS)
            .putExtra(":settings:fragment_args_key", "vibration_and_haptics")
    )
}

@Composable
private fun VibrationSetup() {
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
        if (Store.config.enabled && !Store.accessGranted) AccessButton()
        return
    }
    Heading(tr("Test a real notification", "Teste une vraie notification"))
    Text(
        tr(
            "Keep Android vibrations on. After setup, lock your phone and have someone send a message. Check that you can feel your Bzz pattern.",
            "Garde les vibrations Android actives. Après la configuration, verrouille ton téléphone. Fais-toi envoyer un message et vérifie que tu reconnais le motif de Bzz.",
        )
    )
    if (!Store.ready) {
        Caption(
            tr(
                "If you feel two vibrations, open Bzz settings after this test.",
                "Si tu sens deux vibrations, ouvre les réglages de Bzz après cet essai.",
            )
        )
        return
    }
    Caption(
        tr(
            "This affects all apps. Restore notification vibration if you stop using Bzz.",
            "Ce réglage concerne toutes les applications. Si tu désactives Bzz, réactive la vibration des notifications.",
        )
    )
    Text(
        tr(
            "Only if you feel both vibrations, set Notification vibration to zero in Vibration & haptics. Keep Media vibration above zero.",
            "Si tu sens les deux vibrations, ouvre « Vibrations et retour haptique ». Règle la vibration des notifications à zéro. Garde la vibration multimédia au-dessus de zéro.",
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
    val context = LocalContext.current
    Surface(
        full,
        shape = MaterialTheme.shapes.extraLarge,
        color = if (active) Lime else colors.surface,
        contentColor = if (active) Ink else colors.onSurface,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (Store.settingsUnreadable)
                Caption(
                    tr(
                        "Could not read settings. Bzz and history are off. Import a backup or save new settings.",
                        "Réglages illisibles. Bzz et l’historique sont désactivés. Importe une sauvegarde ou enregistre de nouveaux réglages.",
                    )
                )
            if (c.enabled && !Store.connected) {
                Heading(
                    if (Store.accessGranted) tr("Reconnecting…", "Reconnexion en cours…")
                    else tr("Access required", "Accès requis")
                )
            } else
                Toggle(
                    if (active) tr("Bzz is active", "Bzz actif")
                    else tr("Bzz is off", "Bzz désactivé"),
                    c.enabled,
                ) {
                    Store.save(c.copy(enabled = it))
                    if (!it) context.motor.cancel()
                }
            if (!active) {
                Caption(
                    when {
                        !c.enabled ->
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
                if (!c.enabled && (Store.connected || Store.accessGranted))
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
                if (c.enabled && !Store.accessGranted) AccessButton()
                if (c.enabled)
                    TextButton({
                        Store.save(c.copy(enabled = false))
                        context.motor.cancel()
                    }) {
                        Text(tr("Turn off Bzz", "Désactiver Bzz"))
                    }
            }
        }
    }
}
