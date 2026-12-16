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
    fun failClosed() {
        assertEquals(Result.SILENT, send(alert.copy(silent = true)))
        assertEquals(Result.FILTERED, send(alert.copy(allowed = null)))
        assertEquals(Result.FILTERED, send(alert.copy(allowed = false)))
        assertEquals(Result.QUIET, send(alert.copy(quiet = true)))
        assertEquals(Result.DISABLED, send(c = config.copy(enabled = false)))
        assertEquals(0, scale)
    }

    @Test
    fun sameGroupAndCooldown() {
        assertEquals(Result.REQUESTED, send())
        assertEquals(Result.BUSY, send(alert.copy(pkg = "calendar", now = 50)))
        assertEquals(Result.REQUESTED, send(alert.copy(pkg = "calendar", now = 300)))
        assertEquals(Result.DELAY, send(alert.copy(now = 999)))
        assertEquals(Result.REQUESTED, send(alert.copy(now = 1000)))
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
        assertEquals(Result.UNLOCKED, send(a, config.copy(mode = Mode.OFF)))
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
