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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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
        val w = this.size.width
        val h = this.size.height
        val s = w / 24f
        val stroke = Stroke(width = 1.6f * s, cap = StrokeCap.Square, join = StrokeJoin.Miter)

        when (kind) {
            IconKind.HOME -> {
                val p = Path().apply {
                    moveTo(4f * s, 11f * s)
                    lineTo(12f * s, 4f * s)
                    lineTo(20f * s, 11f * s)
                    lineTo(20f * s, 20f * s)
                    lineTo(4f * s, 20f * s)
                    close()
                }
                if (filled) drawPath(p, color = tint)
                drawPath(p, color = tint, style = stroke)
            }
            IconKind.SEARCH -> {
                drawCircle(color = tint, radius = 6.5f * s, center = Offset(11f * s, 11f * s), style = stroke)
                drawLine(color = tint, start = Offset(16f * s, 16f * s), end = Offset(21f * s, 21f * s), strokeWidth = 1.6f * s, cap = StrokeCap.Square)
            }
            IconKind.BOOKMARK -> {
                val p = Path().apply {
                    moveTo(6f * s, 3f * s)
                    lineTo(18f * s, 3f * s)
                    lineTo(18f * s, 21f * s)
                    lineTo(12f * s, 16.5f * s)
                    lineTo(6f * s, 21f * s)
                    close()
                }
                if (filled) drawPath(p, color = tint)
                drawPath(p, color = tint, style = stroke)
            }
            IconKind.SETTINGS -> {
                drawCircle(color = tint, radius = 2.6f * s, center = Offset(12f * s, 12f * s), style = stroke)
                drawCircle(color = tint, radius = 6.4f * s, center = Offset(12f * s, 12f * s), style = stroke)
                for (i in 0 until 8) {
                    val angle = i * PI / 4.0
                    val r1 = 6.6f * s
                    val r2 = 9.4f * s
                    drawLine(
                        color = tint,
                        start = Offset(12f * s + (cos(angle) * r1).toFloat(), 12f * s + (sin(angle) * r1).toFloat()),
                        end = Offset(12f * s + (cos(angle) * r2).toFloat(), 12f * s + (sin(angle) * r2).toFloat()),
                        strokeWidth = 2.1f * s,
                        cap = StrokeCap.Butt,
                    )
                }
            }
            IconKind.BACK -> {
                drawLine(tint, Offset(19f * s, 12f * s), Offset(5f * s, 12f * s), strokeWidth = 1.6f * s, cap = StrokeCap.Square)
                val p = Path().apply {
                    moveTo(11f * s, 6f * s)
                    lineTo(5f * s, 12f * s)
                    lineTo(11f * s, 18f * s)
                }
                drawPath(p, color = tint, style = stroke)
            }
            IconKind.CHEVRON_DOWN -> {
                val p = Path().apply {
                    moveTo(6f * s, 9f * s)
                    lineTo(12f * s, 15f * s)
                    lineTo(18f * s, 9f * s)
                }
                drawPath(p, color = tint, style = stroke)
            }
            IconKind.CHEVRON_RIGHT -> {
                val p = Path().apply {
                    moveTo(9f * s, 6f * s)
                    lineTo(15f * s, 12f * s)
                    lineTo(9f * s, 18f * s)
                }
                drawPath(p, color = tint, style = stroke)
            }
            IconKind.PLAY -> {
                val p = Path().apply {
                    moveTo(7f * s, 5f * s)
                    lineTo(19f * s, 12f * s)
                    lineTo(7f * s, 19f * s)
                    close()
                }
                drawPath(p, color = tint)
            }
            IconKind.PAUSE -> {
                drawRect(color = tint, topLeft = Offset(7f * s, 5f * s), size = Size(3f * s, 14f * s))
                drawRect(color = tint, topLeft = Offset(14f * s, 5f * s), size = Size(3f * s, 14f * s))
            }
            IconKind.CLOSE -> {
                drawLine(tint, Offset(6f * s, 6f * s), Offset(18f * s, 18f * s), strokeWidth = 1.6f * s, cap = StrokeCap.Square)
                drawLine(tint, Offset(18f * s, 6f * s), Offset(6f * s, 18f * s), strokeWidth = 1.6f * s, cap = StrokeCap.Square)
            }
            IconKind.SKIP_PREV -> {
                val p1 = Path().apply {
                    moveTo(12f * s, 6f * s)
                    lineTo(4f * s, 12f * s)
                    lineTo(12f * s, 18f * s)
                    close()
                }
                val p2 = Path().apply {
                    moveTo(20f * s, 6f * s)
                    lineTo(12f * s, 12f * s)
                    lineTo(20f * s, 18f * s)
                    close()
                }
                drawPath(p1, color = tint)
                drawPath(p2, color = tint)
            }
            IconKind.SKIP_NEXT -> {
                val p1 = Path().apply {
                    moveTo(4f * s, 6f * s)
                    lineTo(12f * s, 12f * s)
                    lineTo(4f * s, 18f * s)
                    close()
                }
                val p2 = Path().apply {
                    moveTo(12f * s, 6f * s)
                    lineTo(20f * s, 12f * s)
                    lineTo(12f * s, 18f * s)
                    close()
                }
                drawPath(p1, color = tint)
                drawPath(p2, color = tint)
            }
            IconKind.REPLAY_10 -> {
                drawArc(
                    color = tint,
                    startAngle = -60f,
                    sweepAngle = 290f,
                    useCenter = false,
                    topLeft = Offset(4.5f * s, 4.5f * s),
                    size = Size(15f * s, 15f * s),
                    style = stroke,
                )
                val arrow = Path().apply {
                    moveTo(9f * s, 3f * s)
                    lineTo(5.5f * s, 5.5f * s)
                    lineTo(9.5f * s, 8f * s)
                }
                drawPath(arrow, color = tint, style = stroke)
            }
            IconKind.FORWARD_10 -> {
                drawArc(
                    color = tint,
                    startAngle = -110f,
                    sweepAngle = 290f,
                    useCenter = false,
                    topLeft = Offset(4.5f * s, 4.5f * s),
                    size = Size(15f * s, 15f * s),
                    style = stroke,
                )
                val arrow = Path().apply {
                    moveTo(15f * s, 3f * s)
                    lineTo(18.5f * s, 5.5f * s)
                    lineTo(14.5f * s, 8f * s)
                }
                drawPath(arrow, color = tint, style = stroke)
            }
            IconKind.QUEUE -> {
                drawLine(tint, Offset(4f * s, 6f * s), Offset(16f * s, 6f * s), strokeWidth = 1.6f * s, cap = StrokeCap.Square)
                drawLine(tint, Offset(4f * s, 11f * s), Offset(16f * s, 11f * s), strokeWidth = 1.6f * s, cap = StrokeCap.Square)
                drawLine(tint, Offset(4f * s, 16f * s), Offset(12f * s, 16f * s), strokeWidth = 1.6f * s, cap = StrokeCap.Square)
                val note = Path().apply {
                    moveTo(17f * s, 11f * s)
                    lineTo(20f * s, 13.5f * s)
                    lineTo(17f * s, 16f * s)
                }
                drawPath(note, color = tint, style = stroke)
            }
            IconKind.DRAG_HANDLE -> {
                drawLine(tint, Offset(5f * s, 9.5f * s), Offset(19f * s, 9.5f * s), strokeWidth = 1.6f * s, cap = StrokeCap.Square)
                drawLine(tint, Offset(5f * s, 14.5f * s), Offset(19f * s, 14.5f * s), strokeWidth = 1.6f * s, cap = StrokeCap.Square)
            }
            IconKind.FILTER -> {
                drawLine(tint, Offset(4f * s, 7f * s), Offset(20f * s, 7f * s), strokeWidth = 1.6f * s, cap = StrokeCap.Square)
                drawLine(tint, Offset(4f * s, 12f * s), Offset(20f * s, 12f * s), strokeWidth = 1.6f * s, cap = StrokeCap.Square)
                drawLine(tint, Offset(4f * s, 17f * s), Offset(20f * s, 17f * s), strokeWidth = 1.6f * s, cap = StrokeCap.Square)
                drawRect(color = tint, topLeft = Offset(8f * s, 5f * s), size = Size(2.5f * s, 4f * s))
                drawRect(color = tint, topLeft = Offset(14f * s, 10f * s), size = Size(2.5f * s, 4f * s))
                drawRect(color = tint, topLeft = Offset(9f * s, 15f * s), size = Size(2.5f * s, 4f * s))
            }
            IconKind.SUBS -> {
                drawRect(color = tint, topLeft = Offset(4f * s, 8f * s), size = Size(16f * s, 12f * s), style = stroke)
                drawLine(tint, Offset(6f * s, 4f * s), Offset(18f * s, 4f * s), strokeWidth = 1.6f * s, cap = StrokeCap.Square)
                val p = Path().apply {
                    moveTo(10f * s, 11.5f * s)
                    lineTo(15f * s, 14f * s)
                    lineTo(10f * s, 16.5f * s)
                    close()
                }
                drawPath(p, color = tint)
            }
            IconKind.FULLSCREEN -> {
                val p = Path().apply {
                    moveTo(4f * s, 9f * s); lineTo(4f * s, 4f * s); lineTo(9f * s, 4f * s)
                    moveTo(15f * s, 4f * s); lineTo(20f * s, 4f * s); lineTo(20f * s, 9f * s)
                    moveTo(20f * s, 15f * s); lineTo(20f * s, 20f * s); lineTo(15f * s, 20f * s)
                    moveTo(9f * s, 20f * s); lineTo(4f * s, 20f * s); lineTo(4f * s, 15f * s)
                }
                drawPath(p, color = tint, style = stroke)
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
    DRAG_HANDLE,
    FILTER,
    SUBS,
    FULLSCREEN,
}
