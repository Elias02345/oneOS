package app.oneos.design

import android.animation.ValueAnimator
import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.animation.core.Animatable
import kotlinx.coroutines.launch

/** Federn mit kurzer Antwort. Alle lassen sich mitten in der Bewegung umlenken. */
object Motion {
    fun <T> quick(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.86f, stiffness = 900f)

    fun <T> settle(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.80f, stiffness = 380f)

    fun <T> gentle(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.92f, stiffness = Spring.StiffnessLow)

    fun <T> bouncy(): AnimationSpec<T> = spring(dampingRatio = 0.62f, stiffness = 420f)

    /** Glas schwingt nach dem Loslassen einmal sichtbar nach und steht dann. */
    fun <T> liquid(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.58f, stiffness = 300f)

    /** Anschwellen unter dem Finger: sofort da, mit einem Hauch Überschwung. */
    fun <T> swell(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.70f, stiffness = 700f)

    /** Hinter dem Finger her, gerade träge genug für eine sichtbare Dehnung. */
    fun <T> follow(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.90f, stiffness = 1_300f)
}

internal val LocalReducedMotion = staticCompositionLocalOf { false }

/** Wahr, wenn das System Animationen abgeschaltet hat. */
val reducedMotion: Boolean
    @Composable get() = LocalReducedMotion.current

@Composable
fun <T> motionSpec(spec: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> = if (reducedMotion) snap() else spec

@Composable
internal fun rememberReducedMotion(): Boolean = remember { !ValueAnimator.areAnimatorsEnabled() }

/** Kleine, benannte Auswahl an haptischen Signalen. */
class Haptics internal constructor(
    private val feedback: androidx.compose.ui.hapticfeedback.HapticFeedback,
    private val vibrator: Vibrator?,
) {
    fun tick() = feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)

    fun select() = feedback.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)

    fun confirm() = feedback.performHapticFeedback(HapticFeedbackType.Confirm)

    fun reject() = feedback.performHapticFeedback(HapticFeedbackType.Reject)

    /** Leises Aufsetzen, wenn im Batch ein Icon fertig wird. */
    fun land() {
        val effect = VibrationEffect.Composition.PRIMITIVE_LOW_TICK
        if (vibrator?.areAllPrimitivesSupported(effect) == true) {
            vibrator.vibrate(VibrationEffect.startComposition().addPrimitive(effect, 0.5f).compose())
        } else {
            select()
        }
    }
}

@Composable
fun rememberHaptics(): Haptics {
    val feedback = LocalHapticFeedback.current
    val context = LocalContext.current
    return remember(feedback, context) { Haptics(feedback, context.vibrator()) }
}

private fun Context.vibrator(): Vibrator? = getSystemService(Vibrator::class.java)?.takeIf { it.hasVibrator() }

/** Gedrückte Flächen dunkeln kurz ab, ohne die Wellen von Material. */
internal object PressIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressNode(interactionSource)

    override fun equals(other: Any?) = other === this

    override fun hashCode() = 1

    private class PressNode(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
        private val amount = Animatable(0f)

        override fun onAttach() {
            coroutineScope.launch {
                source.interactions.collect { interaction ->
                    val target = if (interaction is PressInteraction.Press) 1f else 0f
                    launch { amount.animateTo(target, Motion.quick()) { invalidateDraw() } }
                }
            }
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            if (amount.value > 0.01f) drawRect(Color.Black, alpha = 0.07f * amount.value)
        }
    }
}
