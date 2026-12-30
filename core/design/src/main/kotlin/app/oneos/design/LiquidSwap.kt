package app.oneos.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * Tauscht schwebendes Glas gegen anderes aus. Das alte zieht sich zusammen, das neue quillt aus derselben Stelle hervor.
 * [key] bestimmt, was als dasselbe gilt: Solange er gleich bleibt, ändert sich nur der Inhalt.
 */
@Composable
fun <T> LiquidSwap(
    state: T,
    key: (T) -> Any?,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.BottomCenter,
    content: @Composable (T) -> Unit,
) {
    val spring = motionSpec(Motion.liquid<Float>())
    val quick = motionSpec(Motion.quick<Float>())
    AnimatedContent(
        targetState = state,
        modifier = modifier,
        transitionSpec = {
            (scaleIn(spring, initialScale = 0.78f) + fadeIn(quick)) togetherWith (scaleOut(quick, targetScale = 0.86f) + fadeOut(quick)) using
                SizeTransform(clip = false) { _, _ -> androidx.compose.animation.core.snap() }
        },
        contentAlignment = alignment,
        contentKey = key,
        label = "swap",
    ) { content(it) }
}
