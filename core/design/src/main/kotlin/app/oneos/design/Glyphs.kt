package app.oneos.design

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Eigene Symbole der Oberfläche: 24er-Raster, runde Linien, 1,9 stark. */
object Glyphs {
    val Set = line("M5.5 4h3a1.5 1.5 0 0 1 1.5 1.5v3A1.5 1.5 0 0 1 8.5 10h-3A1.5 1.5 0 0 1 4 8.5v-3A1.5 1.5 0 0 1 5.5 4zM15.5 4h3A1.5 1.5 0 0 1 20 5.5v3a1.5 1.5 0 0 1-1.5 1.5h-3A1.5 1.5 0 0 1 14 8.5v-3A1.5 1.5 0 0 1 15.5 4zM5.5 14h3a1.5 1.5 0 0 1 1.5 1.5v3A1.5 1.5 0 0 1 8.5 20h-3A1.5 1.5 0 0 1 4 18.5v-3A1.5 1.5 0 0 1 5.5 14zM15.5 14h3a1.5 1.5 0 0 1 1.5 1.5v3a1.5 1.5 0 0 1-1.5 1.5h-3a1.5 1.5 0 0 1-1.5-1.5v-3a1.5 1.5 0 0 1 1.5-1.5z")
    val Styles = line("M12 3.5c3.4 3.8 6 7 6 10.3a6 6 0 0 1-12 0C6 10.5 8.6 7.3 12 3.5zM9.2 14.2a2.9 2.9 0 0 0 2.6 2.7")
    val Settings = line("M4 7.5h8M17.5 7.5H20M4 16.5h2.5M12 16.5h8M14.75 4.9a2.6 2.6 0 1 0 .01 0zM9.25 13.9a2.6 2.6 0 1 0 .01 0z")
    val Back = line("M14.5 5.5L8 12l6.5 6.5")
    val Forward = line("M9.5 5.5L16 12l-6.5 6.5")
    val Close = line("M6.5 6.5l11 11M17.5 6.5l-11 11")
    val Check = line("M5 12.8l4.6 4.5L19 7.5")
    val Plus = line("M12 5v14M5 12h14")
    val Play = solid("M8 5.6c0-1 1-1.6 1.9-1.1l9 5.5c.8.5.8 1.6 0 2.1l-9 5.6c-.9.5-1.9-.1-1.9-1.1z", dy = 0.9f)
    val Pause = line("M8.5 6v12M15.5 6v12", width = 3f)
    val Redraw = line("M19 12a7 7 0 1 1-2.2-5.1M19 4v4.4h-4.4")
    val Undo = line("M8.5 5L4.5 9l4 4M5 9h9a5 5 0 0 1 0 10h-3")
    val Export = line("M12 14.5V4M8 7.5L12 3.8l4 3.7M5 14v4a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-4")
    val Import = line("M12 4v10.5M8 11l4 3.8 4-3.8M5 14v4a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-4")
    val Trash = line("M5 7h14M9.5 7V5.2c0-.7.5-1.2 1.2-1.2h2.6c.7 0 1.2.5 1.2 1.2V7M7 7l.8 11.2c.1 1 .9 1.8 1.9 1.8h4.6c1 0 1.8-.8 1.9-1.8L17 7")
    val Copy = line("M10.5 8.5h7a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2h-7a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2zM5.8 15.5a1.8 1.8 0 0 1-1.3-1.8V6.5a2 2 0 0 1 2-2h7.2c.8 0 1.5.5 1.8 1.2")
    val Account = line("M12 4.6a3.7 3.7 0 1 0 .01 0zM5.2 19.4c.7-3.5 3.3-5.4 6.8-5.4s6.1 1.9 6.8 5.4")
    val Key = line("M8 8.2a4 4 0 1 0 .01 0zM11 14.8L19.5 6.3M16 9.8l2.6 2.6")
    val Server = line("M6 4.5h12A1.5 1.5 0 0 1 19.5 6v3.5A1.5 1.5 0 0 1 18 11H6a1.5 1.5 0 0 1-1.5-1.5V6A1.5 1.5 0 0 1 6 4.5zM6 13h12a1.5 1.5 0 0 1 1.5 1.5V18a1.5 1.5 0 0 1-1.5 1.5H6A1.5 1.5 0 0 1 4.5 18v-3.5A1.5 1.5 0 0 1 6 13zM8 7.8h.01M8 16.2h.01")
    val Phone = line("M8.5 3.5h7a2 2 0 0 1 2 2v13a2 2 0 0 1-2 2h-7a2 2 0 0 1-2-2v-13a2 2 0 0 1 2-2zM11 17.6h2")
    val Scan = line("M4.5 8.5v-2a2 2 0 0 1 2-2h2M15.5 4.5h2a2 2 0 0 1 2 2v2M19.5 15.5v2a2 2 0 0 1-2 2h-2M8.5 19.5h-2a2 2 0 0 1-2-2v-2M8 12h8")
    val Image = line("M6.5 4.5h11a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2h-11a2 2 0 0 1-2-2v-11a2 2 0 0 1 2-2zM5 16.5l4-4 3.2 3.2 2.3-2.3 4.8 4.6M9 8.4h.01")
    val Alert = line("M12 4.2l8.3 14.3H3.7zM12 10v3.8M12 16.3h.01")
    val Offline = line("M3.8 9.2a12 12 0 0 1 4-2.5M20.2 9.2a12 12 0 0 0-7.4-3.1M7 12.8a7.5 7.5 0 0 1 3-1.7M17 12.8a7.5 7.5 0 0 0-1.6-1.1M12 18h.01M4.5 4.5l15 15")
    val More = line("M6 12h.01M12 12h.01M18 12h.01", width = 3f)
    val Search = line("M10.8 4.5a6.3 6.3 0 1 0 .01 0zM15.5 15.5l4 4")
    val Compare = line("M12 4v16M8.5 8.5L5 12l3.5 3.5M15.5 8.5L19 12l-3.5 3.5")
    val Pack = line("M12 3.8l7.2 4v8.4l-7.2 4-7.2-4V7.8zM5 8l7 4 7-4M12 12v8")
    val Eye = line("M3.5 12c2-3.8 5-5.7 8.5-5.7s6.5 1.9 8.5 5.7c-2 3.8-5 5.7-8.5 5.7S5.5 15.8 3.5 12zM12 9.5a2.5 2.5 0 1 0 .01 0z")

    private fun line(data: String, width: Float = 1.9f) = vector {
        addPath(
            pathData = addPathNodes(data),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }

    private fun solid(data: String, dy: Float = 0f) = vector {
        addGroup(translationY = dy)
        addPath(pathData = addPathNodes(data), fill = SolidColor(Color.Black))
        clearGroup()
    }

    private fun vector(block: ImageVector.Builder.() -> Unit) =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .apply(block).build()
}

/** [label] ist nur nötig, wenn neben dem Symbol kein Text steht. */
@Composable
fun Glyph(
    image: ImageVector,
    modifier: Modifier = Modifier,
    label: String? = null,
    color: Color = Color.Unspecified,
    size: Dp = 24.dp,
) {
    val fallback = LocalContentColor.current.takeOrElse { Theme.colors.ink }
    Image(
        imageVector = image,
        contentDescription = label,
        modifier = modifier.size(size),
        colorFilter = ColorFilter.tint(color.takeOrElse { fallback }),
    )
}
