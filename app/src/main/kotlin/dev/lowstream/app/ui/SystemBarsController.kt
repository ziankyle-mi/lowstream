package dev.lowstream.app.ui

import android.content.pm.ActivityInfo
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Coordinates immersive fullscreen, sensor-landscape orientation, and system bar icon polarity.
 */
@Composable
fun SystemBarsEffect(
    isFullscreen: Boolean,
    isDark: Boolean,
) {
    val activity = LocalActivity.current

    LaunchedEffect(isFullscreen) {
        val win = activity?.window ?: return@LaunchedEffect
        val insets = WindowCompat.getInsetsController(win, win.decorView)
        if (isFullscreen) {
            insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insets.hide(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            insets.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LaunchedEffect(isDark) {
        val win = activity?.window ?: return@LaunchedEffect
        val insets = WindowCompat.getInsetsController(win, win.decorView)
        insets.isAppearanceLightStatusBars = !isDark
        insets.isAppearanceLightNavigationBars = !isDark
    }

    DisposableEffect(activity) {
        onDispose {
            val win = activity?.window ?: return@onDispose
            val insets = WindowCompat.getInsetsController(win, win.decorView)
            insets.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
}
