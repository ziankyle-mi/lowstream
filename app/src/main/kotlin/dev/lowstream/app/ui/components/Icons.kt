package dev.lowstream.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.lowstream.app.ui.theme.LowstreamThemeTokens

/**
 * Split Void geometric mark (07): two brutalist Swiss blocks forming a silent 'l'
 * and screen mass over a low accent floor bar. True transparent canvas.
 */
@Composable
fun LowstreamLogo(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = LowstreamThemeTokens.colors.ink,
    accent: Color = LowstreamThemeTokens.colors.accent,
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.width / 64f
        // Left monolith pillar ('l')
        drawRect(
            color = tint,
            topLeft = Offset(8f * s, 8f * s),
            size = Size(14f * s, 48f * s),
        )
        // Upper screen slab
        drawRect(
            color = tint,
            topLeft = Offset(28f * s, 8f * s),
            size = Size(28f * s, 32.5f * s),
        )
        // Lower accent floor bar ('stream')
        drawRect(
            color = accent,
            topLeft = Offset(28f * s, 46f * s),
            size = Size(28f * s, 10f * s),
        )
    }
}

/**
 * Architectural 24-unit hairline icons: one family, 1.5-unit stroke,
 * square caps and miter joins. True transparent canvas, no filled boxes.
 */
@Composable
fun LowIcon(
    kind: IconKind,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tint: Color = LowstreamThemeTokens.colors.ink,
    filled: Boolean = false,
) {
    val semMod = if (contentDescription != null) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else modifier

    Canvas(modifier = semMod.size(size)) {
        val s = this.size.width / 24f
        val stroke = Stroke(width = 1.5f * s, cap = StrokeCap.Square, join = StrokeJoin.Miter)

        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(tint, Offset(x1 * s, y1 * s), Offset(x2 * s, y2 * s), strokeWidth = 1.5f * s, cap = StrokeCap.Square)

        fun strokePath(build: Path.() -> Unit) =
            drawPath(Path().apply(build), color = tint, style = stroke)

        fun solidPath(build: Path.() -> Unit) =
            drawPath(Path().apply(build), color = tint)

        fun togglePath(build: Path.() -> Unit) {
            val p = Path().apply(build)
            if (filled) drawPath(p, color = tint)
            drawPath(p, color = tint, style = stroke)
        }

        when (kind) {
            IconKind.HOME -> {
                strokePath {
                    moveTo(3.5f * s, 10.5f * s)
                    lineTo(12f * s, 3.5f * s)
                    lineTo(20.5f * s, 10.5f * s)
                    lineTo(20.5f * s, 20.5f * s)
                    lineTo(3.5f * s, 20.5f * s)
                    close()
                }
                if (filled) {
                    drawRect(
                        tint,
                        topLeft = Offset(9.5f * s, 14f * s),
                        size = Size(5f * s, 6.5f * s),
                    )
                }
            }
            IconKind.SEARCH -> {
                drawCircle(tint, radius = 6.75f * s, center = Offset(10.75f * s, 10.75f * s), style = stroke)
                line(15.75f, 15.75f, 20.75f, 20.75f)
            }
            IconKind.BOOKMARK -> {
                togglePath {
                    moveTo(6f * s, 3.5f * s)
                    lineTo(18f * s, 3.5f * s)
                    lineTo(18f * s, 20.5f * s)
                    lineTo(12f * s, 16f * s)
                    lineTo(6f * s, 20.5f * s)
                    close()
                }
            }
            IconKind.SETTINGS -> {
                // Radix-style gear: octagonal body with four cardinal ticks
                strokePath {
                    moveTo(9.5f * s, 3.5f * s)
                    lineTo(14.5f * s, 3.5f * s)
                    lineTo(16f * s, 6.2f * s)
                    lineTo(18.8f * s, 7.7f * s)
                    lineTo(20.5f * s, 6.8f * s)
                    lineTo(20.5f * s, 17.2f * s)
                    lineTo(18.8f * s, 16.3f * s)
                    lineTo(16f * s, 17.8f * s)
                    lineTo(14.5f * s, 20.5f * s)
                    lineTo(9.5f * s, 20.5f * s)
                    lineTo(8f * s, 17.8f * s)
                    lineTo(5.2f * s, 16.3f * s)
                    lineTo(3.5f * s, 17.2f * s)
                    lineTo(3.5f * s, 6.8f * s)
                    lineTo(5.2f * s, 7.7f * s)
                    lineTo(8f * s, 6.2f * s)
                    close()
                }
                drawCircle(tint, radius = 3.5f * s, center = Offset(12f * s, 12f * s), style = stroke)
            }
            IconKind.BACK -> {
                line(20f, 12f, 4.5f, 12f)
                strokePath {
                    moveTo(11f * s, 5.5f * s)
                    lineTo(4.5f * s, 12f * s)
                    lineTo(11f * s, 18.5f * s)
                }
            }
            IconKind.CHEVRON_DOWN -> {
                strokePath {
                    moveTo(5.5f * s, 9f * s)
                    lineTo(12f * s, 15.5f * s)
                    lineTo(18.5f * s, 9f * s)
                }
            }
            IconKind.CHEVRON_RIGHT -> {
                strokePath {
                    moveTo(9f * s, 5.5f * s)
                    lineTo(15.5f * s, 12f * s)
                    lineTo(9f * s, 18.5f * s)
                }
            }
            IconKind.PLAY -> {
                solidPath {
                    moveTo(7.5f * s, 5f * s)
                    lineTo(19.5f * s, 12f * s)
                    lineTo(7.5f * s, 19f * s)
                    close()
                }
            }
            IconKind.PAUSE -> {
                drawRect(tint, topLeft = Offset(7f * s, 5f * s), size = Size(3.2f * s, 14f * s))
                drawRect(tint, topLeft = Offset(13.8f * s, 5f * s), size = Size(3.2f * s, 14f * s))
            }
            IconKind.CLOSE -> {
                line(5.5f, 5.5f, 18.5f, 18.5f)
                line(18.5f, 5.5f, 5.5f, 18.5f)
            }
            IconKind.SKIP_PREV -> {
                drawRect(tint, topLeft = Offset(5f * s, 5.5f * s), size = Size(1.8f * s, 13f * s))
                solidPath {
                    moveTo(19f * s, 5.5f * s)
                    lineTo(9f * s, 12f * s)
                    lineTo(19f * s, 18.5f * s)
                    close()
                }
            }
            IconKind.SKIP_NEXT -> {
                drawRect(tint, topLeft = Offset(17.2f * s, 5.5f * s), size = Size(1.8f * s, 13f * s))
                solidPath {
                    moveTo(5f * s, 5.5f * s)
                    lineTo(15f * s, 12f * s)
                    lineTo(5f * s, 18.5f * s)
                    close()
                }
            }
            IconKind.REPLAY_10 -> {
                drawArc(
                    tint, startAngle = 215f, sweepAngle = 290f, useCenter = false,
                    topLeft = Offset(4f * s, 4f * s), size = Size(16f * s, 16f * s), style = stroke,
                )
                strokePath {
                    moveTo(8.5f * s, 2.5f * s)
                    lineTo(4f * s, 4.5f * s)
                    lineTo(6f * s, 8.5f * s)
                }
            }
            IconKind.FORWARD_10 -> {
                drawArc(
                    tint, startAngle = -35f, sweepAngle = 290f, useCenter = false,
                    topLeft = Offset(4f * s, 4f * s), size = Size(16f * s, 16f * s), style = stroke,
                )
                strokePath {
                    moveTo(15.5f * s, 2.5f * s)
                    lineTo(20f * s, 4.5f * s)
                    lineTo(18f * s, 8.5f * s)
                }
            }
            IconKind.QUEUE -> {
                line(3.5f, 6f, 15f, 6f)
                line(3.5f, 11f, 15f, 11f)
                line(3.5f, 16f, 12f, 16f)
                solidPath {
                    moveTo(16.5f * s, 12f * s)
                    lineTo(21.5f * s, 15.5f * s)
                    lineTo(16.5f * s, 19f * s)
                    close()
                }
            }
            IconKind.MORE_VERT -> {
                val r = 1.25f * s
                drawRect(tint, topLeft = Offset(12f * s - r, 5.5f * s - r), size = Size(r * 2f, r * 2f))
                drawRect(tint, topLeft = Offset(12f * s - r, 12f * s - r), size = Size(r * 2f, r * 2f))
                drawRect(tint, topLeft = Offset(12f * s - r, 18.5f * s - r), size = Size(r * 2f, r * 2f))
            }
            IconKind.SUBS -> {
                strokePath {
                    moveTo(3f * s, 6.5f * s)
                    lineTo(21f * s, 6.5f * s)
                    lineTo(21f * s, 18.5f * s)
                    lineTo(3f * s, 18.5f * s)
                    close()
                }
                line(6.5f, 3f, 17.5f, 3f)
                solidPath {
                    moveTo(10f * s, 9.75f * s)
                    lineTo(15.25f * s, 12.5f * s)
                    lineTo(10f * s, 15.25f * s)
                    close()
                }
            }
            IconKind.FULLSCREEN -> {
                strokePath {
                    moveTo(4f * s, 9f * s); lineTo(4f * s, 4f * s); lineTo(9f * s, 4f * s)
                    moveTo(15f * s, 4f * s); lineTo(20f * s, 4f * s); lineTo(20f * s, 9f * s)
                    moveTo(20f * s, 15f * s); lineTo(20f * s, 20f * s); lineTo(15f * s, 20f * s)
                    moveTo(9f * s, 20f * s); lineTo(4f * s, 20f * s); lineTo(4f * s, 15f * s)
                }
            }
            IconKind.FULLSCREEN_EXIT -> {
                strokePath {
                    moveTo(9f * s, 4f * s); lineTo(9f * s, 9f * s); lineTo(4f * s, 9f * s)
                    moveTo(20f * s, 9f * s); lineTo(15f * s, 9f * s); lineTo(15f * s, 4f * s)
                    moveTo(15f * s, 20f * s); lineTo(15f * s, 15f * s); lineTo(20f * s, 15f * s)
                    moveTo(4f * s, 15f * s); lineTo(9f * s, 15f * s); lineTo(9f * s, 20f * s)
                }
            }
        }
    }
}

enum class IconKind {
    HOME,
    SEARCH,
    BOOKMARK,
    SETTINGS,
    BACK,
    CHEVRON_DOWN,
    CHEVRON_RIGHT,
    PLAY,
    PAUSE,
    CLOSE,
    SKIP_PREV,
    SKIP_NEXT,
    REPLAY_10,
    FORWARD_10,
    QUEUE,
    MORE_VERT,
    SUBS,
    FULLSCREEN,
    FULLSCREEN_EXIT,
}
