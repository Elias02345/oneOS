package app.oneos.icons.pack

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.oneos.design.CapsuleShape
import app.oneos.design.Glyph
import app.oneos.design.Glyphs
import app.oneos.design.Scenery
import app.oneos.design.SceneryBackground
import app.oneos.design.Text
import app.oneos.design.Theme
import app.oneos.icons.IconImage
import app.oneos.icons.R
import app.oneos.icons.rememberStyled

/** Vier gezeichnete Schritte durch Theme Park. Farbig ist jeweils nur die Stelle, auf die man tippt. */
@Composable
internal fun GuideSteps(state: PackState) {
    val steps = listOf<Pair<Int, @Composable BoxScope.() -> Unit>>(
        R.string.guide_step_1 to { IconTabPicture() },
        R.string.guide_step_2 to { CreatePicture() },
        R.string.guide_step_3 to { ChoosePackPicture(state) },
        R.string.guide_step_4 to { ApplyPicture(state) },
    )
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        steps.forEachIndexed { index, (text, picture) ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Phone(picture)
                Row(Modifier.weight(1f), Arrangement.spacedBy(10.dp)) {
                    Text("${index + 1}", style = Theme.type.title, color = Theme.colors.accent)
                    Text(stringResource(text), modifier = Modifier.weight(1f).padding(top = 2.dp))
                }
            }
        }
    }
}

@Composable
private fun Phone(content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .size(104.dp, 128.dp)
            .clip(shape)
            .background(Theme.colors.surface)
            .border(1.5.dp, Theme.colors.hairline, shape)
            .clearAndSetSemantics {},
        content = content,
    )
}

@Composable
private fun Bar(width: Dp, color: Color = Theme.colors.well, height: Dp = 7.dp) =
    Box(Modifier.size(width, height).clip(CapsuleShape).background(color))

@Composable
private fun BoxScope.IconTabPicture() {
    val colors = Theme.colors
    Column(Modifier.padding(10.dp), Arrangement.spacedBy(8.dp)) {
        Bar(44.dp, colors.inkSoft.copy(alpha = 0.5f))
        repeat(2) { Box(Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(8.dp)).background(colors.well)) }
    }
    Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(10.dp), Arrangement.SpaceBetween) {
        repeat(3) { index ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val color = if (index == 2) colors.accent else colors.inkSoft.copy(alpha = 0.35f)
                Box(Modifier.size(16.dp).clip(RoundedCornerShape(5.dp)).background(color))
                Bar(18.dp, color, 4.dp)
            }
        }
    }
}

@Composable
private fun BoxScope.CreatePicture() {
    val colors = Theme.colors
    Column(Modifier.padding(10.dp), Arrangement.spacedBy(9.dp)) {
        Bar(34.dp, colors.inkSoft.copy(alpha = 0.5f))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(
                Modifier.size(38.dp, 62.dp).clip(RoundedCornerShape(9.dp)).background(colors.accent),
                Alignment.Center,
            ) { Glyph(Glyphs.Plus, color = colors.onAccent, size = 20.dp) }
            Box(Modifier.size(38.dp, 62.dp).clip(RoundedCornerShape(9.dp)).background(colors.well))
        }
    }
}

@Composable
private fun BoxScope.ChoosePackPicture(state: PackState) {
    val colors = Theme.colors
    Column(Modifier.padding(10.dp).fillMaxSize(), Arrangement.spacedBy(7.dp)) {
        Bar(40.dp, colors.inkSoft.copy(alpha = 0.5f))
        repeat(3) { index ->
            val chosen = index == 1
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (chosen) colors.accent.copy(alpha = 0.16f) else colors.well)
                    .padding(5.dp),
                Arrangement.spacedBy(6.dp),
                Alignment.CenterVertically,
            ) {
                val icon = state.icons.firstOrNull()
                if (chosen && icon != null) {
                    IconImage(rememberStyled(icon, state.style, state.backdrop.wallpaperColor, 64), Modifier.size(18.dp))
                } else {
                    Box(Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)).background(colors.inkSoft.copy(alpha = 0.3f)))
                }
                Bar(38.dp, if (chosen) colors.accent else colors.inkSoft.copy(alpha = 0.3f), 5.dp)
            }
        }
    }
}

@Composable
private fun BoxScope.ApplyPicture(state: PackState) {
    val colors = Theme.colors
    val scenery = if (state.backdrop.scenery is Scenery.Window) state.backdrop.fallback else state.backdrop.scenery
    SceneryBackground(scenery)
    Column(Modifier.align(Alignment.TopCenter).padding(top = 16.dp), Arrangement.spacedBy(8.dp)) {
        state.icons.take(6).chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { IconImage(rememberStyled(it, state.style, state.backdrop.wallpaperColor, 80), Modifier.size(22.dp)) }
            }
        }
    }
    Row(
        Modifier.align(Alignment.BottomCenter).padding(10.dp).width(72.dp).clip(CapsuleShape).background(colors.accent).padding(vertical = 6.dp),
        Arrangement.Center,
    ) { Glyph(Glyphs.Check, color = colors.onAccent, size = 14.dp) }
}
