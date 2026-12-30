package app.oneos.design

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val SheetRadius = 34.dp

/** Zählt offene Sheets, damit schwebende Leisten einer äußeren Ebene ihnen Platz machen. */
@Stable
class SheetTracker {
    internal var count by mutableIntStateOf(0)
    val isOpen: Boolean get() = count > 0
}

val LocalSheetTracker = staticCompositionLocalOf { SheetTracker() }

/**
 * Schwebendes Sheet mit Glasgrund. Schließt durch Ziehen, Tippen daneben oder die Zurück-Geste.
 * Gehört in das Overlay einer [GlassStage], damit das Glas den Inhalt darunter bricht.
 */
@Composable
fun BoxScope.Sheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    var present by remember { mutableStateOf(visible) }
    val offset = remember { Animatable(1f) }
    var height by remember { mutableIntStateOf(1) }
    val scope = rememberCoroutineScope()
    val dismiss by rememberUpdatedState(onDismiss)
    val opening = motionSpec(Motion.liquid<Float>())
    val closing = motionSpec(Motion.quick<Float>())

    LaunchedEffect(visible) {
        if (visible) {
            present = true
            offset.animateTo(0f, opening)
        } else if (present) {
            offset.animateTo(1f, closing)
            present = false
        }
    }
    val tracker = LocalSheetTracker.current
    DisposableEffect(visible) {
        if (visible) tracker.count++
        onDispose { if (visible) tracker.count-- }
    }
    if (!present) return

    PredictiveBackHandler(enabled = visible) { progress ->
        try {
            progress.collect { offset.snapTo(it.progress * 0.22f) }
            dismiss()
        } catch (_: CancellationException) {
            scope.launch { offset.animateTo(0f, opening) }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = 0.34f * (1f - offset.value).coerceIn(0f, 1f)) }
            .clickable(interactionSource = null, indication = null, onClick = dismiss)
            .clearAndSetSemantics {},
    )
    val density = LocalDensity.current
    val window = LocalWindowInfo.current.containerSize
    val maxHeight = with(density) { (window.height * 0.86f).toDp() }
    val margin = with(density) { 32.dp.toPx() }
    Column(
        Modifier
            .align(Alignment.BottomCenter)
            .imePadding()
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .offset { IntOffset(0, ((height + margin) * offset.value).roundToInt().coerceAtLeast(-24)) }
            .onSizeChanged { height = it.height.coerceAtLeast(1) }
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .glass(
                RoundedCornerShape(SheetRadius),
                GlassWeight.SHEET,
                // Beim Öffnen und Wegziehen ist das Glas schmaler. Über den Anschlag gezogen dehnt es sich nach oben.
                layer = {
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    val away = offset.value.coerceIn(0f, 1f)
                    scaleX = 1f - 0.10f * away
                    scaleY = 1f - 0.04f * away + (-offset.value).coerceIn(0f, 0.2f) * 0.9f
                },
            )
            // Tippen auf freie Stellen darf das Sheet nicht schließen.
            .clickable(interactionSource = null, indication = null) {}
            .draggable(
                state = rememberDraggableState { delta ->
                    val resistance = if (offset.value <= 0f && delta < 0) 0.2f else 1f
                    scope.launch { offset.snapTo((offset.value + delta * resistance / height).coerceAtLeast(-0.04f)) }
                },
                orientation = Orientation.Vertical,
                onDragStopped = { velocity ->
                    if (offset.value > 0.32f || velocity > 1400f) dismiss() else offset.animateTo(0f, opening, velocity / height)
                },
            )
            .semantics { paneTitle = title },
    ) {
        Box(Modifier.fillMaxWidth().padding(top = 9.dp), Alignment.Center) {
            Box(Modifier.size(38.dp, 5.dp).clip(CapsuleShape).background(Theme.colors.ink.copy(alpha = 0.22f)))
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 22.dp),
        ) {
            Text(title, style = Theme.type.title)
            OnGlass { content() }
        }
    }
}
