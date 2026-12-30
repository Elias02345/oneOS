package app.oneos.icons.styles

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.oneos.data.IconEntity
import app.oneos.design.CapsuleShape
import app.oneos.design.GlassIconButton
import app.oneos.design.GlassStage
import app.oneos.design.Glyph
import app.oneos.design.Glyphs
import app.oneos.design.Notice
import app.oneos.design.NoticeTone
import app.oneos.design.Scenery
import app.oneos.design.SceneryBackground
import app.oneos.design.Text
import app.oneos.design.Theme
import app.oneos.design.liquidTouch
import app.oneos.design.originOf
import app.oneos.design.pageGround
import app.oneos.design.rememberLiquid
import app.oneos.design.yielding
import app.oneos.icons.Backdrop
import app.oneos.icons.IconImage
import app.oneos.icons.R
import app.oneos.icons.description
import app.oneos.icons.displayName
import app.oneos.icons.rememberStyled
import app.oneos.icons.set.TAB_BAR_SPACE
import app.oneos.model.IconStyle

@Composable
fun StylesScreen(
    state: StylesState,
    onOpen: (IconStyle) -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
    importFailed: Boolean = false,
) {
    GlassStage(
        modifier = modifier.fillMaxSize(),
        content = {
            LazyColumn(
                Modifier.fillMaxSize().pageGround(),
                contentPadding = PaddingValues(
                    start = 18.dp,
                    end = 18.dp,
                    top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 14.dp,
                    bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + TAB_BAR_SPACE + 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                item(key = "title") {
                    Column(Modifier.padding(end = 64.dp)) {
                        Text(stringResource(R.string.styles_title), style = Theme.type.display, modifier = Modifier.semantics { heading() })
                        Text(stringResource(R.string.styles_text), color = Theme.colors.inkSoft)
                    }
                }
                if (importFailed) {
                    item(key = "import-failed") {
                        Notice(
                            stringResource(R.string.style_import_failed),
                            stringResource(R.string.style_import_failed_text),
                            tone = NoticeTone.PROBLEM,
                            action = stringResource(R.string.style_import_other),
                            onAction = onImport,
                        )
                    }
                }
                items(state.styles, key = { it.id }) { style ->
                    StyleEntry(style, style.id == state.activeId, state.icons, state.backdrop, { onOpen(style) }, Modifier.animateItem())
                }
            }
        },
        overlay = {
            GlassIconButton(
                Glyphs.Import,
                stringResource(R.string.styles_import),
                onImport,
                Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 8.dp, end = 14.dp),
            )
        },
    )
}

@Composable
private fun StyleEntry(
    style: IconStyle,
    active: Boolean,
    icons: List<IconEntity>,
    backdrop: Backdrop,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Theme.colors
    val state = if (active) stringResource(R.string.style_active) else ""
    val liquid = rememberLiquid()
    Column(
        modifier
            .fillMaxWidth()
            .liquidTouch(liquid, marks = false)
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { stateDescription = state },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StyleBand(style, icons, backdrop, Modifier.height(116.dp).originOf(liquid, RoundedCornerShape(28.dp)).yielding(liquid).clip(RoundedCornerShape(28.dp)))
        Row(Modifier.padding(horizontal = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(style.displayName, style = Theme.type.headline, maxLines = 1)
                Text(style.description, style = Theme.type.caption, color = colors.inkSoft)
            }
            if (active) {
                Box(Modifier.size(26.dp).clip(CapsuleShape).background(colors.accent), Alignment.Center) {
                    Glyph(Glyphs.Check, color = colors.onAccent, size = 16.dp)
                }
            } else {
                Glyph(Glyphs.Forward, color = colors.inkSoft, size = 18.dp)
            }
        }
    }
}

/** Streifen mit eigenen Icons im jeweiligen Stil. */
@Composable
fun StyleBand(style: IconStyle, icons: List<IconEntity>, backdrop: Backdrop, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth()) {
        // Im Fenster-Modus läge hier sonst nur der Grund der Liste.
        val scenery = backdrop.scenery.takeIf { it !is Scenery.Window } ?: backdrop.fallback
        SceneryBackground(scenery)
        Row(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
            Alignment.CenterVertically,
        ) {
            icons.take(4).forEach { icon ->
                val image = rememberStyled(icon, style, backdrop.wallpaperColor, 208)
                IconImage(image, Modifier.weight(1f, fill = false).widthIn(max = 72.dp).aspectRatio(1f))
            }
        }
    }
}
