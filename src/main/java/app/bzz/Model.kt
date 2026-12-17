package app.bzz

import java.util.Locale
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

fun tr(en: String, fr: String) = if (Locale.getDefault().language == "fr") fr else en

fun id() = UUID.randomUUID().toString()

// A zero level delegates amplitude to Android. The gap precedes the pulse.
data class Pulse(val ms: Int = 100, val gap: Int = 0, val level: Int = 0) : java.io.Serializable

data class Pattern(
    val key: String,
    val name: String,
    val pulses: List<Pulse>,
    val french: String = name,
) {
    val title
        get() = tr(name, french)
}

private fun preset(key: String, en: String, fr: String, vararg times: Int) =
    Pattern(
        key,
        en,
        times.toList().mapIndexed { i, ms ->
            Pulse(
                ms,
                when {
                    i == 0 -> 0
                    key == "sos" && i % 3 == 0 -> 300
                    key == "heart" && i == 2 -> 350
                    else -> 100
                },
                if (key == "rise") (i + 1) * 25 else 0,
            )
        },
        fr,
    )

val presets =
    listOf(
        preset("double", "Double", "Double", 100, 100),
        preset("one", "Single", "Simple", 100),
        preset("three", "Triple", "Triple", 100, 100, 100),
        preset("short", "Short", "Court", 55),
        preset("long", "Long", "Long", 400),
        preset("heart", "Heartbeat", "Battement", 65, 150, 65, 150),
        preset("rise", "Crescendo", "Crescendo", 120, 120, 120, 120),
        preset("sos", "SOS", "SOS", 100, 100, 100, 300, 300, 300, 100, 100, 100),
        preset("sl", "Short–long", "Court-long", 100, 300),
        preset("sxl", "Short–extra long", "Court-très long", 100, 400),
        preset("ls", "Long–short", "Long-court", 300, 100),
    )

enum class Mode {
    NORMAL,
    SOFT,
    OFF,
}

data class Group(
    val key: String = "default",
    val name: String = "",
    val pattern: String = "double",
    val enabled: Boolean = true,
    val delay: Int? = null,
    val mode: Mode = Mode.SOFT,
    val strength: Int = 50,
) : java.io.Serializable {
    val title
        get() = if (key == "default") tr("Default", "Par défaut") else name

    fun vibrationScale(unlocked: Boolean, amplitude: Boolean): Int? =
        when {
            !enabled -> null
            !unlocked -> 100
            mode == Mode.OFF -> null
            mode == Mode.SOFT && amplitude -> strength
            else -> 100
        }
}

const val VIBRATION_PAUSE_MS = 50
const val DEFAULT_FIXED_DELAY_MS = 1000

data class Config(
    val enabled: Boolean = true,
    val delay: Int? = null, // null waits for the pattern to finish, then adds a short pause.
    val history: Boolean = true,
    val groups: List<Group> = listOf(Group()),
    val assignments: Map<String, String> = emptyMap(),
    val custom: List<Pattern> = emptyList(),
) {
    val patterns
        get() = presets + custom

    fun group(pkg: String) = groups.firstOrNull { it.key == assignments[pkg] } ?: groups.first()

    fun pattern(g: Group) = patterns.first { it.key == g.pattern }

    fun assign(pkg: String, key: String) =
        copy(assignments = if (key == "default") assignments - pkg else assignments + (pkg to key))

    fun remove(g: Group): Config {
        require(g.key != "default")
        return copy(groups = groups - g, assignments = assignments.filterValues { it != g.key })
    }

    fun encode() =
        JSONObject()
            .put("version", 2)
            .put("enabled", enabled)
            .put("delay", delay ?: JSONObject.NULL)
            .put("history", history)
            .put("assignments", JSONObject(assignments))
            .put(
                "groups",
                JSONArray(
                    groups.map { g ->
                        JSONObject()
                            .put("key", g.key)
                            .put("name", g.name)
                            .put("pattern", g.pattern)
                            .put("enabled", g.enabled)
                            .put("delay", g.delay)
                            .put("mode", g.mode.name)
                            .put("strength", g.strength)
                    }
                ),
            )
            .put(
                "patterns",
                JSONArray(
                    custom.map { p ->
                        JSONObject()
                            .put("key", p.key)
                            .put("name", p.name)
                            .put(
                                "pulses",
                                JSONArray(
                                    p.pulses.map { JSONArray(listOf(it.ms, it.gap, it.level)) }
                                ),
                            )
                    }
                ),
            )
            .toString()
}

fun decode(raw: String): Config {
    val json = JSONObject(raw)
    val version = json.getInt("version")
    require(version in 1..2)
    val legacyMode = if (version == 1) Mode.valueOf(json.getString("mode")) else null
    val legacyStrength = if (version == 1) json.getInt("strength") else null
    require(legacyStrength == null || legacyStrength in 1..100)
    fun <T> JSONArray.read(block: (JSONObject) -> T) = List(length()) { block(getJSONObject(it)) }
    val groups =
        json.getJSONArray("groups").read { g ->
            Group(
                g.getString("key"),
                g.getString("name"),
                g.getString("pattern"),
                g.getBoolean("enabled"),
                if (g.has("delay")) g.getInt("delay") else null,
                if (legacyMode != null && !g.has("mode")) legacyMode
                else Mode.valueOf(g.getString("mode")),
                if (legacyStrength != null && !g.has("strength")) legacyStrength
                else g.getInt("strength"),
            )
        }
    val custom =
        json.getJSONArray("patterns").read { p ->
            val a = p.getJSONArray("pulses")
            require(a.length() in 1..64)
            Pattern(
                p.getString("key"),
                p.getString("name"),
                List(a.length()) { i ->
                    val t = a.getJSONArray(i)
                    Pulse(t.getInt(0), t.getInt(1), t.getInt(2)).also {
                        require(it.ms in 10..5000 && it.gap in 0..5000 && it.level in 0..100)
                    }
                },
            )
        }
    val map = json.getJSONObject("assignments")
    val c =
        Config(
            json.getBoolean("enabled"),
            if (json.has("delay") && json.isNull("delay")) null else json.getInt("delay"),
            json.getBoolean("history"),
            groups,
            map.keys().asSequence().associateWith { map.getString(it) },
            custom,
        )
    require(c.delay == null || c.delay in 0..60000)
    require(groups.first().key == "default" && groups.distinctBy { it.key }.size == groups.size)
    require(c.patterns.distinctBy { it.key }.size == c.patterns.size)
    require(custom.all { it.key.isNotBlank() && it.name.isNotBlank() })
    groups.forEach {
        require(
            it.key.isNotBlank() &&
                it.title.isNotBlank() &&
                (it.delay ?: 0) in 0..60000 &&
                it.strength in 1..100
        )
        c.pattern(it)
    }
    require(c.assignments.values.all { key -> groups.any { it.key == key } })
    return c
}

enum class Result {
    REQUESTED,
    UPDATE,
    DISABLED,
    SILENT,
    FILTERED,
    QUIET,
    GROUP_OFF,
    UNLOCKED,
    DELAY,
    BUSY,
    FAILED,
}

data class Alert(
    val pkg: String,
    val now: Long,
    val silent: Boolean,
    val allowed: Boolean?,
    val quiet: Boolean,
    val unlocked: Boolean,
    val amplitude: Boolean,
    val update: Boolean = false,
)

class Engine {
    private val lastEnd = mutableMapOf<String, Long>()
    private var active: String? = null
    private var activeApp: String? = null
    private var until = 0L

    fun reset() {
        active = null
        activeApp = null
        lastEnd.clear()
    }

    fun notify(c: Config, a: Alert, play: (Pattern, Int) -> Boolean): Result {
        val g = c.group(a.pkg)
        val scale = g.vibrationScale(a.unlocked, a.amplitude)
        val delay = g.delay ?: c.delay
        when {
            !c.enabled -> return Result.DISABLED
            a.update -> return Result.UPDATE
            a.silent -> return Result.SILENT
            a.allowed != true -> return Result.FILTERED
            a.quiet -> return Result.QUIET
            !g.enabled -> return Result.GROUP_OFF
            scale == null -> return Result.UNLOCKED
            active == g.key && until > a.now -> return Result.BUSY
            delay != null && lastEnd[a.pkg]?.let { a.now < it + delay } == true ->
                return Result.DELAY
            delay == null && active == g.key && a.now < until + VIBRATION_PAUSE_MS ->
                return Result.DELAY
        }
        val p = c.pattern(g)
        if (!play(p, scale)) return Result.FAILED
        // A new vibration interrupts the previous pattern.
        if (a.now < until) activeApp?.let { lastEnd[it] = a.now }
        activeApp = a.pkg
        active = g.key
        until = a.now + p.pulses.sumOf { it.gap + it.ms }
        lastEnd[a.pkg] = until
        return Result.REQUESTED
    }
}
