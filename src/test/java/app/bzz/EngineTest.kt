package app.bzz

import org.junit.Assert.*
import org.junit.Test

class EngineTest {
    private val engine = Engine()
    private val group = Group("friends", "Friends", "heart")
    private val config = Config(groups = listOf(Group(), group)).assign("chat", group.key)
    private val alert = Alert("mail", 0, false, true, false, false, true)
    private var scale = 0

    private fun send(a: Alert = alert, c: Config = config) =
        engine.notify(c, a) { _, strength ->
            scale = strength
            true
        }

    @Test
    fun updatesNeverPlayOrDelayNewNotifications() {
        for (pkg in listOf("mail", "chat")) {
            val update = alert.copy(pkg = pkg, update = true)
            assertEquals(Result.UPDATE, engine.notify(config, update) { _, _ -> error("Unexpected vibration") })
            assertEquals(Result.REQUESTED, send(update.copy(update = false)))
            assertEquals(Result.UPDATE, send(update.copy(now = 100_000)))
        }
    }

    @Test
    fun groupPreviewUsesAlertIntensity() {
        val soft = group.copy(mode = Mode.SOFT, strength = 27)
        assertEquals(27, soft.vibrationScale(true, true))
        assertEquals(100, soft.vibrationScale(true, false))
        assertEquals(100, soft.vibrationScale(false, true))
        assertNull(soft.copy(mode = Mode.OFF).vibrationScale(true, true))
        assertNull(soft.copy(enabled = false).vibrationScale(false, true))
    }

    @Test
    fun failClosed() {
        assertEquals(Result.SILENT, send(alert.copy(silent = true)))
        assertEquals(Result.FILTERED, send(alert.copy(allowed = null)))
        assertEquals(Result.FILTERED, send(alert.copy(allowed = false)))
        assertEquals(Result.QUIET, send(alert.copy(quiet = true)))
        assertEquals(Result.DISABLED, send(c = config.copy(enabled = false)))
        assertEquals(0, scale)
    }

    @Test
    fun defaultDelayEndsFiftyMillisecondsAfterThePattern() {
        assertEquals(Result.REQUESTED, send())
        assertEquals(Result.BUSY, send(alert.copy(now = 299)))
        assertEquals(Result.DELAY, send(alert.copy(now = 300)))
        assertEquals(Result.DELAY, send(alert.copy(pkg = "calendar", now = 349)))
        assertEquals(Result.REQUESTED, send(alert.copy(now = 350)))
    }

    @Test
    fun fixedDelayStartsAtPatternEndPerApp() {
        val fixed = config.copy(delay = 1000)
        assertEquals(Result.REQUESTED, send(c = fixed))
        assertEquals(Result.BUSY, send(alert.copy(pkg = "calendar", now = 50), fixed))
        assertEquals(Result.REQUESTED, send(alert.copy(pkg = "calendar", now = 300), fixed))
        assertEquals(Result.DELAY, send(alert.copy(now = 1299), fixed))
        assertEquals(Result.REQUESTED, send(alert.copy(now = 1300), fixed))
    }

    @Test
    fun groupDelayStartsAtPatternEnd() {
        val c = config.copy(delay = 1000, groups = listOf(Group(delay = 80), group))
        assertEquals(Result.REQUESTED, send(c = c))
        assertEquals(Result.BUSY, send(alert.copy(now = 299), c))
        assertEquals(Result.DELAY, send(alert.copy(now = 379), c))
        assertEquals(Result.REQUESTED, send(alert.copy(now = 380), c))
    }

    @Test
    fun fixedDelayStartsWhenAnotherGroupInterrupts() {
        val c = config.copy(delay = 100)
        assertEquals(Result.REQUESTED, send(c = c))
        assertEquals(Result.REQUESTED, send(alert.copy(pkg = "chat", now = 50), c))
        assertEquals(Result.DELAY, send(alert.copy(now = 149), c))
        assertEquals(Result.REQUESTED, send(alert.copy(now = 150), c))
    }

    @Test
    fun otherGroupInterrupts() {
        send()
        assertEquals(Result.REQUESTED, send(alert.copy(pkg = "chat", now = 1)))
        assertEquals(Result.REQUESTED, send(alert.copy(pkg = "news", now = 2)))
    }

    @Test
    fun groupOverrides() {
        val c =
            config.copy(
                groups = listOf(Group(), group.copy(delay = 0, mode = Mode.SOFT, strength = 20))
            )
        val a = alert.copy(pkg = "chat", unlocked = true)
        send(a, c)
        assertEquals(20, scale)
        assertEquals(Result.REQUESTED, send(a.copy(now = 980), c))
        assertEquals(
            Result.GROUP_OFF,
            send(a, c.copy(groups = listOf(Group(), group.copy(enabled = false)))),
        )
    }

    @Test
    fun softMode() {
        val a = alert.copy(unlocked = true)
        val disabled = config.copy(groups = listOf(Group(mode = Mode.OFF), group))
        assertEquals(Result.UNLOCKED, send(a, disabled))
        send(a)
        assertEquals(50, scale)
        send(a.copy(now = 1000, amplitude = false))
        assertEquals(100, scale)
        send(alert.copy(now = 2000))
        assertEquals(100, scale)
    }

    @Test
    fun noDelayOnFailure() {
        assertEquals(Result.FAILED, engine.notify(config, alert) { _, _ -> false })
        assertEquals(Result.REQUESTED, send())
    }

    @Test
    fun membership() {
        assertEquals(Group(), config.group("new"))
        assertEquals(Group(), config.remove(group).group("chat"))
        assertEquals(group, config.group("chat"))
        assertTrue(config.assign("chat", "default").assignments.isEmpty())
    }

    @Test
    fun migrateGlobalModeToGroups() {
        val legacy =
            org.json.JSONObject(config.encode())
                .put("version", 1)
                .put("mode", "SOFT")
                .put("strength", 35)
        val groups = legacy.getJSONArray("groups")
        groups.getJSONObject(0).remove("mode")
        groups.getJSONObject(0).remove("strength")
        groups.getJSONObject(1).put("strength", 75)

        val migrated = decode(legacy.toString())
        assertEquals(migrated, decode(migrated.encode()))
        val a = alert.copy(unlocked = true)
        assertEquals(Result.REQUESTED, send(a, migrated))
        assertEquals(35, scale)
        assertEquals(Result.REQUESTED, send(a.copy(pkg = "chat"), migrated))
        assertEquals(75, scale)
    }

    @Test
    fun roundTrip() {
        val c =
            config.copy(
                custom = listOf(Pattern("x", "Test", listOf(Pulse(500, 100, 60)))),
                groups = listOf(Group(), group.copy(pattern = "x", delay = 0, mode = Mode.NORMAL)),
            )
        assertEquals(c, decode(c.encode()))
        assertEquals(11, presets.size)
    }

    @Test
    fun rejectInvalidImport() {
        listOf(
                config.copy(delay = -1),
                config.copy(assignments = mapOf("x" to "bad")),
                config.copy(groups = listOf(Group(pattern = "bad"))),
                config.copy(custom = listOf(Pattern("x", "Test", listOf(Pulse(-1))))),
            )
            .forEach { assertTrue(runCatching { decode(it.encode()) }.isFailure) }
    }
}
