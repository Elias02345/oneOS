package app.oneos.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

data class Tab(val label: String, val icon: ImageVector)

/** Schwebende Leiste für die Bereiche der App. Der Tropfen lässt sich von Bereich zu Bereich ziehen. */
@Composable
fun TabBar(tabs: List<Tab>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = Theme.colors
    val liquid = rememberLiquid()
    val surface = rememberLayerBackdrop()
    // Deckendes Glas lässt sich nicht aufnehmen, der Tropfen steht dann auf derselben Farbe.
    val solid = rememberCanvasBackdrop { drawRect(colors.glassSolid) }
    LiquidTrack(
        count = tabs.size,
        selected = selected,
        onSelect = onSelect,
        dropletShape = CapsuleShape,
        dropletColor = Color.White.copy(alpha = if (colors.isDark) 0.07f else 0.30f),
        role = Role.Tab,
        inset = 5.dp,
        modifier = modifier.height(64.dp).width(TAB_WIDTH * tabs.size + 10.dp).liquidTouch(liquid),
        base = if (LocalGlass.current.mode == GlassMode.SOLID) solid else surface,
        growX = 0.34f,
        growY = 0.44f,
        solidBody = true,
        track = { Box(Modifier.matchParentSize().glass(CapsuleShape, GlassWeight.BAR, liquid, export = surface)) },
    ) { index, active ->
        val color = if (active) colors.accent else colors.ink
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Glyph(tabs[index].icon, color = color, size = 23.dp)
            Text(tabs[index].label, style = Theme.type.micro, color = color, maxLines = 1)
        }
    }
}

private val TAB_WIDTH = 98.dp
