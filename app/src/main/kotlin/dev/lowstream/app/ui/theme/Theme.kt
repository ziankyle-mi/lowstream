package dev.lowstream.app.ui.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import dev.lowstream.app.model.ThemeMode
import kotlinx.coroutines.launch

val LocalLowstreamColors = staticCompositionLocalOf { LightLowstreamColors }

object LowstreamThemeTokens {
    val colors: LowstreamColors
        @Composable
        @ReadOnlyComposable
        get() = LocalLowstreamColors.current
}

/** Flat ink-8% press state with zero Material ripple. */
private class FlatPressIndication(private val color: Color, private val focusColor: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        object : Modifier.Node(), DrawModifierNode {
            private var isPressed = false
            private var focused = false

            override fun onAttach() {
                coroutineScope.launch {
                    interactionSource.interactions.collect { interaction ->
                        if (interaction is FocusInteraction.Focus || interaction is FocusInteraction.Unfocus) {
                            focused = interaction is FocusInteraction.Focus
                            invalidateDraw()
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
                if (focused) drawRect(focusColor, style = Stroke(4f * density))
            }
        }

    override fun equals(other: Any?): Boolean = other is FlatPressIndication && other.color == color && other.focusColor == focusColor
    override fun hashCode(): Int = color.hashCode() * 31 + focusColor.hashCode()
}

@Composable
fun LowstreamTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val palette = if (dark) DarkLowstreamColors else LightLowstreamColors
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
            LocalIndication provides FlatPressIndication(palette.pressed, palette.ink),
            content = content,
        )
    }
}

@Composable
fun Modifier.surfaceBackground(): Modifier = background(LowstreamThemeTokens.colors.surface)
