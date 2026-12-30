package app.oneos

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import app.oneos.data.AppSettings
import app.oneos.data.BatchEntity
import app.oneos.data.BatchKind
import app.oneos.data.BatchProgress
import app.oneos.data.BatchState
import app.oneos.data.JobEntity
import app.oneos.data.JobState
import app.oneos.data.ReferenceEntity
import app.oneos.data.SceneryKind
import app.oneos.data.SignInState
import app.oneos.data.VersionEntity
import app.oneos.design.GlassStage
import app.oneos.design.Glyphs
import app.oneos.design.OneOsTheme
import app.oneos.design.Tab
import app.oneos.design.TabBar
import app.oneos.device.InstalledPackState
import app.oneos.device.ThemePark
import app.oneos.device.WallpaperTones
import app.oneos.generation.GenerationProblem
import app.oneos.generation.ProviderId
import app.oneos.icons.Backdrop
import app.oneos.icons.LocalArtwork
import app.oneos.icons.batch.SamplesActions
import app.oneos.icons.batch.SamplesScreen
import app.oneos.icons.batch.SamplesState
import app.oneos.icons.detail.DetailActions
import app.oneos.icons.detail.DetailScreen
import app.oneos.icons.detail.DetailState
import app.oneos.icons.pack.PackActions
import app.oneos.icons.pack.PackProblem
import app.oneos.icons.pack.PackScreen
import app.oneos.icons.pack.PackState
import app.oneos.icons.pack.PackStep
import app.oneos.icons.set.BatchPlan
import app.oneos.icons.set.BatchProgressSheet
import app.oneos.icons.set.BatchStartSheet
import app.oneos.icons.set.ProgressActions
import app.oneos.icons.set.ScenerySheet
import app.oneos.icons.set.SetActions
import app.oneos.icons.set.SetScreen
import app.oneos.icons.set.SetState
import app.oneos.icons.styles.EditorActions
import app.oneos.icons.styles.EditorState
import app.oneos.icons.styles.EditorTab
import app.oneos.icons.styles.StageLight
import app.oneos.icons.styles.StyleEditorScreen
import app.oneos.icons.styles.StylesScreen
import app.oneos.icons.styles.StylesState
import app.oneos.model.BuiltInStyle
import app.oneos.model.PromptTemplate
import app.oneos.model.PromptValues
import app.oneos.settings.ChatGptState
import app.oneos.settings.CheckState
import app.oneos.settings.ProviderActions
import app.oneos.settings.ProviderScreen
import app.oneos.settings.ProviderState
import app.oneos.settings.SettingsActions
import app.oneos.settings.SettingsScreen
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Zeichnet jede Ansicht in Hell und Dunkel in den Maßen eines Galaxy S. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "de-w360dp-h780dp-normal-long-notround-any-480dpi-keyshidden-nonav")
class ScreenshotTest(private val dark: Boolean) {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val tones = WallpaperTones(0xFF4E7F8C.toInt(), 0xFFB9D3C4.toInt(), 0xFFE3A06B.toInt())
    private val backdrop = Backdrop.of(tones)
    private val color = BuiltInStyle.ORIGINAL.create()
    private val openAi = AppSettings(provider = ProviderId.OPENAI, consented = setOf(ProviderId.OPENAI))

    private fun capture(name: String, language: String = "de", prepare: ComposeTestRule.() -> Unit = {}, content: @Composable () -> Unit) {
        if (language != "de") RuntimeEnvironment.setQualifiers("+$language")
        compose.setContent {
            OneOsTheme(dark) {
                CompositionLocalProvider(LocalArtwork provides SampleApps.SampleArtwork, content = content)
            }
        }
        if (compose.mainClock.autoAdvance) compose.waitForIdle() else compose.mainClock.advanceTimeBy(600)
        compose.prepare()
        if (compose.mainClock.autoAdvance) compose.waitForIdle()
        compose.onRoot().captureRoboImage(
            "src/test/screenshots/$name-${if (dark) "dunkel" else "hell"}.png",
            roborazziOptions = RoborazziOptions(
                recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5),
                compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f),
            ),
        )
    }

    @Composable
    private fun WithTabs(selected: Int, content: @Composable () -> Unit) = GlassStage(
        content = { content() },
        overlay = {
            TabBar(
                listOf(Tab("Set", Glyphs.Set), Tab("Stile", Glyphs.Styles), Tab("Einstellungen", Glyphs.Settings)),
                selected,
                {},
                Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
            )
        },
    )

    private fun batch(kind: BatchKind, state: BatchState, done: Int, failed: Int, total: Int, problem: GenerationProblem? = null, offset: Int = 0): BatchProgress {
        val icons = SampleApps.icons()
        return BatchProgress(
            BatchEntity(1, kind, state, problem?.name, "OPENAI", color.id, 5_000_000, 0),
            List(total) { index ->
                val icon = icons[(index + offset) % icons.size]
                when {
                    index < done -> JobEntity(1, icon.id, index, JobState.DONE, versionId = index + offset + 1L, costMicros = 53_000)
                    index < done + failed ->
                        JobEntity(1, icon.id, index, JobState.FAILED, GenerationProblem.CLIPPED_SYMBOL.name, costMicros = 53_000)
                    index < done + failed + 2 && state == BatchState.RUNNING -> JobEntity(1, icon.id, index, JobState.RUNNING)
                    else -> JobEntity(1, icon.id, index)
                }
            },
        )
    }

    private fun set(drawn: Int, batch: BatchProgress? = null) = SetState(SampleApps.icons(drawn), color, batch, openAi, backdrop)

    @Test
    fun willkommen() = capture("01-willkommen") {
        OnboardingScreen(onboarding(), provider(AppSettings()), ProviderActions(), {}, {}, {})
    }

    @Test
    fun willkommenAnbieter() = capture("02-willkommen-anbieter") {
        OnboardingScreen(onboarding(), provider(AppSettings(provider = ProviderId.TEST)), ProviderActions(), {}, {}, {}, initialStep = 1)
    }

    @Test
    fun willkommenStil() = capture("03-willkommen-stil") {
        OnboardingScreen(onboarding(), provider(openAi), ProviderActions(), {}, {}, {}, initialStep = 2)
    }

    private fun onboarding() = OnboardingState(
        SampleApps.icons(count = 16),
        BuiltInStyle.entries.map { it.create() },
        color,
        backdrop,
    )

    @Test
    fun probenStart() = capture("04-proben-start") {
        SamplesScreen(SamplesState(SampleApps.icons(count = 3), color, backdrop, null, ProviderId.OPENAI, 53_000), SamplesActions())
    }

    @Test
    fun probenLaufen() {
        compose.mainClock.autoAdvance = false
        capture("05-proben-laufen") {
            SamplesScreen(
                SamplesState(SampleApps.icons(count = 3), color, backdrop, batch(BatchKind.SAMPLE, BatchState.RUNNING, 1, 0, 3), ProviderId.OPENAI, 53_000),
                SamplesActions(),
            )
        }
    }

    @Test
    fun probenFertig() = capture("06-proben-fertig") {
        SamplesScreen(
            SamplesState(SampleApps.icons(count = 3), color, backdrop, batch(BatchKind.SAMPLE, BatchState.FINISHED, 3, 0, 3), ProviderId.OPENAI, 53_000),
            SamplesActions(),
        )
    }

    @Test
    fun probenFehler() = capture("07-proben-fehler") {
        val stopped = batch(BatchKind.SAMPLE, BatchState.STOPPED, 0, 0, 3, GenerationProblem.INVALID_KEY)
        SamplesScreen(SamplesState(SampleApps.icons(count = 3), color, backdrop, stopped, ProviderId.OPENAI, 53_000), SamplesActions())
    }

    @Test
    fun setLeer() = capture("10-set-ohne-apps") {
        WithTabs(0) { SetScreen(SetState(emptyList(), color, null, openAi, backdrop), SetActions()) }
    }

    @Test
    fun setLaden() = capture("11-set-laden") {
        WithTabs(0) { SetScreen(SetState(null, color, null, openAi, backdrop), SetActions()) }
    }

    @Test
    fun setStart() = capture("12-set-originale") { WithTabs(0) { SetScreen(set(0), SetActions()) } }

    @Test
    fun setFertig() = capture("13-set-fertig") { WithTabs(0) { SetScreen(set(20), SetActions()) } }

    @Test
    fun setVergleich() = capture("14-set-vergleich") { WithTabs(0) { SetScreen(set(20), SetActions(), initialSplit = 0.5f) } }

    @Test
    fun setBatch() = capture("15-set-batch") {
        WithTabs(0) { SetScreen(set(8, batch(BatchKind.SET, BatchState.RUNNING, 8, 0, 20)), SetActions()) }
    }

    @Test
    fun setOffline() = capture("15b-set-offline") {
        val waiting = batch(BatchKind.SET, BatchState.RUNNING, 8, 0, 20).copy(waitsForNetwork = true)
        WithTabs(0) { SetScreen(set(8, waiting), SetActions()) }
    }

    @Test
    fun setLimit() = capture("16-set-limit") {
        val stopped = batch(BatchKind.SET, BatchState.STOPPED, 9, 1, 20, GenerationProblem.COST_LIMIT)
        GlassStage(
            content = { WithTabs(0) { SetScreen(set(9, stopped), SetActions()) } },
            overlay = { BatchProgressSheet(true, stopped, SampleApps.icons(), ProgressActions()) },
        )
    }

    @Test
    fun setKosten() = capture("17-set-kosten") {
        GlassStage(
            content = { WithTabs(0) { SetScreen(set(3), SetActions()) } },
            overlay = { BatchStartSheet(BatchPlan(List(124) { "$it" }, 53_770, 5_000_000), openAi, {}, {}) },
        )
    }

    @Test
    fun setHintergrund() = capture("18-set-hintergrund") {
        GlassStage(
            content = { WithTabs(0) { SetScreen(set(12), SetActions()) } },
            overlay = { ScenerySheet(true, SceneryKind.TONES, {}, {}, {}) },
        )
    }

    /** Hell und Dunkel müssen auch lesbar bleiben, wenn das Hintergrundbild das Gegenteil ist. */
    @Test
    fun setFremdeHelligkeit() = capture("19-set-gegenteil") {
        val opposite = if (dark) {
            WallpaperTones(0xFFF4EDE2.toInt(), 0xFFFFFFFF.toInt(), 0xFFF2C9A0.toInt())
        } else {
            WallpaperTones(0xFF1B1D26.toInt(), 0xFF2C3350.toInt(), 0xFF6B83B8.toInt())
        }
        WithTabs(0) { SetScreen(set(8).copy(backdrop = Backdrop.of(opposite)), SetActions()) }
    }

    @Test
    fun detail() = capture("20-detail") { DetailScreen(detail(versions = 3), "", DetailActions()) }

    @Test
    fun detailFehler() = capture("21-detail-fehler") {
        DetailScreen(detail(versions = 0, problem = GenerationProblem.INVALID_KEY), "Behalte den kleinen Stern", DetailActions())
    }

    private fun detail(versions: Int, problem: GenerationProblem? = null): DetailState {
        val icon = SampleApps.icons()[2].copy(activeVersion = versions.toLong().takeIf { it > 0 })
        return DetailState(
            icon = icon,
            versions = List(versions) { index ->
                VersionEntity((versions - index).toLong(), icon.id, System.currentTimeMillis() - 7_200_000, "OPENAI", "", color.id, "", 53_000)
            },
            references = if (versions > 0) List(2) { ReferenceEntity(it + 1L, icon.id) } else emptyList(),
            style = color,
            backdrop = backdrop,
            working = false,
            problem = problem,
            busy = false,
            prompt = PromptTemplate.render(color.prompt, PromptValues(icon.label, "#2F6BD8", color.notes)),
        )
    }

    @Test
    fun stile() = capture("30-stile") {
        WithTabs(1) {
            StylesScreen(StylesState(BuiltInStyle.entries.map { it.create() }, color.id, SampleApps.icons(4, 4), backdrop), {}, {})
        }
    }

    @Test
    fun stilMaterial() = capture("31-stil-material") { StyleEditorScreen(editor(BuiltInStyle.SOFT), EditorActions()) }

    @Test
    fun stilRauchglas() = capture("33-stil-rauchglas") {
        StyleEditorScreen(editor(BuiltInStyle.SMOKE), EditorActions(), initialStage = StageLight.VIVID)
    }

    @Test
    fun stilSchichtglas() = capture("34-stil-schichtglas") { StyleEditorScreen(editor(BuiltInStyle.STACKED), EditorActions()) }

    @Test
    fun stileGlas() = capture("35-stile-glas") {
        WithTabs(1) {
            StylesScreen(StylesState(BuiltInStyle.entries.drop(5).map { it.create() }, color.id, SampleApps.icons(4, 4), backdrop), {}, {})
        }
    }

    /** Finger auf der Tab-Leiste: Der Tropfen ist eine klare Linse zwischen zwei Bereichen. */
    @Test
    fun leisteGezogen() = capture("36-leiste-gezogen", prepare = {
        onRoot().performTouchInput {
            down(Offset(width * 0.24f, height - 42.dp.toPx()))
            moveBy(Offset(30.dp.toPx(), 0f))
            moveBy(Offset(30.dp.toPx(), 0f))
        }
    }) { WithTabs(0) { SetScreen(set(20), SetActions()) } }

    /** Icons laufen unter der Leiste durch: Ihre Farben zerfließen am Rand, die Beschriftung bleibt lesbar. */
    @Test
    fun leisteUeberIcons() = capture("37-leiste-ueber-icons", prepare = {
        onRoot().performTouchInput { swipe(Offset(width / 2f, height * 0.7f), Offset(width / 2f, height * 0.7f - 44.dp.toPx()), 600) }
    }) {
        val many = remember { SampleApps.icons(20).let { icons -> icons + icons.map { it.copy(id = it.id + "2") } } }
        WithTabs(1) { SetScreen(set(20).copy(icons = many), SetActions()) }
    }

    /** Angefasst wird der Knopf zur klaren Linse über der Spur. */
    @Test
    fun knopfSchalter() = capture("38-schalter-gedrueckt", prepare = {
        onNodeWithContentDescription("Transparenz reduzieren").performTouchInput { down(center) }
    }) { WithTabs(2) { SettingsScreen(openAi, "1.0.0", SettingsActions()) } }

    @Test
    fun knopfRegler() = capture("39-regler-gedrueckt", prepare = {
        onNodeWithContentDescription("Glastönung").performTouchInput { down(Offset(width * 0.45f, centerY)) }
    }) { WithTabs(2) { SettingsScreen(openAi, "1.0.0", SettingsActions()) } }

    @Test
    fun stilPrompt() = capture("32-stil-prompt") {
        StyleEditorScreen(editor(BuiltInStyle.ORIGINAL), EditorActions(), initialTab = EditorTab.PROMPT)
    }

    private fun editor(style: BuiltInStyle) = EditorState(
        style.create(),
        isActive = style == BuiltInStyle.ORIGINAL,
        references = List(2) { ReferenceEntity(it + 1L, "") },
        icons = SampleApps.icons(20).let { listOf(it[0], it[1], it[2], it[7], it[4], it[5]) },
        backdrop = backdrop,
    )

    @Test
    fun packBereit() = capture("40-pack") { PackScreen(pack(PackStep.Idle), PackActions()) }

    @Test
    fun packBau() = capture("41-pack-bau") { PackScreen(pack(PackStep.Building(12, 20)), PackActions()) }

    @Test
    fun packAbgebrochen() = capture("42-pack-abgebrochen") {
        PackScreen(pack(PackStep.Failed(PackProblem.CANCELLED)), PackActions())
    }

    @Test
    fun packFremderSchluessel() = capture("43-pack-schluessel") {
        PackScreen(pack(PackStep.Idle, InstalledPackState.ForeignKey(1)), PackActions())
    }

    @Test
    fun packInstalliert() = capture("44-pack-installiert") { PackScreen(pack(PackStep.Installed, InstalledPackState.Updatable(1)), PackActions()) }

    private fun pack(step: PackStep, installed: InstalledPackState = InstalledPackState.NotInstalled) = PackState(
        icons = SampleApps.icons(20),
        total = 24,
        style = color,
        backdrop = backdrop,
        step = step,
        installed = installed,
        mayInstall = true,
        themePark = ThemePark.Availability.INSTALLED,
        exported = false,
    )

    @Test
    fun einstellungen() = capture("50-einstellungen") { WithTabs(2) { SettingsScreen(openAi, "1.0.0", SettingsActions()) } }

    @Test
    fun anbieterOpenAi() = capture("51-anbieter-openai") {
        ProviderScreen(provider(openAi.copy(consented = emptySet())), ProviderActions(), {}, {})
    }

    @Test
    fun anbieterBridge() = capture("52-anbieter-bridge") {
        ProviderScreen(
            ProviderState(
                AppSettings(provider = ProviderId.BRIDGE, consented = setOf(ProviderId.BRIDGE)),
                hasOpenAiKey = false,
                bridgeAddress = "https://192.168.178.20:8787",
                check = CheckState.Failed(GenerationProblem.BRIDGE_UNREACHABLE),
            ),
            ProviderActions(),
            {},
            {},
        )
    }

    private val chatGpt = AppSettings(provider = ProviderId.CODEX, consented = setOf(ProviderId.CODEX))

    @Test
    fun anbieterChatGpt() = capture("53-anbieter-chatgpt") { ProviderScreen(provider(chatGpt.copy(consented = emptySet())), ProviderActions(), {}, {}) }

    @Test
    fun anbieterChatGptCode() = capture("54-anbieter-chatgpt-code") {
        val waiting = SignInState.Waiting("https://auth.openai.com/codex/device", "K7QM-X42PD")
        ProviderScreen(provider(chatGpt).copy(chatGpt = ChatGptState(signIn = waiting)), ProviderActions(), {}, {})
    }

    @Test
    fun anbieterChatGptAngemeldet() = capture("55-anbieter-chatgpt-angemeldet") {
        val account = ChatGptState(signedIn = true, email = "du@example.com", plan = "plus")
        ProviderScreen(provider(chatGpt).copy(chatGpt = account, check = CheckState.Passed), ProviderActions(), {}, {})
    }

    @Test
    fun anbieterChatGptAbgelehnt() = capture("56-anbieter-chatgpt-abgelehnt") {
        val failed = SignInState.Failed(GenerationProblem.SIGN_IN_REQUIRED)
        ProviderScreen(provider(chatGpt).copy(chatGpt = ChatGptState(signIn = failed)), ProviderActions(), {}, {})
    }

    private fun provider(settings: AppSettings) = ProviderState(settings, hasOpenAiKey = false, bridgeAddress = null, check = CheckState.None)

    @Test
    fun englisch() = capture("60-englisch-set", "en") { WithTabs(0) { SetScreen(set(8), SetActions()) } }

    @Test
    fun englischPack() = capture("61-englisch-pack", "en") {
        PackScreen(pack(PackStep.Installed, InstalledPackState.Updatable(1)), PackActions())
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "dunkel={0}")
        fun themes() = listOf(false, true)
    }
}
