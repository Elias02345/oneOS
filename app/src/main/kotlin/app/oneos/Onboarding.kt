package app.oneos

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.oneos.data.AppGraph
import app.oneos.data.IconEntity
import app.oneos.data.SamplePicker
import app.oneos.design.GlassIconButton
import app.oneos.design.GlassStage
import app.oneos.design.GlassWeight
import app.oneos.design.Glyphs
import app.oneos.design.Motion
import app.oneos.design.PrimaryButton
import app.oneos.design.SceneryBackground
import app.oneos.design.Text
import app.oneos.design.Theme
import app.oneos.design.glass
import app.oneos.design.motionSpec
import app.oneos.design.reducedMotion
import app.oneos.design.rememberHaptics
import app.oneos.icons.Backdrop
import app.oneos.icons.IconPlaceholder
import app.oneos.icons.WipeIcon
import app.oneos.icons.backdrop
import app.oneos.icons.description
import app.oneos.icons.displayName
import app.oneos.icons.rememberOriginal
import app.oneos.icons.rememberStyled
import app.oneos.icons.styles.StyleBand
import app.oneos.model.IconStyle
import app.oneos.settings.ProviderActions
import app.oneos.settings.ProviderSetup
import app.oneos.settings.ProviderState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class OnboardingState(
    val icons: List<IconEntity>,
    val styles: List<IconStyle>,
    val activeStyle: IconStyle,
    val backdrop: Backdrop,
)

class OnboardingViewModel(private val graph: AppGraph) : ViewModel() {
    val state: StateFlow<OnboardingState?> = combine(
        graph.icons.installed,
        graph.styles.styles,
        graph.styles.active,
        graph.backdrop(),
    ) { icons, styles, active, backdrop ->
        val leading = SamplePicker.pick(icons)
        OnboardingState((leading + icons).distinct().take(16), styles, active, backdrop)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun prepare() = viewModelScope.launch {
        graph.styles.addMissingBuiltIns()
        graph.icons.sync()
    }

    fun selectStyle(style: IconStyle) {
        viewModelScope.launch { graph.styles.activate(style.id) }
    }

    fun finish(then: () -> Unit) = viewModelScope.launch {
        graph.settings.update { it.copy(onboarded = true) }
        then()
    }
}

/** Erster Start in drei Schritten: worum es geht, wer zeichnet, welcher Stil. Danach folgen die Proben. */
@Composable
fun OnboardingScreen(
    state: OnboardingState,
    provider: ProviderState,
    providerActions: ProviderActions,
    onConsent: () -> Unit,
    onSelectStyle: (IconStyle) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    initialStep: Int = 0,
) {
    var step by rememberSaveable { mutableIntStateOf(initialStep) }
    BackHandler(enabled = step > 0) { step-- }
    val slide = motionSpec(Motion.settle<IntOffset>())
    AnimatedContent(
        targetState = step,
        modifier = modifier.fillMaxSize().background(Theme.colors.ground),
        transitionSpec = {
            val direction = if (targetState > initialState) 1 else -1
            (slideInHorizontally(slide) { it / 3 * direction } + fadeIn()) togetherWith
                (slideOutHorizontally(slide) { -it / 3 * direction } + fadeOut())
        },
        label = "step",
    ) { current ->
        when (current) {
            0 -> Welcome(state) { step = 1 }
            1 -> StepPage(
                title = stringResource(R.string.welcome_provider),
                text = stringResource(R.string.welcome_provider_text),
                action = stringResource(if (provider.consented || provider.settings.provider == null) R.string.next else R.string.agree_and_continue),
                enabled = provider.ready,
                onAction = {
                    if (!provider.consented) onConsent()
                    step = 2
                },
                onBack = { step = 0 },
            ) { ProviderSetup(provider, providerActions) }
            else -> StepPage(
                title = stringResource(R.string.welcome_style),
                text = stringResource(R.string.welcome_style_text),
                action = stringResource(R.string.welcome_samples),
                enabled = state.icons.isNotEmpty(),
                onAction = onFinish,
                onBack = { step = 1 },
            ) { StyleChoice(state, onSelectStyle) }
        }
    }
}

@Composable
private fun Welcome(state: OnboardingState, onStart: () -> Unit) {
    var width by remember { mutableIntStateOf(0) }
    val split = remember { Animatable(1f) }
    val calm = reducedMotion
    val ready = state.icons.isNotEmpty()
    LaunchedEffect(ready, calm) {
        if (!ready) return@LaunchedEffect
        if (calm) {
            split.snapTo(0.5f)
            return@LaunchedEffect
        }
        delay(700)
        // Einmal neu, dann zur Hälfte zurück: So stehen Vorher und Nachher am Ende nebeneinander.
        split.animateTo(0f, tween(1500))
        delay(900)
        split.animateTo(0.5f, tween(1100))
    }
    GlassStage(
        modifier = Modifier.fillMaxSize().onSizeChanged { width = it.width },
        content = {
            SceneryBackground(state.backdrop.fallback)
            Column(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 24.dp).padding(top = 40.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                val cells: List<IconEntity?> = state.icons.ifEmpty { List(16) { null } }
                cells.chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        row.forEach { icon ->
                            val cell = Modifier.weight(1f).aspectRatio(1f)
                            if (icon == null) {
                                IconPlaceholder(cell)
                            } else {
                                WipeIcon(
                                    rememberOriginal(icon),
                                    rememberStyled(icon, state.activeStyle, state.backdrop.wallpaperColor, 224),
                                    { split.value * width },
                                    cell,
                                )
                            }
                        }
                        repeat(4 - row.size) { Box(Modifier.weight(1f)) }
                    }
                }
            }
        },
        overlay = {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(10.dp)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .glass(RoundedCornerShape(34.dp), GlassWeight.SHEET)
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.welcome_title), style = Theme.type.display, modifier = Modifier.semantics { heading() })
                Text(stringResource(R.string.welcome_text), color = Theme.colors.inkSoft)
                PrimaryButton(stringResource(R.string.welcome_start), onStart, Modifier.fillMaxWidth().padding(top = 12.dp))
            }
        },
    )
}

@Composable
private fun StepPage(
    title: String,
    text: String,
    action: String,
    enabled: Boolean,
    onAction: () -> Unit,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassStage(
        modifier = Modifier.fillMaxSize(),
        content = {
            Column(Modifier.fillMaxSize().background(Theme.colors.ground).imePadding()) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).statusBarsPadding()
                        .padding(horizontal = 20.dp).padding(top = 68.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(title, style = Theme.type.display, modifier = Modifier.semantics { heading() })
                        Text(text, color = Theme.colors.inkSoft)
                    }
                    content()
                }
                Box(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    PrimaryButton(action, onAction, Modifier.fillMaxWidth(), enabled = enabled)
                }
            }
        },
        overlay = {
            GlassIconButton(
                Glyphs.Back,
                stringResource(R.string.back),
                onBack,
                Modifier.statusBarsPadding().padding(start = 14.dp, top = 8.dp),
            )
        },
    )
}

@Composable
private fun StyleChoice(state: OnboardingState, onSelect: (IconStyle) -> Unit) {
    val colors = Theme.colors
    val haptics = rememberHaptics()
    val shape = RoundedCornerShape(28.dp)
    state.styles.forEach { style ->
        val active = style.id == state.activeStyle.id
        Column(
            Modifier.fillMaxWidth().selectable(active, interactionSource = null, indication = null, role = Role.RadioButton) {
                haptics.select()
                onSelect(style)
            },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StyleBand(
                style,
                state.icons,
                state.backdrop,
                Modifier.height(108.dp).clip(shape).then(if (active) Modifier.border(3.dp, colors.accent, shape) else Modifier),
            )
            Column(Modifier.padding(horizontal = 6.dp)) {
                Text(style.displayName, style = Theme.type.headline, color = if (active) colors.accent else colors.ink)
                Text(style.description, style = Theme.type.caption, color = colors.inkSoft)
            }
        }
    }
}
