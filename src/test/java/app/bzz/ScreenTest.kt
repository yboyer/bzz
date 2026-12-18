package app.bzz

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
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
    private fun follow(): android.content.Intent {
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
        return intent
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
        Store.observedApps = emptySet()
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
    fun opensVibrationPanelWithIntensityControls() {
        current.openVibrationSettings()
        val intent = requireNotNull(shadowOf(current).nextStartedActivity)
        assertEquals(android.content.Intent.ACTION_MAIN, intent.action)
        assertEquals("com.android.settings", intent.component?.packageName)
        assertEquals(
            "com.android.settings.Settings\$VibrationIntensitySettingsActivity",
            intent.component?.className,
        )
        assertNull(intent.getStringExtra(":settings:fragment_args_key"))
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
            assertEquals(android.content.Intent.ACTION_MAIN, attempts.first().action)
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
            ui.onNodeWithText("Continuer").assertIsDisplayed().performClick()
        }
        ui.onNodeWithText("Terminer").assertIsDisplayed().performClick()
        follow()
        ui.runOnIdle {
            Store.connected = true
            Store.save(Store.config.copy(enabled = false))
        }
        ui.onNodeWithText("Seules les vibrations", substring = true).assertExists()
        ui.onNodeWithContentDescription("Réglages").performClick()
        follow()
        ui.onNodeWithText("Personnaliser le délai").assertIsOff().performClick()
        ui.onNodeWithText("1000").assertExists()
        ui.onNodeWithText("Personnaliser le délai").performClick().assertIsOff()
        val disabled = PendingImport(Store.config.copy(history = false))
        val warning = "efface tous les événements locaux"
        assertTrue(disabled.summary(true).contains(warning))
        assertFalse(disabled.summary(false).contains(warning))
        assertFalse(PendingImport(Store.config.copy(history = true)).summary(true).contains(warning))
        ui.runOnIdle { PendingImport(Store.config.copy(delay = 2345)).applyTo(current) }
        ui.onNodeWithText("2345").assertExists()
        ui.onNodeWithText("Personnaliser le délai").assertIsOn()
        capture("settings-light")
        ui.onNodeWithText("Enregistrer les événements").performScrollTo().performClick()
        ui.onNodeWithText("Voir l’historique").assertDoesNotExist()
        ui.onNodeWithText("Bzz ne conserve aucun événement.").assertExists()
        ui.onNodeWithText("Exporter").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Importer").assertIsDisplayed()
        capture("settings-backup")
        val privacy = ui.onNodeWithText("Politique de confidentialité").performScrollTo()
        capture("settings-privacy")
        privacy.assertIsDisplayed().performClick()
        ui.waitForIdle()
        val intent = requireNotNull(shadowOf(current).nextStartedActivity)
        assertEquals(android.content.Intent.ACTION_VIEW, intent.action)
        assertEquals("https://yboyer.dev/bzz/privacy", intent.dataString)
    }

    @Test
    fun guideNavigatesWithinOneActivity() {
        ui.onNodeWithContentDescription("Retour").assertDoesNotExist()
        ui.onNodeWithText("Continuer").performClick()
        ui.onNodeWithText("2 / 3").assertIsDisplayed()
        ui.onNodeWithText("Continuer").performClick()
        ui.onNodeWithText("3 / 3").assertIsDisplayed()
        assertNull(shadowOf(current).nextStartedActivity)
        ui.runOnIdle { current.onBackPressedDispatcher.onBackPressed() }
        ui.onNodeWithText("2 / 3").assertIsDisplayed()
        ui.onNodeWithContentDescription("Retour").performClick()
        ui.onNodeWithText("1 / 3").assertIsDisplayed()
        assertFalse(current.onBackPressedDispatcher.hasEnabledCallbacks())
    }

    @Test
    @Config(sdk = [35, 37], qualifiers = "en-rUS-w320dp-h640dp-port-night-xhdpi")
    fun smallDarkScreen() {
        ui.onNodeWithText("Continue").assertIsDisplayed().performClick()
        ui.onNodeWithText("Open Android settings").assertExists()
        ui.runOnIdle { Store.connected = true }
        ui.onNodeWithText("Access granted").assertIsDisplayed()
        ui.onNodeWithText("Manage").assertHasClickAction()
        ui.onNodeWithText("Open Android settings").assertDoesNotExist()
        capture("access-dark")
        ui.onNodeWithText("Continue").assertIsDisplayed().performClick()
        ui.onNodeWithText("Test a real notification").assertExists()
        ui.onNodeWithText("Open vibration settings").assertDoesNotExist()
        capture("vibration-dark")
        ui.onNodeWithText("Finish").assertIsDisplayed().performClick()
        follow()
        ui.onNodeWithText("Default").assertExists()
        capture("dark")
        shadowOf(current.motor).setHasAmplitudeControl(true)
        ui.onNodeWithText("Default").performScrollTo().performClick()
        follow()
        ui.onNodeWithText("Test soft vibration").performScrollTo().assertIsDisplayed()
        capture("group-soft-dark")
        val globalDelay = ui.onNodeWithText("Use global delay").performScrollTo()
        val label = ui.onNodeWithText("Use global delay", useUnmergedTree = true)
        val position = label.fetchSemanticsNode().positionInRoot
        globalDelay.assertIsOn().performClick()
        globalDelay.assertIsOff()
        assertEquals(position, label.fetchSemanticsNode().positionInRoot)
        val delayLabel = ui.onNodeWithText("Delay per app (ms)", useUnmergedTree = true)
        val bounds = delayLabel.fetchSemanticsNode().boundsInRoot
        ui.mainClock.autoAdvance = false
        try {
            globalDelay.performClick()
            ui.mainClock.advanceTimeBy(80)
            assertEquals(bounds, delayLabel.fetchSemanticsNode().boundsInRoot)
            ui.mainClock.advanceTimeBy(48)
            assertEquals(bounds, delayLabel.fetchSemanticsNode().boundsInRoot)
        } finally {
            ui.mainClock.autoAdvance = true
        }
        globalDelay.assertIsOn()
        delayLabel.assertDoesNotExist()
        assertEquals(position, label.fetchSemanticsNode().positionInRoot)
        ui.onNodeWithText("Vibration · Soft").performScrollTo().performClick()
        ui.onNodeWithText("Off").performClick()
        ui.onNodeWithText("Test soft vibration").assertDoesNotExist()
        ui.onNodeWithText("Save").performScrollTo().performClick()
        returnToParent()
        ui.onNodeWithContentDescription("Settings").performClick()
        follow()
        ui.onNodeWithText("Delay after vibration").assertExists()
        ui.onNodeWithText("Connected").assertIsDisplayed()
        ui.onNodeWithText("Manage").assertHasClickAction()
        capture("settings")
        ui.runOnIdle {
            Store.connected = false
            Store.accessGranted = false
        }
        ui.onNodeWithText("Grant notification access").assertIsDisplayed().assertHasClickAction()
        ui.runOnIdle { Store.accessGranted = true }
        ui.onNodeWithText("Reconnecting…").assertIsDisplayed()
        ui.runOnIdle {
            Store.accessGranted = false
            Store.connected = true
        }
        ui.onNodeWithText("View setup guide").performScrollTo().performClick()
        follow()
        repeat(2) {
            ui.onNodeWithText("Continue").assertIsDisplayed().performClick()
        }
        ui.onNodeWithText("Finish").assertIsDisplayed().performClick()
        follow()
        ui.onNodeWithText("Delay after vibration").assertIsDisplayed()
        assertEquals(2, stack.size)
    }

    @Test
    fun draftSurvivesBackAndIsRemovedAfterSaving() {
        repeat(2) {
            ui.onNodeWithText("Continuer").performClick()
        }
        ui.onNodeWithText("Terminer").performClick()
        follow()
        ui.onNodeWithText("Bibliothèque de motifs").assertIsDisplayed().performClick()
        follow()
        ui.onNodeWithText("+ Créer un motif").performClick()
        follow()
        ui.onNodeWithText("Nom du motif").performTextInput("Brouillon")
        ui.onNodeWithContentDescription("Ajouter une vibration").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Retour").performClick()
        returnToParent()
        assertTrue(Store.config.custom.isEmpty())
        ui.onNodeWithText("Reprendre le brouillon · Brouillon").performClick()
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
    fun previewSoftVibrationBeforeSaving() {
        repeat(2) {
            ui.onNodeWithText("Continuer").assertIsDisplayed().performClick()
        }
        ui.onNodeWithText("Terminer").assertIsDisplayed().performClick()
        follow()
        val motor = shadowOf(current.motor)
        motor.setHasAmplitudeControl(true)
        ui.onNodeWithText("Par défaut").performScrollTo().performClick()
        follow()
        ui.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(35f) }
        ui.onNodeWithText("35 %").assertExists()
        val preview = ui.onNodeWithText("Tester la vibration douce").performScrollTo()
        capture("group-soft")
        preview.performClick()
        assertTrue(motor.isVibrating)
        assertEquals(50, Store.config.groups.first().strength)
    }

    @Test
    fun appPickerExplainsEmptyListAndEmptySearch() {
        repeat(2) {
            ui.onNodeWithText("Continuer").assertIsDisplayed().performClick()
        }
        ui.onNodeWithText("Terminer").assertIsDisplayed().performClick()
        follow()
        ui.onNodeWithText("+ Créer un groupe").performClick()
        follow()
        ui.onNodeWithText("Nom du groupe").performTextInput("Équipe")
        ui.onNodeWithText("Gérer les applications", substring = true).performScrollTo().performClick()
        follow()
        ui.waitUntil(5_000) { ui.onNodeWithText("Aucune application disponible").isDisplayed() }
        capture("apps-empty")
        ui.runOnIdle { Store.observedApps = setOf("app.example", "app.alpha") }
        ui.waitUntil(5_000) { ui.onNodeWithText("app.example").isDisplayed() }
        fun top(pkg: String) = ui.onNodeWithText(pkg).fetchSemanticsNode().boundsInRoot.top
        assertTrue(top("app.alpha") < top("app.example"))
        ui.onNodeWithText("app.example").performClick()
        assertTrue(top("app.alpha") < top("app.example"))
        ui.onNodeWithText("Par défaut → Équipe").assertIsDisplayed()
        ui.onNodeWithText("Équipe · 1").assertIsDisplayed()
        capture("pending-move")
        ui.onNodeWithText("Valider la sélection").assertDoesNotExist()
        ui.onNodeWithText("app.example").assertIsOn()
        ui.onNodeWithText("app.example").performClick()
        ui.onNodeWithText("Par défaut → Équipe").assertDoesNotExist()
        ui.onNodeWithText("Équipe · 0").assertIsDisplayed()
        ui.runOnIdle { assertFalse(current.onBackPressedDispatcher.hasEnabledCallbacks()) }
        assertTrue(top("app.alpha") < top("app.example"))
        ui.onNodeWithText("Rechercher").performTextInput("absent")
        ui.waitUntil(5_000) {
            ui.onNodeWithText("Aucune application ne correspond à la recherche").isDisplayed()
        }
        capture("apps-search-empty")
        ui.onNodeWithText("Rechercher").performTextReplacement("ALPHA")
        ui.waitUntil(5_000) { ui.onNodeWithText("app.alpha").isDisplayed() }
        ui.onNodeWithText("app.example").assertDoesNotExist()
        ui.onNodeWithText("Rechercher").performTextClearance()
        ui.waitUntil(5_000) { ui.onNodeWithText("app.example").isDisplayed() }
    }

    @Test
    @Config(sdk = [35, 37], qualifiers = "fr-rFR-w320dp-h640dp-port-night-xhdpi")
    fun libraryStaysVisibleWhileScrollingGroups() {
        repeat(2) {
            ui.onNodeWithText("Continuer").assertIsDisplayed().performClick()
        }
        ui.onNodeWithText("Terminer").assertIsDisplayed().performClick()
        follow()
        ui.runOnIdle {
            shadowOf(current.motor).setHasAmplitudeControl(true)
            Store.connected = true
            Store.save(Store.config.copy(groups = listOf(Group(strength = 35)) +
                (1..10).map { Group("g$it", "Groupe $it", enabled = it != 9, mode = Mode.OFF) }))
        }
        ui.onNodeWithText("Téléphone déverrouillé · Douce · 35 %").assertIsDisplayed()
        val library = ui.onNodeWithText("Bibliothèque de motifs").assertIsDisplayed()
        val top = library.fetchSemanticsNode().boundsInRoot.top
        ui.onNodeWithText("Groupe 10").performScrollTo()
        val group = ui.onNodeWithText("Groupe 9").assertIsDisplayed()
        val bounds = group.fetchSemanticsNode().boundsInRoot
        val toggle = ui.onNodeWithContentDescription("Groupe 9")
        toggle.assertIsOff().performClick().assertIsOn()
        assertEquals(bounds, group.fetchSemanticsNode().boundsInRoot)
        toggle.performClick().assertIsOff()
        assertEquals(bounds, group.fetchSemanticsNode().boundsInRoot)
        assertEquals(top, library.fetchSemanticsNode().boundsInRoot.top)
        capture("long-groups")
        library.performClick()
        follow()
        ui.onNodeWithText("+ Créer un motif").assertIsDisplayed()
    }

    @Test
    fun previewDoesNotSelectAndGroupBackProtectsChanges() {
        repeat(2) {
            ui.onNodeWithText("Continuer").performClick()
        }
        ui.onNodeWithText("Terminer").performClick()
        follow()
        ui.onNodeWithText("Par défaut").performScrollTo().performClick()
        follow()
        ui.onNodeWithText("Motif · Double").performClick()
        ui.onNodeWithText("Double").assertIsSelected()
        ui.onNodeWithText("300 ms").assertIsDisplayed()
        val test = ui.onNodeWithContentDescription("Tester · Triple").performScrollTo()
        ui.mainClock.autoAdvance = false
        try {
            test.performClick()
            ui.mainClock.advanceTimeBy(120)
            assertTrue(shadowOf(current.motor).isVibrating)
            assertTrue(previewAnimation?.isActive == true)
            ui.mainClock.advanceTimeBy(500)
            assertNull(previewAnimation)
        } finally {
            ui.mainClock.autoAdvance = true
        }
        ui.onNodeWithText("Double").assertIsSelected()
        ui.onNodeWithText("Triple").assertIsNotSelected()
        val picker = ui.onNode(isDialog()).captureToImage().asAndroidBitmap()
        val file = File("build/screens/api-${android.os.Build.VERSION.SDK_INT}/picker.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { picker.compress(Bitmap.CompressFormat.PNG, 100, it) }
        ui.onNodeWithText("Triple").performClick()
        ui.onNodeWithText("Motif · Triple").assertExists()
        ui.onNodeWithContentDescription("Retour").performClick()
        ui.onNodeWithText("Continuer à modifier").performClick()
        ui.onNodeWithText("Motif · Triple").assertExists()
        ui.runOnIdle { current.onBackPressedDispatcher.onBackPressed() }
        ui.onNodeWithText("Abandonner").performClick()
        returnToParent()
        assertEquals("double", Store.config.groups.first().pattern)
    }

    @Test
    fun diagnosticsRespectHistoryAndExplainTheLastResult() {
        repeat(2) {
            ui.onNodeWithText("Continuer").performClick()
        }
        ui.onNodeWithText("Terminer").performClick()
        follow()
        ui.onNodeWithText("Diagnostic").performClick()
        follow()
        ui.onNodeWithText("Autoriser l’accès aux notifications").assertHasClickAction()
        ui.onNodeWithText("Aucun événement.", substring = true).assertExists()
        ui.runOnIdle {
            Store.connected = true
            Store.record(Event(1000L, "app.example", Result.SILENT, ""))
        }
        ui.onNodeWithText("Désactive le mode silencieux et réessaie.").assertExists()
        ui.onNodeWithText("Voir l’historique").assertHasClickAction()
        capture("diagnostics")
        ui.runOnIdle { Store.record(Event(2000L, "app.example", Result.REQUESTED, "double")) }
        ui.onNodeWithText("Demande envoyée · Double", substring = true).assertExists()
        ui.onNodeWithText("Android ne confirme pas", substring = true).assertExists()
        ui.runOnIdle { Store.save(Store.config.copy(history = false)) }
        ui.onNodeWithText("L’historique local est désactivé.").assertExists()
        ui.onNodeWithText("Voir l’historique").assertDoesNotExist()
        ui.onNodeWithText("Tester Double").performScrollTo().performClick()
        assertTrue(shadowOf(current.motor).isVibrating)
        assertTrue(Store.events.isEmpty())
    }

    @Test
    fun historyCombinesFiltersAndClearsAllWithoutDisablingRecording() {
        repeat(2) {
            ui.onNodeWithText("Continuer").performClick()
        }
        ui.onNodeWithText("Terminer").performClick()
        follow()
        ui.runOnIdle {
            Store.record(Event(1000L, "app.alpha", Result.SILENT, ""))
            Store.record(Event(2000L, "app.beta", Result.SILENT, "", update = false))
            Store.record(Event(3000L, "app.beta", Result.UPDATE, "", update = true))
        }
        ui.onNodeWithText("Diagnostic").performClick()
        follow()
        ui.onNodeWithText("Voir l’historique").performScrollTo().performClick()
        follow()
        capture("history")
        ui.onNodeWithText("Nouvelle notification · Mode silencieux", substring = true).assertExists()
        ui.onNodeWithText("Mise à jour ignorée", substring = true).assertExists()
        ui.onNodeWithText("Application · Toutes").performClick()
        ui.onNode(hasText("app.beta") and hasAnyAncestor(isPopup())).performClick()
        ui.onNodeWithText("app.alpha").assertDoesNotExist()
        ui.onNodeWithText("Résultat · Tous").performClick()
        ui.onNodeWithText("Mode silencieux").performClick()
        val explanation = ui.onNodeWithText("Désactive le mode silencieux et réessaie.")
        explanation.assertDoesNotExist()
        ui.onNodeWithText("app.beta").performClick()
        explanation.assertIsDisplayed()
        capture("history-expanded")
        ui.onNodeWithText("app.beta").performClick()
        explanation.assertDoesNotExist()
        ui.onNodeWithText("Android ne confirme pas", substring = true).assertDoesNotExist()
        ui.onNodeWithContentDescription("Effacer l’historique").performClick()
        ui.onNodeWithText("Annuler").performClick()
        assertEquals(3, Store.events.size)
        ui.onNodeWithContentDescription("Effacer l’historique").performClick()
        ui.onNode(hasText("Effacer l’historique") and hasClickAction() and
            hasAnyAncestor(isDialog())).performClick()
        ui.onNodeWithText("Aucun événement").assertExists()
        ui.onNodeWithContentDescription("Effacer l’historique").assertDoesNotExist()
        assertTrue(Store.events.isEmpty())
        assertTrue(Store.config.history)
    }

    @Test
    fun libraryAndEditorShowUsageDuplicatesCaptureAndPlayback() {
        repeat(2) {
            ui.onNodeWithText("Continuer").performClick()
        }
        ui.onNodeWithText("Terminer").performClick()
        follow()
        ui.runOnIdle {
            Store.save(Store.config.copy(custom = listOf(Pattern("a", "double", listOf(Pulse(1250))))))
        }
        ui.onNodeWithText("Bibliothèque de motifs").performClick()
        follow()
        ui.onNodeWithText("Mes motifs").assertIsDisplayed()
        ui.onNodeWithText("Motifs prédéfinis").assertIsDisplayed()
        ui.onAllNodesWithText("Nom en double").assertCountEquals(2)
        ui.onNodeWithText("Utilisé par · Par défaut").assertExists()
        ui.onNodeWithText("1,25 s").assertExists()
        capture("library")
        ui.onNodeWithText("double").performClick()
        follow()
        ui.onNodeWithText("Un autre motif porte déjà ce nom.").assertExists()
        ui.mainClock.autoAdvance = false
        try {
            ui.onNodeWithContentDescription("Tester le motif").performClick()
            ui.mainClock.advanceTimeBy(100)
            ui.onNodeWithText("Arrêter le test").performClick()
            ui.mainClock.advanceTimeBy(100)
            assertFalse(shadowOf(current.motor).isVibrating)
        } finally {
            ui.mainClock.autoAdvance = true
        }
        repeat(5) {
            ui.onNodeWithContentDescription("Ajouter une vibration").performScrollTo().performClick()
        }
        ui.onNodeWithContentDescription("Vibration 6 · 100 ms", substring = true).assertIsDisplayed()
        ui.onNodeWithText("Capturer un rythme").performScrollTo().performClick()
        ui.onNodeWithText("Tapote ici").performScrollTo().performClick()
        ui.onNodeWithText("Vibrations · 1 / 64", substring = true).assertExists()
        capture("capture")
        ui.onNodeWithContentDescription("Retour").performClick()
        returnToParent()
        ui.onNodeWithText("Brouillon disponible").assertIsDisplayed()
    }

    @Test
    fun groupSelectionWaitsForSave() {
        repeat(2) {
            ui.onNodeWithText("Continuer").performClick()
        }
        ui.onNodeWithText("Terminer").performClick()
        follow()
        ui.onNodeWithText("+ Créer un groupe").performClick()
        follow()
        ui.onNodeWithText("Nom du groupe").performTextInput("Équipe")
        ui.onNodeWithText("Gérer les applications", substring = true)
            .performScrollTo()
            .performClick()
        val picker = follow()
        ui.runOnIdle { Store.observedApps = setOf("app.example") }
        ui.waitUntil(5_000) { ui.onNodeWithText("app.example").isDisplayed() }
        ui.onNodeWithText("app.example").performClick()
        ui.onNodeWithContentDescription("Retour").performClick()
        val selection = shadowOf(current)
        returnToParent()
        shadowOf(current).receiveResult(picker, selection.resultCode, selection.resultIntent)
        ui.onNodeWithText("Gérer les applications · 1").assertExists()
        assertTrue(Store.config.assignments.isEmpty())
        ui.onNodeWithText("Motif · Double").performScrollTo().performClick()
        ui.onNodeWithText("+ Créer un motif").assertIsDisplayed().performClick()
        val editor = follow()
        ui.onNodeWithText("Nom du motif").performTextInput("Tempo")
        ui.onNodeWithText("Enregistrer le motif").performScrollTo().performClick()
        ui.waitForIdle()
        val result = shadowOf(current)
        returnToParent()
        shadowOf(current).receiveResult(editor, result.resultCode, result.resultIntent)
        ui.onNodeWithText("Motif · Tempo").performScrollTo().assertIsDisplayed()
        assertEquals(1, Store.config.groups.size)
        assertTrue(Store.config.assignments.isEmpty())
        ui.onNodeWithText("Enregistrer").performScrollTo().performClick()
        returnToParent()
        val group = Store.config.group("app.example")
        assertEquals("Équipe", group.title)
        assertEquals("Tempo", Store.config.pattern(group).title)
        ui.waitUntil(5_000) { ui.onNodeWithContentDescription("app.example").isDisplayed() }
        capture("group-icons")
    }

    @Test
    @Config(sdk = [35, 37], qualifiers = "fr-rFR-w320dp-h640dp-port-xhdpi")
    fun largeTextEditor() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
        repeat(2) {
            ui.onNodeWithText("Continuer").assertIsDisplayed().performClick()
        }
        ui.onNodeWithText("Terminer").assertIsDisplayed().performClick()
        follow()
        ui.onNodeWithText("Bibliothèque de motifs").assertIsDisplayed().performClick()
        follow()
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
    fun demoPostsDuringSetupWithoutCompletingIt() {
        shadowOf(current.application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        ui.runOnIdle { Store.connected = true }
        repeat(2) {
            ui.onNodeWithText("Continuer").assertIsDisplayed().performClick()
        }
        ui.onNodeWithText("Envoyer une notification de test").performScrollTo().performClick()
        val manager = current.getSystemService(android.app.NotificationManager::class.java)
        val notification = manager.activeNotifications.single { it.id == DEMO_ID }
        assertEquals(DEMO_CHANNEL, notification.notification.channelId)
        assertFalse(manager.getNotificationChannel(DEMO_CHANNEL).shouldVibrate())
        assertFalse(Store.ready)
        ui.runOnIdle { Store.demoResult = Result.REQUESTED }
        ui.onNodeWithText("Bzz a détecté", substring = true).assertExists()
        capture("demo")
    }

    @Test
    fun firstRun() {
        capture("guide")
        ui.onNodeWithText("Continuer").performClick()
        ui.runOnIdle { Store.connected = true }
        ui.onNodeWithText("Accès autorisé").assertIsDisplayed()
        ui.onNodeWithText("Gérer").assertHasClickAction()
        capture("access-light")
        ui.runOnIdle { Store.connected = false }
        ui.onNodeWithText("Ouvrir les réglages Android").assertExists()
        ui.onNodeWithText("Continuer").performClick()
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
        ui.onNodeWithText("${presets.size} motifs disponibles").assertIsDisplayed()
        capture("groups")
        ui.onNodeWithText("Bibliothèque de motifs").assertIsDisplayed().performClick()
        follow()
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
        ui.onNodeWithText("Tempo").performClick()
        follow()
        ui.onNodeWithText("Supprimer le motif").performScrollTo().assertIsDisplayed()
        capture("delete-pattern")
        ui.onNodeWithContentDescription("Retour").performClick()
        returnToParent()
        ui.onNodeWithContentDescription("Retour").performClick()
        returnToParent()
        ui.onNodeWithText("${presets.size + 1} motifs disponibles").assertExists()
        ui.onNodeWithText("+ Créer un groupe").performClick()
        follow()
        ui.onNodeWithText("Nom du groupe").performTextInput("Travail")
        ui.onNodeWithText("Motif · Double").performScrollTo().performClick()
        ui.onNodeWithText("Tempo").performScrollTo().performClick()
        ui.onNodeWithText("Enregistrer").performScrollTo().performClick()
        returnToParent()
        ui.onNodeWithText("Travail").assertExists()
        ui.onNodeWithText("Tempo").assertExists()
        ui.onNodeWithText("Travail").performClick()
        follow()
        ui.onNodeWithText("Supprimer le groupe").performScrollTo().assertIsDisplayed()
        capture("delete-group")
    }
}
