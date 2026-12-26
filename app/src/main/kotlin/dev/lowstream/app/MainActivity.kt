package dev.lowstream.app

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import dev.lowstream.app.model.DeepLink
import dev.lowstream.app.model.DeepLinkParser
import dev.lowstream.app.playback.PlayerService
import dev.lowstream.app.ui.AppRoot
import dev.lowstream.app.ui.theme.LowstreamTheme

class MainActivity : ComponentActivity() {

    private var externalLink by mutableStateOf<DeepLink?>(null)
    private var openPlayer by mutableStateOf(false)
    private var inPip by mutableStateOf(false)

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* optional — downloads continue silently if denied */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)

        val container = (application as LowstreamApp).container

        setContent {
            val prefs by container.prefs.state.collectAsState()
            LowstreamTheme(
                themeMode = prefs.themeMode,
                themePalette = prefs.themePalette,
                themeAccent = prefs.themeAccent,
            ) {
                AppRoot(
                    container = container,
                    onRequestNotificationPermission = ::requestNotificationPermissionIfNeeded,
                    inPip = inPip,
                    openPlayer = openPlayer,
                    onPlayerOpened = { openPlayer = false },
                    externalLink = externalLink,
                    onExternalLinkConsumed = { externalLink = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(PlayerService.EXTRA_OPEN_PLAYER, false)) {
            openPlayer = true
        }
        val data = intent.dataString
        if (intent.action == Intent.ACTION_VIEW && !data.isNullOrBlank()) {
            DeepLinkParser.parse(data)?.let { externalLink = it }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val container = (application as LowstreamApp).container
        val st = container.playback.state.value
        if (st.isPlaying && !st.audioOnly && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            runCatching {
                enterPictureInPictureMode(
                    PictureInPictureParams.Builder()
                        .setAspectRatio(Rational(16, 9))
                        .build(),
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && !isInPictureInPictureMode) {
            val container = (application as LowstreamApp).container
            container.playback.onAppBackgrounded()
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
