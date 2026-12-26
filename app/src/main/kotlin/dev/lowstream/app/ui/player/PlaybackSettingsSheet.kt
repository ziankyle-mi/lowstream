package dev.lowstream.app.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.lowstream.app.model.AudioOption
import dev.lowstream.app.model.Formatters
import dev.lowstream.app.model.SubtitleOption
import dev.lowstream.app.ui.components.ChipRow
import dev.lowstream.app.ui.components.HairlineRule
import dev.lowstream.app.ui.components.ToggleSettingRow
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.JetBrainsMonoFamily
import dev.lowstream.app.ui.theme.LowEase
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import dev.lowstream.app.ui.theme.tactileClickable

enum class PlaybackTab { SPEED, QUALITY, AUDIO, CAPTIONS }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlaybackSettingsSheet(
    initialTab: PlaybackTab = PlaybackTab.SPEED,
    currentSpeed: Float,
    currentQuality: String,
    qualities: List<String>,
    audioTracks: List<AudioOption>,
    audioTrack: AudioOption?,
    onAudioTrack: (AudioOption) -> Unit,
    captions: List<SubtitleOption>,
    caption: SubtitleOption?,
    onCaption: (SubtitleOption?) -> Unit,
    backgroundAudio: Boolean,
    sponsorBlockEnabled: Boolean,
    onDismiss: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectQuality: (String) -> Unit,
    onBackgroundAudioChange: (Boolean) -> Unit,
    onSponsorBlockChange: (Boolean) -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    val speeds = listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f)
    val tabs = buildList {
        add(PlaybackTab.SPEED to "Speed")
        if (qualities.isNotEmpty()) add(PlaybackTab.QUALITY to "Quality")
        if (audioTracks.size > 1) add(PlaybackTab.AUDIO to "Audio")
        if (captions.isNotEmpty()) add(PlaybackTab.CAPTIONS to "Captions")
    }
    var tab by remember(initialTab, tabs) {
        mutableStateOf(if (tabs.any { it.first == initialTab }) initialTab else PlaybackTab.SPEED)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        contentColor = colors.ink,
        scrimColor = Color.Black.copy(alpha = 0.48f),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = {
            Box(
                Modifier.padding(vertical = 10.dp)
                    .sizeIn(minWidth = 36.dp, minHeight = 4.dp)
                    .background(colors.rule, RoundedCornerShape(99.dp)),
            )
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Playback",
                    modifier = Modifier.weight(1f),
                    color = colors.ink,
                    fontFamily = InterFontFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.03).em,
                )
                Text(
                    text = "Done",
                    color = colors.ink,
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .tactileClickable(onClick = onDismiss)
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                )
            }

            ChipRow(
                items = tabs.map { it.second },
                selectedItem = tabs.first { it.first == tab }.second,
                onSelect = { label -> tab = tabs.first { it.second == label }.first },
                showDivider = false,
            )

            AnimatedContent(
                targetState = tab,
                transitionSpec = { fadeIn(tween(150, easing = LowEase)) togetherWith fadeOut(tween(110)) },
                label = "playbackTab",
            ) { activeTab ->
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp)) {
                    when (activeTab) {
                        PlaybackTab.SPEED -> {
                            SectionHint("Playback speed")
                            val speedLabels = speeds.map { Formatters.speedLabel(it) }
                            OptionGrid(
                                options = speedLabels,
                                selected = Formatters.speedLabel(currentSpeed),
                                onSelect = { label -> onSelectSpeed(speeds.getOrNull(speedLabels.indexOf(label)) ?: 1.0f) },
                            )
                        }
                        PlaybackTab.QUALITY -> {
                            SectionHint("Resolution")
                            OptionGrid(qualities, currentQuality, onSelectQuality)
                        }
                        PlaybackTab.AUDIO -> {
                            SectionHint("Audio track")
                            val labels = audioTracks.map { it.displayLabel }
                            OptionGrid(
                                options = labels,
                                selected = audioTrack?.displayLabel.orEmpty(),
                                onSelect = { label -> audioTracks.getOrNull(labels.indexOf(label))?.let(onAudioTrack) },
                            )
                        }
                        PlaybackTab.CAPTIONS -> {
                            SectionHint("Captions")
                            val labels = captions.map { it.label.ifBlank { it.languageCode } }
                            OptionGrid(
                                options = listOf("Off") + labels,
                                selected = labels.getOrNull(captions.indexOf(caption)) ?: "Off",
                                onSelect = { label -> onCaption(captions.getOrNull(labels.indexOf(label))) },
                            )
                        }
                    }
                }
            }

            HairlineRule()
            Spacer(Modifier.height(4.dp))
            ToggleSettingRow(
                title = "Background audio",
                subtitle = "Keep audio playing with screen off",
                checked = backgroundAudio,
                onCheckedChange = onBackgroundAudioChange,
            )
            ToggleSettingRow(
                title = "Skip segments",
                subtitle = "Sponsors, intros and outros via SponsorBlock",
                checked = sponsorBlockEnabled,
                onCheckedChange = onSponsorBlockChange,
            )
        }
    }
}

@Composable
private fun SectionHint(text: String) {
    Text(
        text = text,
        color = LowstreamThemeTokens.colors.muted,
        fontFamily = JetBrainsMonoFamily,
        fontSize = 12.sp,
        letterSpacing = 0.em,
        modifier = Modifier.padding(bottom = 14.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptionGrid(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { label ->
            val isSelected = label == selected
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .semantics { this.selected = isSelected }
                    .tactileClickable(role = Role.RadioButton, scale = 0.97f, onClick = { onSelect(label) }),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = label,
                    color = if (isSelected) colors.ink else colors.muted,
                    fontFamily = InterFontFamily,
                    fontSize = 15.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    modifier = Modifier.drawBehind {
                        if (isSelected) {
                            val y = size.height + 4.dp.toPx()
                            drawLine(colors.ink, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx())
                        }
                    },
                )
            }
        }
    }
}
