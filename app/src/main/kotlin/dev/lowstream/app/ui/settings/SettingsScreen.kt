package dev.lowstream.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.lowstream.app.model.AppPrefs
import dev.lowstream.app.model.Formatters
import dev.lowstream.app.model.ThemeMode
import dev.lowstream.app.ui.components.IconKind
import dev.lowstream.app.ui.components.LowIcon
import dev.lowstream.app.ui.components.LowstreamToggle
import dev.lowstream.app.ui.components.SectionLabel
import dev.lowstream.app.ui.components.SegmentedControl
import dev.lowstream.app.ui.components.SettingRow
import dev.lowstream.app.ui.components.TopBar
import dev.lowstream.app.ui.theme.JetBrainsMonoFamily
import dev.lowstream.app.ui.theme.LowstreamThemeTokens

@Composable
fun SettingsScreen(
    prefs: AppPrefs,
    cacheBytes: Long,
    onBack: () -> Unit,
    onCycleQuality: () -> Unit,
    onBackgroundAudioChange: (Boolean) -> Unit,
    onSponsorBlockChange: (Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onExportSubscriptions: () -> Unit,
    onClearCache: () -> Unit,
) {
    val colors = LowstreamThemeTokens.colors

    Column(modifier = Modifier.fillMaxSize().background(colors.surface)) {
        TopBar(title = "Settings", isSubScreen = true, onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            SectionLabel("Playback")
            SettingRow(
                title = "Default Quality",
                onClick = onCycleQuality,
                trailing = {
                    Text(
                        text = prefs.defaultQuality,
                        color = colors.muted,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 13.sp,
                    )
                },
            )
            SettingRow(
                title = "Background Audio",
                subtitle = "Keep audio playing when screen is off",
                trailing = {
                    LowstreamToggle(
                        checked = prefs.backgroundAudio,
                        label = "Background Audio",
                        onCheckedChange = onBackgroundAudioChange,
                    )
                },
            )
            SettingRow(
                title = "SponsorBlock Auto-Skip",
                subtitle = "Skip sponsored segments",
                trailing = {
                    LowstreamToggle(
                        checked = prefs.sponsorBlockEnabled,
                        label = "SponsorBlock Auto-Skip",
                        onCheckedChange = onSponsorBlockChange,
                    )
                },
            )

            SectionLabel("Appearance")
            val themeOptions = listOf("Warm Archival Light", "Matte Dark Void")
            val selectedThemeIdx = when (prefs.themeMode) {
                ThemeMode.DARK -> 1
                ThemeMode.LIGHT, ThemeMode.SYSTEM -> 0
            }
            SegmentedControl(
                options = themeOptions,
                selectedIndex = selectedThemeIdx,
                onSelect = { idx ->
                    onThemeModeChange(if (idx == 1) ThemeMode.DARK else ThemeMode.LIGHT)
                },
            )

            SectionLabel("Privacy & Data")
            SettingRow(
                title = "No-Account Mode",
                subtitle = "Active · no ads, no account tracking",
            )
            SettingRow(
                title = "Export Local Subscriptions",
                subtitle = "Save as OPML file",
                onClick = onExportSubscriptions,
                trailing = {
                    LowIcon(IconKind.CHEVRON_RIGHT, contentDescription = null, size = 16.dp, tint = colors.muted)
                },
            )
            SettingRow(
                title = "Clear Cache",
                onClick = onClearCache,
                trailing = {
                    Text(
                        text = Formatters.bytes(cacheBytes),
                        color = colors.muted,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 13.sp,
                    )
                },
            )
            Spacer(Modifier.height(28.dp))
        }
    }
}
