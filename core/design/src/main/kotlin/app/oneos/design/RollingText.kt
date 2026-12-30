package app.oneos.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset

/** Text, der bei jeder Änderung nach oben weiterrollt. [key] fasst zusammen, was als derselbe Text gilt, etwa bei Sekunden. */
@Composable
fun RollingText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Theme.type.body,
    color: Color = Color.Unspecified,
    maxLines: Int = 1,
    key: Any = text,
) {
    val move = motionSpec(Motion.settle<IntOffset>())
    val fade = motionSpec(Motion.quick<Float>())
    AnimatedContent(
        targetState = text to key,
        modifier = modifier,
        transitionSpec = {
            (slideInVertically(move) { it * 2 / 3 } + fadeIn(fade)) togetherWith (slideOutVertically(move) { -it * 2 / 3 } + fadeOut(fade)) using
                SizeTransform(clip = false)
        },
        contentAlignment = Alignment.CenterStart,
        contentKey = { it.second },
        label = "rolling",
    ) { (value, _) -> Text(value, style = style, color = color, maxLines = maxLines) }
}
