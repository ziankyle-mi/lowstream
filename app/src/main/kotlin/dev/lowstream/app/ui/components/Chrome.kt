package dev.lowstream.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.lowstream.app.model.MainTab
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.JetBrainsMonoFamily
import dev.lowstream.app.ui.theme.LowstreamThemeTokens

@Composable
fun HairlineRule(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(LowstreamThemeTokens.colors.rule),
    )
}

@Composable
fun TopBar(
    title: String,
    isSubScreen: Boolean = false,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = LowstreamThemeTokens.colors
    Column(modifier = Modifier.fillMaxWidth().background(colors.surface)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (onBack != null) 8.dp else 22.dp,
                    end = 10.dp,
                    top = 6.dp,
                    bottom = 10.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clickable(role = Role.Button, onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    LowIcon(IconKind.BACK, contentDescription = "Back", size = 22.dp)
                }
                Spacer(Modifier.width(2.dp))
            }
            Text(
                text = title,
                color = colors.ink,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = if (isSubScreen) 21.sp else 24.sp,
                letterSpacing = (-0.02).em,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            actions()
        }
        HairlineRule()
    }
}

@Composable
fun TopBarIconButton(
    kind: IconKind,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LowIcon(kind = kind, contentDescription = contentDescription, size = 22.dp)
    }
}

@Composable
fun ChipRow(
    items: List<String>,
    selectedItem: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LowstreamThemeTokens.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { label ->
                val isSelected = label == selectedItem
                val bg by animateColorAsState(if (isSelected) colors.ink else colors.surface, tween(200), label = "chipBg")
                val fg by animateColorAsState(if (isSelected) colors.surface else colors.ink, tween(200), label = "chipFg")
                val border by animateColorAsState(if (isSelected) colors.ink else colors.rule, tween(200), label = "chipBd")

                Box(
                    modifier = Modifier
                        .sizeIn(minHeight = 48.dp)
                        .clickable(role = Role.Tab) { onSelect(label) }
                        .semantics {
                            selected = isSelected
                            stateDescription = if (isSelected) "Selected" else "Not selected"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = fg,
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(bg)
                            .border(1.dp, border, RoundedCornerShape(99.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        }
        HairlineRule()
    }
}

@Composable
fun BottomNav(
    selectedTab: MainTab,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LowstreamThemeTokens.colors
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface),
    ) {
        HairlineRule()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = maxOf(navInset, 12.dp)),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            MainTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val tint = if (isSelected) colors.ink else colors.muted
                val iconKind = when (tab) {
                    MainTab.FEED -> IconKind.HOME
                    MainTab.SEARCH -> IconKind.SEARCH
                    MainTab.SAVED -> IconKind.BOOKMARK
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minHeight = 48.dp)
                        .clickable(role = Role.Tab) { onSelect(tab) }
                        .semantics {
                            selected = isSelected
                            stateDescription = if (isSelected) "Selected" else "Not selected"
                        }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    LowIcon(
                        kind = iconKind,
                        contentDescription = null,
                        size = 22.dp,
                        tint = tint,
                        filled = isSelected && tab != MainTab.SEARCH,
                    )
                    Text(
                        text = tab.label,
                        color = tint,
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

@Composable
fun SectionLabel(
    text: String,
    uppercase: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Text(
        text = if (uppercase) text.uppercase() else text,
        color = LowstreamThemeTokens.colors.muted,
        fontFamily = if (uppercase) JetBrainsMonoFamily else InterFontFamily,
        fontSize = if (uppercase) 12.sp else 14.sp,
        letterSpacing = if (uppercase) 0.06.em else 0.em,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 8.dp),
    )
}

@Composable
fun NavRow(
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    showChevron: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .sizeIn(minHeight = 56.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 22.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.ink,
                    fontFamily = InterFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = colors.muted,
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                    )
                }
            }
            if (!trailingText.isNullOrBlank()) {
                Text(
                    text = trailingText,
                    color = colors.muted,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(end = if (showChevron) 8.dp else 0.dp),
                )
            }
            if (showChevron) {
                LowIcon(
                    kind = IconKind.CHEVRON_RIGHT,
                    contentDescription = null,
                    size = 16.dp,
                    tint = colors.muted,
                )
            }
        }
        HairlineRule(modifier = Modifier.padding(horizontal = 22.dp))
    }
}

@Composable
fun SettingRow(
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    val colors = LowstreamThemeTokens.colors
    val rowMod = if (onClick != null) {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    } else Modifier
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(rowMod)
                .sizeIn(minHeight = 56.dp)
                .padding(horizontal = 22.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.ink,
                    fontFamily = InterFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = colors.muted,
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                    )
                }
            }
            trailing()
        }
        HairlineRule(modifier = Modifier.padding(horizontal = 22.dp))
    }
}

@Composable
fun LowstreamToggle(
    checked: Boolean,
    label: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    val trackColor by animateColorAsState(if (checked) colors.ink else colors.rule, tween(200), label = "tgTrack")
    val knobColor by animateColorAsState(if (checked) colors.surface else colors.muted, tween(200), label = "tgKnob")
    val knobOffset by animateDpAsState(if (checked) 22.dp else 0.dp, tween(200), label = "tgKnobOff")

    Box(
        modifier = Modifier
            .sizeIn(minWidth = 52.dp, minHeight = 48.dp)
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .semantics {
                stateDescription = if (checked) "$label On" else "$label Off"
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(52.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(trackColor)
                .padding(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .offset(x = knobOffset)
                    .size(22.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(knobColor),
            )
        }
    }
}

@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LowstreamThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(4.dp))
            .border(1.dp, colors.ink, RoundedCornerShape(4.dp)),
    ) {
        options.forEachIndexed { idx, label ->
            val isSelected = idx == selectedIndex
            val bg by animateColorAsState(if (isSelected) colors.ink else colors.surface, tween(200), label = "segBg")
            val fg by animateColorAsState(if (isSelected) colors.surface else colors.ink, tween(200), label = "segFg")
            Row(
                modifier = Modifier
                    .weight(1f)
                    .sizeIn(minHeight = 48.dp)
                    .background(bg)
                    .clickable(role = Role.Tab) { onSelect(idx) }
                    .semantics {
                        selected = isSelected
                        stateDescription = if (isSelected) "Selected" else "Not selected"
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (idx > 0) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(24.dp)
                            .background(colors.rule),
                    )
                }
                Text(
                    text = label,
                    color = fg,
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
fun EmptyState(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = LowstreamThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            text = title,
            color = colors.ink,
            fontFamily = InterFontFamily,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            color = colors.muted,
            fontFamily = InterFontFamily,
            fontSize = 14.sp,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            Text(
                text = actionLabel,
                color = colors.surface,
                fontFamily = InterFontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.ink)
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
fun SkeletonRows(count: Int = 5) {
    val colors = LowstreamThemeTokens.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        repeat(count) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(150.dp)
                        .height(94.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.soft),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.fillMaxWidth(0.92f).height(14.dp).background(colors.soft))
                    Box(modifier = Modifier.fillMaxWidth(0.70f).height(14.dp).background(colors.soft))
                    Box(modifier = Modifier.fillMaxWidth(0.48f).height(11.dp).background(colors.soft))
                }
            }
            HairlineRule(modifier = Modifier.padding(horizontal = 22.dp))
        }
    }
}
