@file:OptIn(ExperimentalSharedTransitionApi::class)

package app.oneos.icons

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import app.oneos.design.Motion
import app.oneos.design.reducedMotion

/** Verbindet dasselbe Icon in zwei Ansichten, damit es beim Wechsel wächst statt zu springen. */
class SharedElements(val transition: SharedTransitionScope, val visibility: AnimatedVisibilityScope)

val LocalSharedElements = staticCompositionLocalOf<SharedElements?> { null }

@Composable
fun Modifier.sharedIcon(iconId: String): Modifier {
    val shared = LocalSharedElements.current ?: return this
    if (reducedMotion) return this
    return with(shared.transition) {
        this@sharedIcon.sharedElement(
            sharedContentState = rememberSharedContentState("icon-$iconId"),
            animatedVisibilityScope = shared.visibility,
            boundsTransform = { _, _ -> Motion.settle() },
        )
    }
}
