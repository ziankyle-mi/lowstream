package dev.lowstream.app.ui.theme

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.lowstream.app.model.ThemeAccent
import dev.lowstream.app.model.ThemeMode
import dev.lowstream.app.model.ThemePalette
import kotlinx.coroutines.launch

val LocalLowstreamColors = staticCompositionLocalOf { LightLowstreamColors }
val LocalReducedMotion = staticCompositionLocalOf { false }

/** Fast exponential ease-out: damped, decisive, zero overshoot. */
val LowEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

object LowstreamThemeTokens {
    val colors: LowstreamColors
        @Composable
        @ReadOnlyComposable
        get() = LocalLowstreamColors.current
}

/** Immediate flat ink-8% press state with a crisp inset focus rule and zero Material ripple. */
private class FlatPressIndication(private val color: Color, private val focusColor: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        object : Modifier.Node(), DrawModifierNode {
            private var isPressed = false
            private var focused = false

            override fun onAttach() {
                coroutineScope.launch {
                    interactionSource.interactions.collect { interaction ->
                        if (interaction is FocusInteraction.Focus || interaction is FocusInteraction.Unfocus) {
                            val next = interaction is FocusInteraction.Focus
                            if (next != focused) {
                                focused = next
                                invalidateDraw()
                            }
                        }
                        val next = when (interaction) {
                            is PressInteraction.Press -> true
                            is PressInteraction.Release, is PressInteraction.Cancel -> false
                            else -> isPressed
                        }
                        if (next != isPressed) {
                            isPressed = next
                            invalidateDraw()
                        }
                    }
                }
            }

            override fun ContentDrawScope.draw() {
                drawContent()
                if (isPressed) drawRect(color = color)
                if (focused) {
                    val inset = 2.dp.toPx()
                    drawRect(
                        focusColor,
                        topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                        size = androidx.compose.ui.geometry.Size(
                            (size.width - inset * 2).coerceAtLeast(0f),
                            (size.height - inset * 2).coerceAtLeast(0f),
                        ),
                        style = Stroke(2.dp.toPx()),
                    )
                }
            }
        }

    override fun equals(other: Any?): Boolean = other is FlatPressIndication && other.color == color && other.focusColor == focusColor
    override fun hashCode(): Int = color.hashCode() * 31 + focusColor.hashCode()
}

@Composable
fun LowstreamTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    themePalette: ThemePalette = ThemePalette.EDITORIAL,
    themeAccent: ThemeAccent = ThemeAccent.AUTO,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val target = resolveLowstreamColors(themePalette, themeAccent, dark)
    val palette = if (reducedMotion) {
        target
    } else {
        val spec = tween<Color>(180, easing = LowEase)
        LowstreamColors(
            surface = animateColorAsState(target.surface, spec, label = "thSurface").value,
            soft = animateColorAsState(target.soft, spec, label = "thSoft").value,
            ink = animateColorAsState(target.ink, spec, label = "thInk").value,
            muted = animateColorAsState(target.muted, spec, label = "thMuted").value,
            rule = animateColorAsState(target.rule, spec, label = "thRule").value,
            accent = animateColorAsState(target.accent, spec, label = "thAccent").value,
            isDark = target.isDark,
        )
    }
    val m3Colors = if (dark) {
        darkColorScheme(
            primary = palette.ink,
            onPrimary = palette.surface,
            background = palette.surface,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.soft,
            onSurfaceVariant = palette.muted,
            outline = palette.rule,
            outlineVariant = palette.rule,
        )
    } else {
        lightColorScheme(
            primary = palette.ink,
            onPrimary = palette.surface,
            background = palette.surface,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.soft,
            onSurfaceVariant = palette.muted,
            outline = palette.rule,
            outlineVariant = palette.rule,
        )
    }

    MaterialTheme(colorScheme = m3Colors, typography = LowstreamTypography) {
        CompositionLocalProvider(
            LocalLowstreamColors provides palette,
            LocalReducedMotion provides reducedMotion,
            LocalIndication provides FlatPressIndication(palette.pressed, palette.ink),
            content = content,
        )
    }
}
