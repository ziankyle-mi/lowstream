package dev.lowstream.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.LocalReducedMotion
import dev.lowstream.app.ui.theme.LowEase
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Quiet cold-start reveal built from the three Split Void masses:
 * left pillar rises, upper screen slab settles, coral floor sweeps left-to-right,
 * then the wordmark resolves and the overlay fades out completely.
 * Honors LocalReducedMotion and never replays on rotation.
 */
@Composable
fun LaunchSplash(
    isFeedReady: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LowstreamThemeTokens.colors
    val reducedMotion = LocalReducedMotion.current

    val pillar = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val screen = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val floor = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val word = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val overlayAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        if (reducedMotion) {
            delay(220L)
            onFinished()
            return@LaunchedEffect
        }
        launch { pillar.animateTo(1f, tween(280, easing = LowEase)) }
        launch {
            delay(90L)
            screen.animateTo(1f, tween(280, easing = LowEase))
        }
        launch {
            delay(180L)
            floor.animateTo(1f, tween(340, easing = LowEase))
        }
        launch {
            delay(240L)
            word.animateTo(1f, tween(260, easing = LowEase))
        }
        // Hold briefly so the sequence lands cleanly; wait up to 350ms extra if feed is still loading.
        delay(680L)
        if (!isFeedReady) {
            delay(320L)
        }
        overlayAlpha.animateTo(0f, tween(220, easing = LowEase))
        onFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha.value }
            .background(colors.surface)
            .pointerInput(Unit) { /* swallow taps while settling */ }
            .semantics { contentDescription = "lowstream" },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Exact Split Void proportions scaled to 56dp (left=14, gap=6, right=28, total=48 inside 56dp box)
            Row(
                modifier = Modifier.size(56.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                // Left monolith pillar ('l')
                Box(
                    modifier = Modifier
                        .width(16.33.dp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            alpha = pillar.value
                            translationY = (1f - pillar.value) * 10.dp.toPx()
                        }
                        .background(colors.ink),
                )
                // Right column: upper screen slab + lower accent floor bar
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(6.4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(32.5f)
                            .graphicsLayer {
                                alpha = screen.value
                                translationY = (1f - screen.value) * (-8.dp.toPx())
                            }
                            .background(colors.ink),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(10f)
                            .graphicsLayer {
                                scaleX = floor.value
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                            .background(colors.accent),
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = "lowstream",
                color = colors.ink,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                letterSpacing = (-0.03).em,
                modifier = Modifier.graphicsLayer {
                    alpha = word.value
                    translationY = (1f - word.value) * 5.dp.toPx()
                },
            )
        }
    }
}
