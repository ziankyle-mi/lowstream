package dev.lowstream.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.lowstream.app.model.AppPrefs
import dev.lowstream.app.model.Formatters
import dev.lowstream.app.model.ThemeAccent
import dev.lowstream.app.model.ThemeMode
import dev.lowstream.app.model.ThemePalette
import dev.lowstream.app.ui.components.ChipRow
import dev.lowstream.app.ui.components.HairlineRule
import dev.lowstream.app.ui.components.SectionLabel
import dev.lowstream.app.ui.components.SettingRow
import dev.lowstream.app.ui.components.ToggleSettingRow
import dev.lowstream.app.ui.components.TopBar
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.JetBrainsMonoFamily
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import dev.lowstream.app.ui.theme.accentSwatchColor
import dev.lowstream.app.ui.theme.paletteColors
import dev.lowstream.app.ui.theme.tactileClickable

@Composable
fun SettingsScreen(
    prefs: AppPrefs,
    cacheBytes: Long,
    historyCount: Int,
    notInterestedCount: Int,
    onBack: () -> Unit,
    onSelectQuality: (String) -> Unit,
    onBackgroundAudioChange: (Boolean) -> Unit,
    onSponsorBlockChange: (Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onThemePaletteChange: (ThemePalette) -> Unit,
    onThemeAccentChange: (ThemeAccent) -> Unit,
    onClearHistory: () -> Unit,
    onClearNotInterested: () -> Unit,
    onClearCache: () -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    val resolvedDark = when (prefs.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    var confirmClearHistory by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(colors.surface)) {
        TopBar(title = "Settings", isSubScreen = true, showDivider = false, onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            SectionLabel("Preferred quality")
            val qualities = (listOf("Auto", "360p", "480p", "720p", "1080p", "1440p") + prefs.defaultQuality).distinct()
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

            // Quiet architectural live preview plate
            ThemePreviewPlate(
                paletteLabel = prefs.themePalette.label,
                modeLabel = prefs.themeMode.label,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )

            Spacer(Modifier.height(6.dp))
            ChipRow(
                items = ThemeMode.entries.map { it.label },
                selectedItem = prefs.themeMode.label,
                onSelect = { label ->
                    ThemeMode.entries.firstOrNull { it.label == label }?.let {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onThemeModeChange(it)
                    }
                },
                showDivider = false,
            )

            SubLabel("Palette")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ThemePalette.entries.forEach { pal ->
                    val preview = paletteColors(pal, resolvedDark)
                    val isSelected = pal == prefs.themePalette
                    PaletteSwatchTile(
                        label = pal.label,
                        surface = preview.surface,
                        soft = preview.soft,
                        ink = preview.ink,
                        rule = preview.rule,
                        accent = accentSwatchColor(prefs.themeAccent, preview),
                        selected = isSelected,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onThemePaletteChange(pal)
                        },
                    )
                }
            }

            SubLabel("Accent dot")
            val currentBase = paletteColors(prefs.themePalette, resolvedDark)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ThemeAccent.entries.forEach { acc ->
                    val swatch = accentSwatchColor(acc, currentBase)
                    val isSelected = acc == prefs.themeAccent
                    AccentSwatchDot(
                        label = acc.label,
                        color = swatch,
                        selected = isSelected,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onThemeAccentChange(acc)
                        },
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            HairlineRule(modifier = Modifier.padding(horizontal = 22.dp))

            SectionLabel("Data")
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
                title = "Reset hidden videos",
                subtitle = "Clears your Not interested list",
                onClick = if (notInterestedCount > 0) onClearNotInterested else null,
                trailing = {
                    Text(
                        text = "$notInterestedCount hidden",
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

@Composable
private fun SubLabel(text: String) {
    Text(
        text = text,
        color = LowstreamThemeTokens.colors.muted,
        fontFamily = JetBrainsMonoFamily,
        fontSize = 11.5.sp,
        modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 6.dp),
    )
}

@Composable
private fun ThemePreviewPlate(
    paletteLabel: String,
    modeLabel: String,
    modifier: Modifier = Modifier,
) {
    val colors = LowstreamThemeTokens.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.soft)
            .border(0.75.dp, colors.rule, RoundedCornerShape(10.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "lowstream",
                color = colors.ink,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                letterSpacing = (-0.03).em,
            )
            Text(
                text = "$paletteLabel · $modeLabel",
                color = colors.muted,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp,
            )
        }
        Spacer(Modifier.height(10.dp))
        HairlineRule(alpha = 0.6f)
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "walking shibuya at 5am",
                    color = colors.ink,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "38:10 · slow field",
                    color = colors.muted,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "home",
                    color = colors.ink,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(3.dp))
                Box(
                    Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                )
            }
        }
    }
}

@Composable
private fun PaletteSwatchTile(
    label: String,
    surface: Color,
    soft: Color,
    ink: Color,
    rule: Color,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val activeColors = LowstreamThemeTokens.colors
    Column(
        modifier = Modifier
            .width(96.dp)
            .semantics { this.selected = selected }
            .tactileClickable(role = Role.RadioButton, scale = 0.96f, onClick = onClick),
        horizontalAlignment = Alignment.Start,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(surface)
                .border(
                    width = if (selected) 1.5.dp else 0.75.dp,
                    color = if (selected) activeColors.ink else rule,
                    shape = RoundedCornerShape(8.dp),
                )
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(34.dp).height(6.dp).clip(RoundedCornerShape(2.dp)).background(ink))
                Box(Modifier.size(7.dp).clip(CircleShape).background(accent))
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.fillMaxWidth(0.75f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(soft))
                Box(Modifier.fillMaxWidth(0.50f).height(2.dp).background(rule))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = if (selected) activeColors.ink else activeColors.muted,
            fontFamily = InterFontFamily,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = 12.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun AccentSwatchDot(
    label: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    Column(
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 56.dp)
            .semantics { this.selected = selected }
            .tactileClickable(role = Role.RadioButton, scale = 0.94f, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .border(
                    width = if (selected) 1.5.dp else 0.75.dp,
                    color = if (selected) colors.ink else colors.rule,
                    shape = CircleShape,
                )
                .padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(color),
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            color = if (selected) colors.ink else colors.muted,
            fontFamily = InterFontFamily,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = 11.5.sp,
            maxLines = 1,
        )
    }
}
