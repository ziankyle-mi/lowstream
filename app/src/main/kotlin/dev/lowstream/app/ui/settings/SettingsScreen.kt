package dev.lowstream.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.lowstream.app.model.AppPrefs
import dev.lowstream.app.model.Formatters
import dev.lowstream.app.model.ThemeMode
import dev.lowstream.app.ui.components.ChipRow
import dev.lowstream.app.ui.components.IconKind
import dev.lowstream.app.ui.components.LowIcon
import dev.lowstream.app.ui.components.SectionLabel
import dev.lowstream.app.ui.components.SettingRow
import dev.lowstream.app.ui.components.ToggleSettingRow
import dev.lowstream.app.ui.components.TopBar
import dev.lowstream.app.ui.theme.JetBrainsMonoFamily
import dev.lowstream.app.ui.theme.LowstreamThemeTokens

@Composable
fun SettingsScreen(
    prefs: AppPrefs,
    cacheBytes: Long,
    historyCount: Int,
    onBack: () -> Unit,
    onSelectQuality: (String) -> Unit,
    onBackgroundAudioChange: (Boolean) -> Unit,
    onSponsorBlockChange: (Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onImportSubscriptions: () -> Unit,
    onExportSubscriptions: () -> Unit,
    onClearHistory: () -> Unit,
    onClearCache: () -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    var confirmClearHistory by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(colors.surface)) {
        TopBar(title = "Settings", isSubScreen = true, showDivider = false, onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            SectionLabel("Preferred quality")
            val qualities = (listOf("360p", "480p", "720p", "1080p", "1440p") + prefs.defaultQuality).distinct()
            ChipRow(qualities, prefs.defaultQuality, onSelectQuality, showDivider = false)
            ToggleSettingRow(
                title = "Background audio",
                subtitle = "Keep playing with the screen off",
                checked = prefs.backgroundAudio,
                onCheckedChange = onBackgroundAudioChange,
            )
            ToggleSettingRow(
                title = "Skip segments",
                subtitle = "Sponsors, intros and outros via SponsorBlock",
                checked = prefs.sponsorBlockEnabled,
                onCheckedChange = onSponsorBlockChange,
            )

            SectionLabel("Appearance")
            ChipRow(
                items = listOf("System", "Light", "Dark"),
                selectedItem = listOf("System", "Light", "Dark")[prefs.themeMode.ordinal],
                onSelect = { label -> onThemeModeChange(ThemeMode.entries[listOf("System", "Light", "Dark").indexOf(label)]) },
                showDivider = false,
            )

            SectionLabel("Data")
            SettingRow(
                title = "Import subscriptions",
                subtitle = "Load an OPML file",
                onClick = onImportSubscriptions,
                trailing = {
                    LowIcon(IconKind.CHEVRON_RIGHT, contentDescription = null, size = 16.dp, tint = colors.muted)
                },
            )
            SettingRow(
                title = "Export subscriptions",
                subtitle = "Save an OPML file",
                onClick = onExportSubscriptions,
                trailing = {
                    LowIcon(IconKind.CHEVRON_RIGHT, contentDescription = null, size = 16.dp, tint = colors.muted)
                },
            )
            SettingRow(
                title = "Clear watch history",
                subtitle = "Resets local recommendations",
                onClick = if (historyCount > 0) ({ confirmClearHistory = true }) else null,
                trailing = {
                    Text(
                        text = "$historyCount ${if (historyCount == 1) "video" else "videos"}",
                        color = colors.muted,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 13.sp,
                    )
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

    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            containerColor = colors.surface,
            titleContentColor = colors.ink,
            textContentColor = colors.muted,
            title = { Text("Clear watch history?") },
            text = { Text("This clears your local watch history and resets your Top feed recommendations.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearHistory = false
                    onClearHistory()
                }) { Text("Clear", color = colors.ink) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearHistory = false }) { Text("Cancel", color = colors.muted) }
            },
        )
    }
}
