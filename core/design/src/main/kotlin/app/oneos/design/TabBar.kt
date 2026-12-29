package app.oneos.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

data class Tab(val label: String, val icon: ImageVector)

/** Schwebende Leiste für die Bereiche der App. Die Markierung dehnt sich auf dem Weg zum nächsten Bereich. */
@Composable
fun TabBar(tabs: List<Tab>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = Theme.colors
    val haptics = rememberHaptics()
    val position = remember { Animatable(selected.toFloat()) }
    val spec = motionSpec(Motion.settle<Float>())
    LaunchedEffect(selected) { position.animateTo(selected.toFloat(), spec) }
    BoxWithConstraints(modifier.height(64.dp).width(TAB_WIDTH * tabs.size + 10.dp).glass(CapsuleShape, GlassWeight.BAR).padding(5.dp)) {
        val cell = maxWidth / tabs.size
        Box(
            Modifier
                .offset { IntOffset((cell.toPx() * position.value).roundToInt(), 0) }
                .width(cell)
                .fillMaxHeight()
                .graphicsLayer {
                    val distance = abs(position.value - position.targetValue).coerceAtMost(1f)
                    scaleX = 1f + 0.14f * distance
                    scaleY = 1f - 0.08f * distance
                }
                .clip(CapsuleShape)
                .background(colors.ink.copy(alpha = if (colors.isDark) 0.13f else 0.08f)),
        )
        Row(Modifier.selectableGroup()) {
            tabs.forEachIndexed { index, tab ->
                val active = index == selected
                val color by animateColorAsState(if (active) colors.accent else colors.ink, label = "tab")
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(active, interactionSource = null, indication = null, role = Role.Tab) {
                            if (!active) haptics.select()
                            onSelect(index)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) {
                    Glyph(tab.icon, color = color, size = 23.dp)
                    Text(tab.label, style = Theme.type.micro, color = color, maxLines = 1)
                }
            }
        }
    }
}

private val TAB_WIDTH = 98.dp
