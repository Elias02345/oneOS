package app.oneos.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Gruppe zusammengehöriger Zeilen auf ruhigem Grund. */
@Composable
fun Section(
    title: String?,
    modifier: Modifier = Modifier,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        if (title != null) {
            Text(
                title,
                style = Theme.type.headline,
                modifier = Modifier.padding(start = 6.dp, bottom = 10.dp).semantics { heading() },
            )
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Theme.colors.surface.copy(alpha = if (Theme.colors.isDark) 0.66f else 0.74f)),
            content = content,
        )
        if (footer != null) {
            Text(
                footer,
                style = Theme.type.caption,
                color = Theme.colors.inkSoft,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
fun Divider(inset: Boolean = true) {
    Box(Modifier.fillMaxWidth().padding(start = if (inset) 18.dp else 0.dp).height(1.dp).background(Theme.colors.hairline))
}

/** Zeile mit Titel, optionaler Erklärung und einem Element am Ende. */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    icon: ImageVector? = null,
    danger: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {
        if (onClick != null) Glyph(Glyphs.Forward, color = Theme.colors.inkSoft, size = 18.dp)
    },
) {
    val colors = Theme.colors
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.liquidPress(RoundedCornerShape(24.dp), growth = 0f).clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 60.dp)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Glyph(icon, color = if (danger) colors.danger else colors.accent, size = 22.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = Theme.type.label, color = if (danger) colors.danger else colors.ink)
            if (detail != null) Text(detail, style = Theme.type.caption, color = colors.inkSoft)
        }
        trailing()
    }
}

/** Auswahlzeile. Der gewählte Eintrag trägt einen Haken. */
@Composable
fun ChoiceRow(
    title: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    icon: ImageVector? = null,
) {
    val colors = Theme.colors
    Row(
        modifier
            .fillMaxWidth()
            .selectable(selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 64.dp)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Glyph(icon, color = if (selected) colors.accent else colors.inkSoft, size = 24.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = Theme.type.label)
            if (detail != null) Text(detail, style = Theme.type.caption, color = colors.inkSoft)
        }
        Box(
            Modifier.size(24.dp).clip(CapsuleShape).background(if (selected) colors.accent else colors.well),
            Alignment.Center,
        ) {
            if (selected) Glyph(Glyphs.Check, color = colors.onAccent, size = 16.dp)
        }
    }
}

enum class NoticeTone { INFO, WORKING, PROBLEM }

/** Meldung mit nächstem Schritt. */
@Composable
fun Notice(
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    tone: NoticeTone = NoticeTone.INFO,
    icon: ImageVector = Glyphs.Alert,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    val colors = Theme.colors
    val accent = when (tone) {
        NoticeTone.INFO -> colors.accent
        NoticeTone.WORKING -> colors.ember
        NoticeTone.PROBLEM -> colors.danger
    }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(accent.tintOn(colors.surface)).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (tone == NoticeTone.WORKING) WorkingDrop(color = accent, size = 22.dp) else Glyph(icon, color = accent, size = 22.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = Theme.type.label)
            Spacer(Modifier.height(2.dp))
            Text(text, style = Theme.type.caption, color = colors.inkSoft)
            if (action != null) {
                Text(
                    action,
                    style = Theme.type.label,
                    color = accent,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClick = onAction)
                        .heightIn(min = 40.dp)
                        .padding(vertical = 9.dp),
                )
            }
        }
    }
}

private fun Color.tintOn(ground: Color): Color = androidx.compose.ui.graphics.lerp(ground, this, 0.10f)
