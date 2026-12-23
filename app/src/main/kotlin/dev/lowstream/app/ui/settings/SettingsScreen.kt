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
    onSelectQuality: (String) -> Unit,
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
            SectionLabel("Preferred quality")
            val qualities = (listOf("360p", "480p", "720p", "1080p", "1440p") + prefs.defaultQuality).distinct()
            SegmentedControl(qualities, qualities.indexOf(prefs.defaultQuality), { onSelectQuality(qualities[it]) })
            SettingRow(
                title = "Background audio",
                subtitle = "Keep playing with the screen off",
                trailing = {
                    LowstreamToggle(
                        checked = prefs.backgroundAudio,
                        label = "Background Audio",
                        onCheckedChange = onBackgroundAudioChange,
                    )
                },
            )
            SettingRow(
                title = "Skip segments",
                subtitle = "Sponsors, intros and outros via SponsorBlock",
                trailing = {
                    LowstreamToggle(
                        checked = prefs.sponsorBlockEnabled,
                        label = "Skip segments",
                        onCheckedChange = onSponsorBlockChange,
                    )
                },
            )

            SectionLabel("Appearance")
            SegmentedControl(
                options = listOf("System", "Light", "Dark"),
                selectedIndex = prefs.themeMode.ordinal,
                onSelect = { onThemeModeChange(ThemeMode.entries[it]) },
            )

            SectionLabel("Data")
            SettingRow(
                title = "Export subscriptions",
                subtitle = "Save an OPML file",
                onClick = onExportSubscriptions,
                trailing = {
                    LowIcon(IconKind.CHEVRON_RIGHT, contentDescription = null, size = 16.dp, tint = colors.muted)
                },
            )
            SettingRow(
                title = "Clear cache",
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
