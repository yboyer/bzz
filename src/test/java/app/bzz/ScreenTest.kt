package app.bzz

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import java.io.File
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35, 37], qualifiers = "fr-rFR-w390dp-h844dp-port-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val stack = mutableListOf<ActivityController<out BzzActivity>>()
    private val current
        get() = stack.last().get()

    @Before
    fun start() {
        stack.add(Robolectric.buildActivity(MainActivity::class.java).setup())
    }

    // Robolectric records startActivity requests without opening their windows.
    private fun follow() {
        ui.waitForIdle()
        val intent = requireNotNull(shadowOf(current).nextStartedActivity)
        val target = Class.forName(intent.component!!.className).asSubclass(BzzActivity::class.java)
        stack.last().pause().stop()
        if (intent.flags and android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP != 0) {
            val index = stack.indexOfLast { it.get().javaClass == target }
            assertTrue(index >= 0)
            while (stack.size > index) stack.removeAt(stack.lastIndex).destroy()
        }
        stack.add(Robolectric.buildActivity(target, intent).setup())
    }

    private fun returnToParent() {
        ui.waitForIdle()
        assertTrue(current.isFinishing)
        stack.removeAt(stack.lastIndex).pause().stop().destroy()
        stack.last().restart().start().resume().visible()
    }

    @org.junit.After
    fun resetGuide() {
        stack.last().pause().stop()
        stack.asReversed().forEach { it.destroy() }
        Store.ready = false
        Store.connected = false
    }

    fun capture(name: String) {
        val file = File("build/screens/api-${android.os.Build.VERSION.SDK_INT}/$name.png")
        file.parentFile!!.mkdirs()
        ui.waitForIdle()
        ui.runOnIdle {
            val view = current.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun unavailableVibrationPanelFallsBackToSoundSettings() {
        for (error in listOf(android.content.ActivityNotFoundException(), SecurityException())) {
            val attempts = mutableListOf<android.content.Intent>()
            val context =
                object : android.content.ContextWrapper(current) {
                    override fun startActivity(intent: android.content.Intent) {
                        attempts.add(intent)
                        if (attempts.size == 1) throw error
                    }
                }
            context.openVibrationSettings()
            assertEquals(2, attempts.size)
            assertEquals("android.settings.KEYBOARD_VIBRATION_SETTINGS", attempts.first().action)
            assertEquals(android.provider.Settings.ACTION_SOUND_SETTINGS, attempts.last().action)
            assertEquals(
                "vibration_and_haptics",
                attempts.last().getStringExtra(":settings:fragment_args_key"),
            )
        }
    }

    @Test
    fun importRefreshesDelayAndDisabledStatusExplainsHistory() {
        repeat(2) {
            ui.onNodeWithText("Continuer").performScrollTo().performClick()
            follow()
        }
        ui.onNodeWithText("Terminer").performScrollTo().performClick()
        follow()
        ui.runOnIdle {
            Store.connected = true
            Store.save(Store.config.copy(enabled = false))
        }
        ui.onNodeWithText("Seules les vibrations", substring = true).assertExists()
        ui.onNodeWithContentDescription("Réglages").performClick()
        follow()
        ui.onNodeWithText("1000").assertExists()
        ui.runOnIdle { PendingImport(Store.config.copy(delay = 2345)).applyTo(current) }
        ui.onNodeWithText("2345").assertExists()
        ui.onNodeWithText("1000").assertDoesNotExist()
    }

    @Test
    fun guideUsesSystemBack() {
        ui.onNodeWithText("Continuer").performClick()
        follow()
        assertTrue(current is PageActivity)
        assertFalse(current.onBackPressedDispatcher.hasEnabledCallbacks())
        ui.onNodeWithText("Précédent").performClick()
        returnToParent()
        ui.onNodeWithText("1 / 3").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35, 37], qualifiers = "en-rUS-w320dp-h640dp-port-night-xhdpi")
    fun smallDarkScreen() {
        ui.onNodeWithText("Continue").performScrollTo().performClick()
        follow()
        ui.onNodeWithText("Open Android settings").assertExists()
        ui.runOnIdle { Store.connected = true }
        ui.onNodeWithText("Access granted").assertIsDisplayed()
        ui.onNodeWithText("Manage").assertHasClickAction()
        ui.onNodeWithText("Open Android settings").assertDoesNotExist()
        capture("access-dark")
        ui.onNodeWithText("Continue").performScrollTo().performClick()
        follow()
        ui.onNodeWithText("Test a real notification").assertExists()
        ui.onNodeWithText("Open vibration settings").assertDoesNotExist()
        capture("vibration-dark")
        ui.onNodeWithText("Finish").performScrollTo().performClick()
        follow()
        ui.onNodeWithText("Default").assertExists()
        capture("dark")
        ui.onNodeWithContentDescription("Settings").performClick()
        follow()
        ui.onNodeWithText("Defaults").assertExists()
        capture("settings")
        ui.onNodeWithText("View setup guide").performScrollTo().performClick()
        follow()
        repeat(2) {
            ui.onNodeWithText("Continue").performScrollTo().performClick()
            follow()
        }
        ui.onNodeWithText("Finish").performScrollTo().performClick()
        follow()
        ui.onNodeWithText("Defaults").assertIsDisplayed()
        assertEquals(2, stack.size)
    }

    @Test
    fun draftSurvivesBackAndIsRemovedAfterSaving() {
        repeat(2) {
            ui.onNodeWithText("Continuer").performClick()
            follow()
        }
        ui.onNodeWithText("Terminer").performClick()
        follow()
        ui.onNodeWithText("Motifs").performClick()
        ui.onNodeWithText("+ Créer un motif").performClick()
        follow()
        ui.onNodeWithText("Nom du motif").performTextInput("Brouillon")
        ui.onNodeWithContentDescription("Ajouter une vibration").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Retour").performClick()
        returnToParent()
        assertTrue(Store.config.custom.isEmpty())
        ui.onNodeWithText("+ Créer un motif").performClick()
        follow()
        ui.onNodeWithText("Brouillon repris").assertExists()
        ui.onNodeWithText("Brouillon").assertExists()
        ui.onNodeWithText("500 ms").assertExists()
        ui.onNodeWithText("Enregistrer le motif").performScrollTo().performClick()
        returnToParent()
        ui.onNodeWithText("+ Créer un motif").performClick()
        follow()
        ui.onNodeWithText("Brouillon repris").assertDoesNotExist()
        ui.onNodeWithText("300 ms").assertExists()
    }

    @Test
    fun groupSelectionWaitsForSave() {
        repeat(2) {
            ui.onNodeWithText("Continuer").performClick()
            follow()
        }
        ui.onNodeWithText("Terminer").performClick()
        follow()
        ui.onNodeWithText("+ Créer un groupe").performClick()
        follow()
        ui.onNodeWithText("Nom du groupe").performTextInput("Équipe")
        ui.onNodeWithText("Gérer les applications", substring = true)
            .performScrollTo()
            .performClick()
        val picker = requireNotNull(shadowOf(current).nextStartedActivity)
        val key = requireNotNull(picker.getStringExtra("item"))
        val selection = android.os.Bundle().apply { putString("app.example", key) }
        shadowOf(current)
            .receiveResult(
                picker,
                android.app.Activity.RESULT_OK,
                android.content.Intent().putExtra("changes", selection),
            )
        ui.waitForIdle()
        assertEquals(1, Store.config.groups.size)
        assertTrue(Store.config.assignments.isEmpty())
        ui.onNodeWithText("Enregistrer").performScrollTo().performClick()
        returnToParent()
        assertEquals("Équipe", Store.config.group("app.example").title)
    }

    @Test
    @Config(sdk = [35, 37], qualifiers = "fr-rFR-w320dp-h640dp-port-xhdpi")
    fun largeTextEditor() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
        repeat(2) {
            ui.onNodeWithText("Continuer").performScrollTo().performClick()
            follow()
        }
        ui.onNodeWithText("Terminer").performScrollTo().performClick()
        follow()
        ui.onNodeWithText("Motifs").performClick()
        ui.onNodeWithText("+ Créer un motif").performScrollTo().performClick()
        follow()
        ui.onNodeWithText("Gestes").performScrollTo().performClick()
        ui.onNodeWithText("verticalement", substring = true).assertDoesNotExist()
        ui.onNodeWithContentDescription("Vibration 1 · 100 ms")
            .performScrollTo()
            .assertIsDisplayed()
        capture("large-editor")
        ui.onNodeWithText("Enregistrer le motif").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun firstRun() {
        capture("guide")
        ui.onNodeWithText("Continuer").performClick()
        follow()
        ui.runOnIdle { Store.connected = true }
        ui.onNodeWithText("Accès autorisé").assertIsDisplayed()
        ui.onNodeWithText("Gérer").assertHasClickAction()
        capture("access-light")
        ui.runOnIdle { Store.connected = false }
        ui.onNodeWithText("Ouvrir les réglages Android").assertExists()
        ui.onNodeWithText("Continuer").performClick()
        follow()
        ui.onNodeWithText("Garde les vibrations Android actives").assertExists()
        ui.onNodeWithText("Réglages des vibrations").assertDoesNotExist()
        capture("vibration-light")
        ui.onNodeWithText("Terminer").performClick()
        follow()
        ui.onNodeWithText("Par défaut").assertIsDisplayed()
        ui.onNodeWithText("Accès requis").assertExists()
        ui.runOnIdle { Store.accessGranted = true }
        ui.onNodeWithText("Reconnexion en cours…").assertExists()
        ui.runOnIdle { Store.accessGranted = false }
        capture("groups")
        ui.onNodeWithText("Motifs").performClick()
        ui.onNodeWithText("Double").assertIsDisplayed()
        capture("patterns")
        ui.onNodeWithText("+ Créer un motif").performClick()
        follow()
        ui.onNodeWithText("Enregistrer le motif").assertExists()
        capture("editor")
        ui.onNodeWithContentDescription("Pause avant la vibration 2 · 100 ms").performTouchInput {
            swipeLeft()
        }
        ui.onNodeWithText("300 ms").assertExists()
        ui.onNodeWithContentDescription("Pause avant la vibration 2 · 100 ms").performTouchInput {
            down(center)
            advanceEventTime(800)
            moveTo(centerLeft)
            up()
        }
        ui.onNodeWithText("200 ms").assertExists()
        ui.onNodeWithContentDescription("Pause avant la vibration 2 · 0 ms").performTouchInput {
            down(center)
            advanceEventTime(800)
            moveTo(centerRight)
            up()
        }
        ui.onNodeWithContentDescription("Pause avant la vibration 2 · 0 ms").assertDoesNotExist()
        ui.onNodeWithText("Annuler").performClick()
        ui.onNodeWithContentDescription("Pause avant la vibration 2 · 0 ms").assertExists()
        ui.onNodeWithText("Rétablir").performClick()
        ui.onNodeWithContentDescription("Pause avant la vibration 2 · 0 ms").assertDoesNotExist()
        ui.onNodeWithText("Nom du motif").performTextInput("Tempo")
        ui.onNodeWithText("Enregistrer le motif").performScrollTo().performClick()
        returnToParent()
        ui.onNodeWithText("Tempo").assertExists()
        ui.onNodeWithText("Groupes").performClick()
        ui.onNodeWithText("+ Créer un groupe").performClick()
        follow()
        ui.onNodeWithText("Nom du groupe").performTextInput("Travail")
        ui.onNodeWithText("Motif · Double").performScrollTo().performClick()
        ui.onNodeWithText("Tempo").performScrollTo().performClick()
        ui.onNodeWithText("Enregistrer").performScrollTo().performClick()
        returnToParent()
        ui.onNodeWithText("Travail").assertExists()
        ui.onNodeWithText("Tempo").assertExists()
    }
}
