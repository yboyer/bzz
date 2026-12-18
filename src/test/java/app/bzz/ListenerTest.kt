package app.bzz

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config as AndroidConfig

@RunWith(RobolectricTestRunner::class)
@AndroidConfig(sdk = [35, 37])
class ListenerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val normal = NotificationManager.IMPORTANCE_DEFAULT

    private fun load(config: String, events: String): android.content.SharedPreferences {
        val prefs = context.getSharedPreferences(id(), Context.MODE_PRIVATE)
        prefs.edit().putString("config", config).putString("events", events).apply()
        Store.init(object : ContextWrapper(context) {
            override fun getSharedPreferences(name: String, mode: Int) = prefs
        })
        return prefs
    }

    @Test
    fun brokenSettingsPreserveReadableEventsAndDisableTracking() {
        load("{", """[[1,"mail","REQUESTED","double"],[2,"app","INVALID",""]]""")
        assertTrue(Store.settingsUnreadable)
        assertFalse(Store.config.enabled)
        assertFalse(Store.config.history)
        assertEquals(listOf(Event(1, "mail", Result.REQUESTED, "double")), Store.events)
        Store.save(Config())
        assertFalse(Store.settingsUnreadable)
    }

    @Test
    fun brokenHistoryPreservesSettings() {
        val config = Config(delay = 456)
        load(config.encode(), "[")
        assertEquals(config, Store.config)
        assertTrue(Store.events.isEmpty())
    }

    @Test
    fun confirmedImportClearsOnlyConflictingDrafts() {
        load(Config().encode(), "[]")
        val drafts = context.getSharedPreferences("pattern_drafts", Context.MODE_PRIVATE)
        drafts.edit().putString("new", "new").putString("pattern:x", "old")
            .putString("pattern:y", "other").apply()
        val config = Config(custom = listOf(Pattern("x", "Test", listOf(Pulse()))))
        val backup = PendingImport(config)
        assertEquals("old", drafts.getString("pattern:x", null))
        backup.applyTo(context)
        assertEquals(config, Store.config)
        assertFalse(drafts.contains("pattern:x"))
        assertEquals("new", drafts.getString("new", null))
        assertEquals("other", drafts.getString("pattern:y", null))
    }

    @Test
    fun unknownFilterOrRankingCannotAuthorizeAnAlert() {
        val priority = NotificationManager.INTERRUPTION_FILTER_PRIORITY
        assertNull(interruptionAllowed(false, priority) { error("Missing ranking") })
        assertNull(interruptionAllowed(true, NotificationManager.INTERRUPTION_FILTER_UNKNOWN) { true })
        assertEquals(false, interruptionAllowed(true, priority) { false })
        assertEquals(true, interruptionAllowed(true, priority) { true })
    }

    @Test
    fun channelVibrationIsRequiredRegardlessOfSound() {
        val channel = NotificationChannel("test", "Test", normal)
        channel.enableVibration(false)
        assertNotNull(channel.sound)
        assertFalse(channel.allowsVibration(demo = false))
        channel.setSound(null, null)
        assertFalse(channel.allowsVibration(demo = false))
        assertTrue(channel.allowsVibration(demo = true))
        channel.enableVibration(true)
        assertTrue(channel.allowsVibration(demo = false))
        assertFalse(null.allowsVibration(demo = false))
    }

    @Test
    fun notificationImportanceStillAppliesToFirstPost() {
        val n = Notification.Builder(context, "test").setOnlyAlertOnce(true).build()
        assertFalse(n.isQuiet(normal, grouped = false))
        assertTrue(n.isQuiet(NotificationManager.IMPORTANCE_LOW, grouped = false))
    }

    @Test
    fun historyPreservesNotificationTypeAndLegacyEvents() {
        val config = Config().encode()
        val prefs = load(config, """[[1,"mail","SILENT",""]]""")
        Store.record(Event(2, "mail", Result.REQUESTED, "double", update = false))
        Store.record(Event(3, "mail", Result.UPDATE, "", update = true))
        load(config, prefs.getString("events", null)!!)
        assertEquals(listOf(true, false, null), Store.events.map { it.update })
        assertEquals(Result.UPDATE, Store.events.first().result)
    }

    @Test
    fun groupRulesDistinguishChildrenAndSummary() {
        fun quiet(summary: Boolean, behavior: Int) =
            Notification.Builder(context, "test")
                .setGroup("messages")
                .setGroupSummary(summary)
                .setGroupAlertBehavior(behavior)
                .build()
                .isQuiet(normal, grouped = true)

        assertTrue(quiet(true, Notification.GROUP_ALERT_CHILDREN))
        assertFalse(quiet(false, Notification.GROUP_ALERT_CHILDREN))
        assertFalse(quiet(true, Notification.GROUP_ALERT_SUMMARY))
        assertTrue(quiet(false, Notification.GROUP_ALERT_SUMMARY))
        assertFalse(quiet(true, Notification.GROUP_ALERT_ALL))
    }
}
