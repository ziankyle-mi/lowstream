package dev.lowstream.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.lowstream.app.ui.components.HairlineRule
import dev.lowstream.app.ui.components.LowstreamToggle
import dev.lowstream.app.ui.components.SectionLabel
import dev.lowstream.app.ui.components.SegmentedControl
import dev.lowstream.app.ui.components.SettingRow
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackSettingsSheet(
    currentSpeed: Float,
    currentQuality: String,
    backgroundAudio: Boolean,
    sponsorBlockEnabled: Boolean,
    onDismiss: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectQuality: (String) -> Unit,
    onBackgroundAudioChange: (Boolean) -> Unit,
    onSponsorBlockChange: (Boolean) -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    val speeds = listOf(1.0f to "1.0×", 1.25f to "1.25×", 1.5f to "1.5×", 2.0f to "2.0×")
    val qualities = listOf("720p", "1080p", "Audio Only")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        contentColor = colors.ink,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Playback Settings",
                    color = colors.ink,
                    fontFamily = InterFontFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "Done",
                    color = colors.ink,
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                )
            }
            HairlineRule()

            SectionLabel("Playback Speed")
            val speedIdx = speeds.indexOfFirst { abs(it.first - currentSpeed) < 0.05f }.coerceAtLeast(0)
            SegmentedControl(
                options = speeds.map { it.second },
                selectedIndex = speedIdx,
                onSelect = { onSelectSpeed(speeds[it].first) },
            )

            SectionLabel("Video Quality")
            val qIdx = when {
                currentQuality.equals("Audio Only", true) -> 2
                currentQuality.contains("720") -> 0
                else -> 1
            }
            SegmentedControl(
                options = qualities,
                selectedIndex = qIdx,
                onSelect = { onSelectQuality(qualities[it]) },
            )

            Spacer(Modifier.height(8.dp))
            SettingRow(
                title = "Background Play",
                subtitle = "Keep audio playing with screen off",
                trailing = {
                    LowstreamToggle(
                        checked = backgroundAudio,
                        label = "Background Play",
                        onCheckedChange = onBackgroundAudioChange,
                    )
                },
            )
            SettingRow(
                title = "Skip Sponsors",
                subtitle = "Auto-skip sponsored segments",
                trailing = {
                    LowstreamToggle(
                        checked = sponsorBlockEnabled,
                        label = "Skip Sponsors",
                        onCheckedChange = onSponsorBlockChange,
                    )
                },
            )
        }
    }
}
