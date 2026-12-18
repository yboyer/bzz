package app.bzz

import android.app.*
import android.content.*
import android.media.*
import android.os.*
import android.service.notification.*
import androidx.compose.runtime.*
import androidx.core.content.edit
import org.json.JSONArray

data class Event(
    val time: Long,
    val pkg: String,
    val result: Result,
    val pattern: String,
    val update: Boolean? = null,
)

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
    var demoResult by mutableStateOf<Result?>(null)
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
                Event(
                    t.getLong(0), t.getString(1), Result.valueOf(t.getString(2)), t.getString(3),
                    if (t.isNull(4)) null else t.getBoolean(4),
                )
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
                            JSONArray(listOf(it.time, it.pkg, it.result.name, it.pattern, it.update))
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

// A notification or another test replaces the vibration currently playing.
internal var previewAnimation: kotlinx.coroutines.Job? = null

fun Context.stopVibration() {
    previewAnimation?.cancel()
    previewAnimation = null
    motor.cancel()
}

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
            stopVibration()
            v.vibrate(effect, attributes)
            true
        }
        .getOrDefault(false)

val Context.phoneUnlocked: Boolean
    get() = !getSystemService(KeyguardManager::class.java).isKeyguardLocked &&
        getSystemService(PowerManager::class.java).isInteractive

internal const val DEMO_CHANNEL = "setup_demo"
internal const val DEMO_ID = 1

internal fun Context.sendDemo(): Boolean {
    val manager = getSystemService(NotificationManager::class.java)
    if (!manager.areNotificationsEnabled()) return false
    val title = tr("Bzz test notification", "Notification de test Bzz")
    val channel = NotificationChannel(DEMO_CHANNEL, title, NotificationManager.IMPORTANCE_DEFAULT)
    // Let the notification listener generate the vibration, not the channel.
    channel.enableVibration(false)
    channel.setSound(null, null)
    manager.createNotificationChannel(channel)
    if (manager.getNotificationChannel(DEMO_CHANNEL).importance == NotificationManager.IMPORTANCE_NONE)
        return false
    val notification = Notification.Builder(this, DEMO_CHANNEL)
        .setSmallIcon(R.drawable.logo_foreground)
        .setContentTitle(title)
        .setContentText(tr("Testing the default group.", "Test du groupe par défaut."))
        .setTimeoutAfter(15_000)
        .build()
    Store.demoResult = null
    return try {
        manager.notify(DEMO_ID, notification)
        true
    } catch (_: SecurityException) {
        false
    }
}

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
        val n = sbn.notification
        val demo = pkg == packageName && sbn.id == DEMO_ID && n.channelId == DEMO_CHANNEL
        if (!demo && (pkg == packageName || !Store.ready)) return
        val update = !seen.add(sbn.key)
        val ranking = Ranking()
        val known = rankingMap.getRanking(sbn.key, ranking)
        if (!demo && pkg !in Store.observedApps) Store.observedApps += pkg
        val allowed = interruptionAllowed(known, currentInterruptionFilter) {
            ranking.matchesInterruptionFilter()
        }
        val quiet =
            !known ||
                !ranking.channel.allowsVibration(demo) ||
                n.isQuiet(ranking.importance, sbn.isGroup)
        val a =
            Alert(
                pkg,
                SystemClock.elapsedRealtime(),
                getSystemService(AudioManager::class.java).ringerMode ==
                    AudioManager.RINGER_MODE_SILENT,
                allowed,
                quiet,
                phoneUnlocked,
                motor.hasAmplitudeControl(),
                update = update && !demo,
            )
        val c = Store.config
        val result = Store.engine.notify(c, a) { p, scale -> play(p, scale) }
        if (demo) Store.demoResult = result
        else if (c.history)
            Store.record(
                Event(
                    System.currentTimeMillis(),
                    pkg,
                    result,
                    if (result == Result.REQUESTED) c.pattern(c.group(pkg)).key else "",
                    update,
                )
            )
    }
}

internal fun interruptionAllowed(known: Boolean, filter: Int, matches: () -> Boolean): Boolean? =
    if (!known || filter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) null else matches()

// The demo channel disables Android vibration so only the Bzz pattern plays.
internal fun NotificationChannel?.allowsVibration(demo: Boolean): Boolean =
    demo || this?.shouldVibrate() == true

internal fun Notification.isQuiet(importance: Int, grouped: Boolean): Boolean =
    importance < NotificationManager.IMPORTANCE_DEFAULT ||
        (grouped &&
            if (flags and Notification.FLAG_GROUP_SUMMARY != 0)
                groupAlertBehavior == Notification.GROUP_ALERT_CHILDREN
            else groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY)
