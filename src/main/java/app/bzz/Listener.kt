package app.bzz

import android.app.*
import android.content.*
import android.media.*
import android.os.*
import android.service.notification.*
import androidx.compose.runtime.*
import androidx.core.content.edit
import org.json.JSONArray

data class Event(val time: Long, val pkg: String, val result: Result, val pattern: String)

object Store {
    private lateinit var prefs: SharedPreferences
    var config by mutableStateOf(Config())
        private set

    var settingsUnreadable by mutableStateOf(false)
        private set
    var events by mutableStateOf(listOf<Event>())
    var observedApps by mutableStateOf(emptySet<String>())
    var connected by mutableStateOf(false)
    var accessGranted by mutableStateOf(false)
    val engine = Engine()

    fun init(context: Context) {
        val current = context.getSharedPreferences("bzz", Context.MODE_PRIVATE)
        if (::prefs.isInitialized && prefs === current) return
        prefs = current
        val loaded = runCatching { prefs.getString("config", null)?.let(::decode) ?: Config() }
        settingsUnreadable = loaded.isFailure
        config = loaded.getOrElse { Config(enabled = false, history = false) }
        events = readEvents(current)
    }

    private fun readEvents(current: SharedPreferences): List<Event> {
        val data = runCatching { JSONArray(current.getString("events", "[]")) }
            .getOrNull() ?: return emptyList()
        return (0 until data.length()).mapNotNull { i ->
            runCatching {
                val t = data.getJSONArray(i)
                Event(t.getLong(0), t.getString(1), Result.valueOf(t.getString(2)), t.getString(3))
            }.getOrNull()
        }.take(50)
    }

    fun save(c: Config, encoded: String = c.encode()) {
        config = c
        settingsUnreadable = false
        prefs.edit { putString("config", encoded) }
        if (!c.history) record(null)
        if (!c.enabled) engine.reset()
    }

    fun record(event: Event?) {
        events = if (event == null) emptyList() else (listOf(event) + events).take(50)
        prefs.edit {
            putString(
                "events",
                JSONArray(
                        events.map {
                            JSONArray(listOf(it.time, it.pkg, it.result.name, it.pattern))
                        }
                    )
                    .toString(),
            )
        }
    }

    var ready: Boolean
        get() = runCatching { prefs.getBoolean("ready", false) }.getOrDefault(false)
        set(value) {
            prefs.edit { putBoolean("ready", value) }
        }
}

@Suppress("DEPRECATION")
val Context.motor: Vibrator
    get() = getSystemService(Vibrator::class.java)

@Suppress("DEPRECATION")
fun Context.play(p: Pattern, scale: Int = 100): Boolean =
    runCatching {
            val v = motor
            if (!v.hasVibrator()) return false
            val times = p.pulses.flatMap { listOf(it.gap.toLong(), it.ms.toLong()) }.toLongArray()
            val levels =
                p.pulses
                    .flatMap {
                        val value =
                            when {
                                !v.hasAmplitudeControl() || (it.level == 0 && scale == 100) ->
                                    VibrationEffect.DEFAULT_AMPLITUDE
                                else ->
                                    ((if (it.level == 0) 100 else it.level) * scale * 255 / 10000)
                                        .coerceIn(1, 255)
                            }
                        listOf(0, value)
                    }
                    .toIntArray()
            val effect = VibrationEffect.createWaveform(times, levels, -1)
            val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
            v.cancel()
            v.vibrate(effect, attributes)
            true
        }
        .getOrDefault(false)

class Listener : NotificationListenerService() {
    private val seen = mutableSetOf<String>()

    override fun onListenerConnected() {
        Store.init(this)
        Store.connected = true
        seen.clear()
        activeNotifications?.forEach { seen.add(it.key) }
    }

    override fun onListenerDisconnected() {
        Store.connected = false
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        seen.remove(sbn.key)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        Store.init(this)
        val pkg = sbn.packageName
        if (pkg == packageName || !Store.ready) return
        val n = sbn.notification
        val update = !seen.add(sbn.key)
        val ranking = Ranking()
        val known = rankingMap.getRanking(sbn.key, ranking)
        if (pkg !in Store.observedApps) Store.observedApps += pkg
        val allowed = interruptionAllowed(known, currentInterruptionFilter) {
            ranking.matchesInterruptionFilter()
        }
        val quiet = !known || n.isQuiet(ranking.importance, update, sbn.isGroup)
        val a =
            Alert(
                pkg,
                SystemClock.elapsedRealtime(),
                getSystemService(AudioManager::class.java).ringerMode ==
                    AudioManager.RINGER_MODE_SILENT,
                allowed,
                quiet,
                !getSystemService(KeyguardManager::class.java).isKeyguardLocked &&
                    getSystemService(PowerManager::class.java).isInteractive,
                motor.hasAmplitudeControl(),
            )
        val c = Store.config
        val result = Store.engine.notify(c, a) { p, scale -> play(p, scale) }
        if (c.history)
            Store.record(
                Event(
                    System.currentTimeMillis(),
                    pkg,
                    result,
                    if (result == Result.REQUESTED) c.pattern(c.group(pkg)).key else "",
                )
            )
    }
}

internal fun interruptionAllowed(known: Boolean, filter: Int, matches: () -> Boolean): Boolean? =
    if (!known || filter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) null else matches()

internal fun Notification.isQuiet(importance: Int, update: Boolean, grouped: Boolean): Boolean =
    importance < NotificationManager.IMPORTANCE_DEFAULT ||
        (update && flags and Notification.FLAG_ONLY_ALERT_ONCE != 0) ||
        (grouped &&
            if (flags and Notification.FLAG_GROUP_SUMMARY != 0)
                groupAlertBehavior == Notification.GROUP_ALERT_CHILDREN
            else groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY)
