package app.bzz

import android.content.*
import android.os.*
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.core.content.edit
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import kotlin.math.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

internal class PulseDrag(private val initial: Pulse, private val amplitudeSupported: Boolean) {
    private var axis: Orientation? = null
    private var distance = 0f

    fun move(dx: Float, dy: Float): Pulse {
        // Compose has already applied touch slop. Keep the first direction until release.
        if (axis == null) {
            if (dx == 0f && dy == 0f) return initial
            axis = if (abs(dx) >= abs(dy)) Orientation.Horizontal else Orientation.Vertical
        }
        if (axis == Orientation.Horizontal) {
            distance += dx
            return initial.copy(ms = (initial.ms + distance * 4).roundToInt().coerceIn(10, 5000))
        }
        if (!amplitudeSupported) return initial
        distance += dy
        if (distance.roundToInt() == 0) return initial
        val base = if (initial.level == 0) 75 else initial.level
        return initial.copy(level = (base - distance).roundToInt().coerceIn(1, 100))
    }
}

class EditHistory : ViewModel() {
    val undo = mutableStateListOf<List<Pulse>>()
    val redo = mutableStateListOf<List<Pulse>>()
}

@Composable
fun Editor(key: String, back: () -> Unit, switch: (String) -> Unit) {
    val c = Store.config
    val existing = c.patterns.find { it.key == key }
    val locked = existing in presets
    val amp = LocalContext.current.motor.hasAmplitudeControl()
    val activity = LocalActivity.current as ComponentActivity
    val drafts = activity.getSharedPreferences("pattern_drafts", Context.MODE_PRIVATE)
    val slot = remember(key) { existing?.let { "pattern:$key" } ?: "new" }
    val draft = remember { drafts.getString(slot, null)?.let { JSONObject(it) } }
    val original = existing?.pulses ?: presets.first().pulses
    var name by rememberSaveable {
        mutableStateOf(draft?.getString("name") ?: existing?.title ?: "")
    }
    var pulses by rememberSaveable {
        mutableStateOf(
            draft?.getJSONArray("pulses")?.let { data ->
                List(data.length()) { i ->
                    data.getJSONArray(i).let { Pulse(it.getInt(0), it.getInt(1), it.getInt(2)) }
                }
            } ?: original
        )
    }
    var restored by rememberSaveable { mutableStateOf(draft != null) }
    var saved by remember { mutableStateOf(false) }
    fun clearDraft() {
        drafts.edit { remove(slot) }
        restored = false
    }
    DisposableEffect(activity, slot) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !saved && !locked) {
                if (name == (existing?.title ?: "") && pulses == original) {
                    clearDraft()
                } else {
                    val json =
                        JSONObject()
                            .put("name", name)
                            .put(
                                "pulses",
                                JSONArray(pulses.map { JSONArray(listOf(it.ms, it.gap, it.level)) }),
                            )
                    drafts.edit { putString(slot, json.toString()) }
                }
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }
    val history = remember(activity) { ViewModelProvider(activity)[EditHistory::class.java] }
    val undo = history.undo
    val redo = history.redo
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var edit by remember { mutableStateOf(false) }
    var pauseOnly by rememberSaveable { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var lastUp by remember { mutableLongStateOf(0L) }
    val p = Pattern(key, name.trim(), pulses)
    val preview = rememberPreview(p)
    var playing by remember { mutableStateOf<PatternPreview?>(null) }
    val testing by remember { derivedStateOf { (playing?.progress ?: -1f) >= 0f } }
    var scrollToLast by remember { mutableStateOf(false) }
    val duplicateName = !locked && name.isNotBlank() &&
        c.patterns.any { it.key != key && it.title.trim().equals(name.trim(), ignoreCase = true) }
    fun description(index: Int, pause: Boolean): String {
        val v = pulses[index]
        if (pause)
            return tr("Pause before pulse", "Pause avant la vibration") +
                " ${index+1} · ${durationText(v.gap)}"
        val intensity =
            if (!amp) ""
            else if (v.level == 0) tr(" · System intensity", " · Intensité système")
            else " · ${v.level} %"
        return "Vibration ${index+1} · ${durationText(v.ms)}$intensity"
    }
    fun commit(next: List<Pulse>, old: List<Pulse> = pulses) {
        if (old == next) return
        if (undo.size >= 100) undo.removeAt(0)
        undo.add(old)
        redo.clear()
        pulses = next
        selected = selected.coerceAtMost(next.lastIndex)
    }
    @Composable
    fun Modifier.adjustBlock(index: Int, pause: Boolean): Modifier {
        val blockDescription = description(index, pause)
        val feedback = LocalHapticFeedback.current
        var held by remember { mutableStateOf(false) }
        val scale by animateFloatAsState(if (held) 1.05f else 1f, label = "Block size")
        return this.graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics { contentDescription = blockDescription }
            .clickable(onClickLabel = tr("Edit", "Modifier")) {
                selected = index
                pauseOnly = pause
                edit = true
            }
            .pointerInput(index, pause, amp) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var first = Offset.Zero
                    // Leave ordinary horizontal motion to the scrolling row.
                    val editIntensity =
                        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change =
                                    event.changes.singleOrNull() ?: return@withTimeoutOrNull false
                                if (!change.pressed || change.isConsumed)
                                    return@withTimeoutOrNull false
                                val delta = change.position - down.position
                                if (delta.getDistance() <= viewConfiguration.touchSlop) continue
                                if (pause || !amp || abs(delta.x) >= abs(delta.y))
                                    return@withTimeoutOrNull false
                                first = delta
                                change.consume()
                                break
                            }
                            true
                        }
                    if (editIntensity == false) return@awaitEachGesture
                    val duration = editIntensity == null
                    val old = pulses
                    val initial = old[index]
                    val drag = PulseDrag(initial, amp)
                    var distance = 0f
                    fun update(delta: Offset) {
                        val value =
                            when {
                                pause -> {
                                    distance += delta.x / density
                                    initial.copy(
                                        gap =
                                            (initial.gap + distance * 6)
                                                .roundToInt()
                                                .coerceIn(0, 5000)
                                    )
                                }
                                duration -> drag.move(delta.x / density, 0f)
                                else -> drag.move(0f, delta.y / density)
                            }
                        pulses = old.toMutableList().also { it[index] = value }
                    }
                    selected = index
                    pauseOnly = pause
                    if (duration) {
                        held = true
                        feedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    } else update(first)
                    var completed = false
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.singleOrNull() ?: break
                            if (change.isConsumed || change.id != down.id) break
                            val delta = change.positionChange()
                            change.consume()
                            if (!change.pressed) {
                                completed = true
                                break
                            }
                            update(delta)
                        }
                    } finally {
                        held = false
                        if (completed) commit(pulses, old) else pulses = old
                    }
                }
            }
    }
    fun duplicate() {
        val copy = p.copy(key = id(), name = p.name + tr(" (copy)", " (copie)"))
        Store.save(c.copy(custom = c.custom + copy))
        switch(copy.key)
    }
    if (restored && !locked) Caption(tr("Draft restored", "Brouillon repris"))
    if (locked) {
        Heading(p.title)
        Caption(
            tr("Duplicate this preset to edit it.", "Duplique ce motif prédéfini pour le modifier.")
        )
    } else
        OutlinedTextField(
            name,
            { name = it },
            full,
            shape = textFieldShape,
            label = { Text(tr("Pattern name", "Nom du motif")) },
            singleLine = true,
        )
    if (duplicateName)
        Caption(tr("Another pattern has this name.", "Un autre motif porte déjà ce nom."))
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(durationText(preview.duration), Modifier.weight(1f), fontWeight = FontWeight.Bold)
            if (testing) {
                TextButton({ activity.stopVibration() }) {
                    Text(tr("Stop test", "Arrêter le test"))
                }
            } else {
                IconButton({ if (preview.play()) playing = preview }) {
                    Icon(Icons.Default.PlayArrow, tr("Test pattern", "Tester le motif"))
                }
            }
        }
        Wave(
            preview,
            full.height(64.dp),
            selected = if (locked) null else selected,
            pause = pauseOnly,
        )
        if (!locked) {
            var help by rememberSaveable { mutableStateOf(false) }
            Text(
                description(selected, pauseOnly),
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary,
            )
            val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 3f)
            val scroll = rememberScrollState()
            LaunchedEffect(scrollToLast, pulses.size) {
                if (scrollToLast) {
                    withFrameMillis { }
                    scroll.animateScrollTo(scroll.maxValue)
                    scrollToLast = false
                }
            }
            Row(
                Modifier.horizontalScroll(scroll).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                pulses.forEachIndexed { index, v ->
                    if (index > 0 || v.gap > 0) {
                        Column(
                            modifier =
                                Modifier.width((v.gap * .18f).coerceIn(60f * fontScale, 260f).dp)
                                    .padding(horizontal = 2.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        1.dp,
                                        if (pauseOnly && selected == index) colors.primary
                                        else colors.outlineVariant,
                                        RoundedCornerShape(12.dp),
                                    )
                                    .adjustBlock(index, true)
                                    .padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                "Pause",
                                modifier = Modifier.clearAndSetSemantics {},
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                            Text(
                                durationText(v.gap),
                                modifier = Modifier.clearAndSetSemantics {},
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.primary,
                            )
                        }
                    }
                    val width = (v.ms * .28f).coerceIn(68f * fontScale, 260f)
                    Box(
                        Modifier.width(width.dp)
                            .height(120.dp)
                            .padding(horizontal = 2.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceVariant)
                            .adjustBlock(index, false),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            full
                                .fillMaxHeight(if (v.level == 0) .75f else v.level / 100f)
                                .background(
                                    if (!pauseOnly && selected == index) Lime else Color(0xffafcfa1)
                                )
                        )
                        Text(
                            durationText(v.ms),
                            Modifier.align(Alignment.Center)
                                .clearAndSetSemantics {}
                                .background(Ink, RoundedCornerShape(6.dp))
                                .padding(4.dp),
                            color = Color.White,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
            if (scroll.canScrollForward || scroll.canScrollBackward) {
                val track = colors.surfaceVariant
                val thumb = colors.primary
                Canvas(full.height(4.dp)) {
                    val width = size.width
                    val length =
                        (width * width / (width + scroll.maxValue))
                            .coerceAtLeast(24.dp.toPx())
                            .coerceAtMost(width)
                    val x = (width - length) * scroll.value / scroll.maxValue.coerceAtLeast(1)
                    val radius = CornerRadius(size.height / 2)
                    drawRoundRect(track, cornerRadius = radius)
                    drawRoundRect(thumb, Offset(x, 0f), Size(length, size.height), radius)
                }
            }
            Row(full, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tr(
                        "Tap to edit. Hold and drag sideways to change duration.",
                        "Touche un bloc pour le modifier. Maintiens et glisse sur le côté pour régler la durée.",
                    ),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton({ help = !help }) {
                    Text(if (help) tr("Hide", "Masquer") else tr("Gestures", "Gestes"))
                }
            }
            if (help) {
                Caption(
                    tr(
                        "Swipe to scroll. Drag right to lengthen a block or left to shorten it.",
                        "Balaie pour défiler. Glisse vers la droite pour allonger un bloc ou vers la gauche pour le raccourcir.",
                    )
                )
                if (amp)
                    Caption(
                        tr(
                            "Drag a pulse vertically for intensity.",
                            "Glisse une vibration verticalement pour régler son intensité.",
                        )
                    )
            }
            Row(full, horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(
                    {
                        redo.add(pulses)
                        pulses = undo.removeAt(undo.lastIndex)
                        selected = 0
                        pauseOnly = false
                    },
                    enabled = undo.isNotEmpty(),
                ) {
                    Text(tr("Undo", "Annuler"))
                }
                TextButton(
                    {
                        undo.add(pulses)
                        pulses = redo.removeAt(redo.lastIndex)
                        selected = 0
                        pauseOnly = false
                    },
                    enabled = redo.isNotEmpty(),
                ) {
                    Text(tr("Redo", "Rétablir"))
                }
                IconButton(
                    {
                        commit(pulses + Pulse(gap = 100))
                        scrollToLast = true
                        selected = pulses.lastIndex
                        pauseOnly = false
                    },
                    enabled = pulses.size < 64,
                ) {
                    Icon(Icons.Default.Add, tr("Add pulse", "Ajouter une vibration"))
                }
            }
        }
    }
    FormActions {
        if (!locked) {
            OutlinedButton(
                {
                    recording = !recording
                    lastUp = 0
                },
                full,
            ) {
                Text(
                    if (recording) tr("Stop capture", "Terminer la capture")
                    else tr("Capture rhythm", "Capturer un rythme")
                )
            }
            if (recording) {
                val count = if (lastUp == 0L) 0 else pulses.size
                val elapsed = if (count == 0) 0 else preview.duration
                Text(tr("Pulses", "Vibrations") + " · $count / 64 · " + durationText(elapsed))
                LinearProgressIndicator(progress = { count / 64f }, modifier = full)
                Caption(
                    tr(
                        "First press replaces the rhythm. Hold for the duration of each pulse.",
                        "Le premier appui remplace le rythme. Maintiens le doigt pour définir chaque durée.",
                    )
                )
                fun capturePulse(down: Long, up: Long): Boolean {
                    val before = if (lastUp == 0L) emptyList() else pulses
                    if (before.size >= 64) return false
                    val gap = if (lastUp == 0L) 0 else (down - lastUp).coerceIn(0, 5000).toInt()
                    commit(before + Pulse((up - down).coerceIn(10, 5000).toInt(), gap))
                    lastUp = up
                    scrollToLast = true
                    selected = pulses.lastIndex
                    pauseOnly = false
                    return true
                }
                Box(
                    full
                        .height(160.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(Lime)
                        .semantics {
                            role = Role.Button
                            onClick(label = tr("Add a short pulse", "Ajouter une vibration courte")) {
                                val now = SystemClock.uptimeMillis()
                                capturePulse(now, now + 100)
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    val down = SystemClock.uptimeMillis()
                                    if (tryAwaitRelease())
                                        capturePulse(down, SystemClock.uptimeMillis())
                                }
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (count == 64) tr("Limit reached", "Limite atteinte")
                        else tr("Tap here", "Tapote ici"),
                        color = Ink,
                        fontSize = 22.sp,
                    )
                }
            }
            Button(
                {
                    saved = true
                    clearDraft()
                    Store.save(c.copy(custom = c.custom.filterNot { it.key == key } + p))
                    activity.setResult(android.app.Activity.RESULT_OK, Intent().putExtra("pattern", key))
                    back()
                },
                full,
                enabled = name.isNotBlank(),
            ) {
                Text(tr("Save pattern", "Enregistrer le motif"))
            }
        }
        if (!locked && (restored || name != (existing?.title ?: "") || pulses != original)) {
            Row(full, verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Local draft", "Brouillon local"), Modifier.weight(1f))
                Confirm(
                    tr("Discard", "Abandonner"),
                    tr("Restore the original pattern?", "Revenir au motif initial ?"),
                    modifier = Modifier,
                ) {
                    clearDraft()
                    name = existing?.title ?: ""
                    pulses = original
                    selected = 0
                    pauseOnly = false
                    undo.clear()
                    redo.clear()
                }
            }
        }
        if (existing != null)
            OutlinedButton({ duplicate() }, full, enabled = name.isNotBlank()) {
                Text(tr("Duplicate", "Dupliquer"))
            }
        if (!locked && existing != null) {
            if (c.groups.any { it.pattern == key })
                Caption(
                    tr(
                        "Choose another pattern for linked groups before deleting.",
                        "Choisis un autre motif pour les groupes associés avant de supprimer ce motif.",
                    )
                )
            else
                Confirm(
                    tr("Delete pattern", "Supprimer le motif"),
                    p.name,
                    modifier = full,
                    icon = Icons.Default.Delete,
                ) {
                    saved = true
                    clearDraft()
                    Store.save(c.copy(custom = c.custom - existing))
                    back()
                }
        }
    }
    if (edit) {
        val v = pulses[selected]
        var ms by remember { mutableStateOf(v.ms.toString()) }
        var gap by remember { mutableStateOf(v.gap.toString()) }
        var level by remember { mutableStateOf(v.level.toString()) }
        val valid =
            ms.toIntOrNull() in 10..5000 &&
                gap.toIntOrNull() in 0..5000 &&
                level.toIntOrNull() in 0..100
        AlertDialog(
            { edit = false },
            title = { Text(if (pauseOnly) "Pause" else "Vibration ${selected+1}") },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val keyboard = KeyboardOptions(keyboardType = KeyboardType.Number)
                    if (!pauseOnly)
                        OutlinedTextField(
                            ms,
                            { ms = it },
                            shape = textFieldShape,
                            label = { Text(tr("Duration", "Durée") + " (10–5000 ms)") },
                            keyboardOptions = keyboard,
                        )
                    OutlinedTextField(
                        gap,
                        { gap = it },
                        shape = textFieldShape,
                        label = {
                            Text(
                                (if (pauseOnly) tr("Duration", "Durée")
                                else tr("Pause before", "Pause avant")) + " (0–5000 ms)"
                            )
                        },
                        keyboardOptions = keyboard,
                    )
                    if (amp && !pauseOnly) {
                        OutlinedTextField(
                            level,
                            { level = it },
                            shape = textFieldShape,
                            label = { Text(tr("Intensity", "Intensité") + " (0–100)") },
                            keyboardOptions = keyboard,
                        )
                        Caption(
                            tr("0 uses the system default.", "0 utilise l’intensité du système.")
                        )
                    }
                    if (!pauseOnly && pulses.size > 1)
                        TextButton({
                            commit(pulses.filterIndexed { i, _ -> i != selected })
                            edit = false
                        }) {
                            Text(tr("Remove pulse", "Retirer la vibration"), color = colors.error)
                        }
                }
            },
            confirmButton = {
                TextButton(
                    {
                        commit(
                            pulses.toMutableList().also {
                                it[selected] = Pulse(ms.toInt(), gap.toInt(), level.toInt())
                            }
                        )
                        edit = false
                    },
                    enabled = valid,
                ) {
                    Text("OK")
                }
            },
            dismissButton = { TextButton({ edit = false }) { Text(tr("Cancel", "Annuler")) } },
        )
    }
}
