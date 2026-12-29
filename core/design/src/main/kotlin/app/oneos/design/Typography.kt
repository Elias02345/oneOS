package app.oneos.design

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

/** Eine Schrift, deren Breite mit der Größe wächst: Titel laufen breit, kleine Texte normal. */
@OptIn(ExperimentalTextApi::class)
private fun monaSans(weight: Int, width: Float) = FontFamily(
    Font(
        R.font.mona_sans,
        weight = FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
    ),
)

private fun style(size: Int, line: Int, weight: Int, width: Float, tracking: Float = 0f) = TextStyle(
    fontFamily = monaSans(weight, width),
    fontWeight = FontWeight(weight),
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

@Immutable
data class Typography(
    /** Titel eines Bereichs. */
    val display: TextStyle = style(32, 37, 720, 116f, -0.5f).copy(lineBreak = LineBreak.Heading),
    /** Titel einer Ansicht oder eines Sheets. */
    val title: TextStyle = style(22, 27, 680, 110f, -0.2f).copy(lineBreak = LineBreak.Heading),
    /** Überschrift einer Gruppe, Name eines Eintrags. */
    val headline: TextStyle = style(17, 22, 620, 102f),
    val body: TextStyle = style(16, 23, 430, 100f),
    val label: TextStyle = style(15, 20, 580, 101f),
    val caption: TextStyle = style(13, 18, 480, 100f),
    /** Beschriftung unter Icons und in der Leiste. */
    val micro: TextStyle = style(12, 15, 560, 98f, 0.1f),
)

@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Theme.type.body,
    color: Color = Color.Unspecified,
    align: TextAlign = TextAlign.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
) = Text(AnnotatedString(text), modifier, style, color, align, maxLines)

@Composable
fun Text(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    style: TextStyle = Theme.type.body,
    color: Color = Color.Unspecified,
    align: TextAlign = TextAlign.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
) {
    val fallback = LocalContentColor.current.takeOrElse { Theme.colors.ink }
    BasicText(
        text = text,
        modifier = modifier,
        style = style.merge(color = color.takeOrElse { fallback }, textAlign = align),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}
