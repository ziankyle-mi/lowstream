package dev.lowstream.app.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role

/**
 * Flat ink press overlay plus a quiet 1.5% depress on the first frame.
 * GPU-only scale, 130ms damped release, interruptible on rapid taps.
 */
@Composable
fun Modifier.tactileClickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    scale: Float = 0.985f,
    onClick: () -> Unit,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val currentScale = animatedPressScale(source, enabled, scale)
    return this
        .graphicsLayer { scaleX = currentScale; scaleY = currentScale }
        .clickable(
            interactionSource = source,
            indication = LocalIndication.current,
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
            onClick = onClick,
        )
}

/** Paired with combinedClickable or toggleable when sharing an InteractionSource. */
@Composable
fun Modifier.pressScaleFor(
    source: InteractionSource,
    enabled: Boolean = true,
    scale: Float = 0.985f,
): Modifier {
    val currentScale = animatedPressScale(source, enabled, scale)
    return this.graphicsLayer { scaleX = currentScale; scaleY = currentScale }
}

@Composable
private fun animatedPressScale(
    source: InteractionSource,
    enabled: Boolean,
    scale: Float,
): Float {
    val pressed by source.collectIsPressedAsState()
    val reducedMotion = LocalReducedMotion.current
    val target = if (pressed && enabled) scale else 1f
    if (reducedMotion) return target
    return animateFloatAsState(target, tween(130, easing = LowEase), label = "pressScale").value
}
