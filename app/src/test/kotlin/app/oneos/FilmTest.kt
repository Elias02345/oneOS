package app.oneos

import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import app.oneos.data.AppSettings
import app.oneos.data.BatchEntity
import app.oneos.data.BatchKind
import app.oneos.data.BatchProgress
import app.oneos.data.BatchState
import app.oneos.data.JobEntity
import app.oneos.data.JobState
import app.oneos.data.SceneryKind
import app.oneos.design.GlassStage
import app.oneos.design.OneOsTheme
import app.oneos.design.PageKind
import app.oneos.design.PageMotion
import app.oneos.device.WallpaperTones
import app.oneos.icons.Backdrop
import app.oneos.icons.LocalArtwork
import app.oneos.icons.detail.DetailActions
import app.oneos.icons.detail.DetailScreen
import app.oneos.icons.detail.DetailState
import app.oneos.icons.set.ScenerySheet
import app.oneos.icons.set.SetActions
import app.oneos.icons.set.SetScreen
import app.oneos.icons.set.SetState
import app.oneos.model.BuiltInStyle
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/** Hält Bewegungen in einzelnen Bildern fest. Geprüft wird, dass etwas aus dem berührten Element wächst und dorthin zurückkehrt. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "de-w360dp-h780dp-normal-long-notround-any-480dpi-keyshidden-nonav")
class FilmTest(private val dark: Boolean) {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val backdrop = Backdrop.of(WallpaperTones(0xFF4E7F8C.toInt(), 0xFFB9D3C4.toInt(), 0xFFE3A06B.toInt()))
    private val style = BuiltInStyle.ORIGINAL.create()

    @Before
    fun holdClock() {
        compose.mainClock.autoAdvance = false
    }

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            OneOsTheme(dark) { CompositionLocalProvider(LocalArtwork provides SampleApps.SampleArtwork, content = content) }
        }
        compose.mainClock.advanceTimeBy(1_500)
    }

    /** Nimmt an jeder Marke in [times] ein Bild auf, gemessen ab jetzt in Millisekunden. */
    private fun film(name: String, vararg times: Long) {
        var now = 0L
        times.forEach { time ->
            compose.mainClock.advanceTimeBy(time - now)
            now = time
            compose.onRoot().captureRoboImage(
                "src/test/screenshots/$name-${time.toString().padStart(4, '0')}-${if (dark) "dunkel" else "hell"}.png",
                roborazziOptions = RoborazziOptions(
                    recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.34),
                    compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.02f),
                ),
            )
        }
    }

    private fun set() = SetState(SampleApps.icons(20), style, null, AppSettings(), backdrop)

    @Test
    fun blattAusKnopf() {
        var open by mutableStateOf(false)
        show {
            GlassStage(
                content = { SetScreen(set(), SetActions(chooseScenery = { open = true })) },
                overlay = { ScenerySheet(open, SceneryKind.TONES, {}, {}, { open = false }) },
            )
        }
        compose.onNodeWithContentDescription("Hintergrund").performTouchInput {
            down(center)
            up()
        }
        film("80-blatt", 32, 64, 96, 128, 160, 200, 260, 700)
        compose.runOnUiThread { open = false }
        film("81-blatt-zurueck", 48, 96, 144, 192, 224, 256, 304, 700)
    }

    @Test
    fun seiteAusIcon() {
        var page by mutableStateOf<Int?>(null)
        val icons = SampleApps.icons(20)
        show {
            // Wie in der Navigation behalten verdeckte Seiten ihren Zustand.
            val pages = rememberSaveableStateHolder()
            AnimatedContent(page, transitionSpec = {
                // Wie in der Navigation liegt die Seite, die sich schließt, oben.
                (EnterTransition.None togetherWith ExitTransition.None).apply { targetContentZIndex = if (targetState == null) -1f else 1f }
            }, label = "nav") { index ->
                pages.SaveableStateProvider(index ?: "set") { PageMotion(if (index == null) PageKind.TAB else PageKind.MORPH, isCovered = { index == null }) {
                    if (index == null) {
                        SetScreen(set(), SetActions(openIcon = { page = icons.indexOf(it) }))
                    } else {
                        val state = DetailState(icons[index], emptyList(), emptyList(), style, backdrop, working = false, problem = null, busy = false, prompt = "")
                        DetailScreen(state, "", DetailActions(back = { page = null }))
                    }
                } }
            }
        }
        compose.onNodeWithText("Kalender").performTouchInput {
            down(center)
            up()
        }
        film("82-seite", 48, 128, 224, 352, 900)
        compose.runOnUiThread { page = null }
        film("83-seite-zurueck", 96, 208, 900)
    }

    /** Drei Icons in Arbeit, eins davon wird fertig: Es fließt, geht in die neue Fassung über und erstarrt. */
    @Test
    fun iconEntsteht() {
        val icons = SampleApps.icons(0)
        var done by mutableStateOf(false)
        fun batch() = BatchProgress(
            BatchEntity(1, BatchKind.SET, BatchState.RUNNING, null, "OPENAI", style.id, null, 0),
            icons.mapIndexed { index, icon ->
                val state = if (index == 5 && done) JobState.DONE else if (index in 4..6) JobState.RUNNING else JobState.PENDING
                JobEntity(1, icon.id, index, state)
            },
        )
        show {
            val shown = icons.mapIndexed { index, icon -> if (index == 5 && done) icon.copy(activeVersion = SampleApps.icons(20)[5].activeVersion) else icon }
            SetScreen(SetState(shown, style, batch(), AppSettings(), backdrop), SetActions())
        }
        compose.runOnUiThread { done = true }
        film("84-icon-entsteht", 0, 160, 320, 480, 1_400)
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "dunkel={0}")
        fun themes() = listOf(false, true)
    }
}
