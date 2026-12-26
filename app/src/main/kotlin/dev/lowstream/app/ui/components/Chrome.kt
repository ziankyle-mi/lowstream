package dev.lowstream.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.lowstream.app.model.MainTab
import dev.lowstream.app.ui.theme.InterFontFamily
import dev.lowstream.app.ui.theme.JetBrainsMonoFamily
import dev.lowstream.app.ui.theme.LowEase
import dev.lowstream.app.ui.theme.LowstreamThemeTokens
import dev.lowstream.app.ui.theme.pressScaleFor
import dev.lowstream.app.ui.theme.tactileClickable

@Composable
fun HairlineRule(
    modifier: Modifier = Modifier,
    alpha: Float = 0.75f,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(0.75.dp)
            .background(LowstreamThemeTokens.colors.rule.copy(alpha = alpha)),
    )
}

@Composable
fun TopBar(
    title: String,
    isSubScreen: Boolean = false,
    showDivider: Boolean = true,
    onBack: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = LowstreamThemeTokens.colors
    Column(modifier = Modifier.fillMaxWidth().background(colors.surface)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (onBack != null) 8.dp else 20.dp,
                    end = 10.dp,
                    top = 8.dp,
                    bottom = if (showDivider) 10.dp else 4.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .tactileClickable(role = Role.Button, onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    LowIcon(IconKind.BACK, contentDescription = "Back", size = 22.dp)
                }
                Spacer(Modifier.width(2.dp))
            }
            if (leading != null) {
                leading()
                Spacer(Modifier.width(9.dp))
            }
            Text(
                text = title,
                color = colors.ink,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = if (isSubScreen) 21.sp else 23.sp,
                letterSpacing = (-0.03).em,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            actions()
        }
        if (showDivider) HairlineRule(alpha = 0.6f)
    }
}

@Composable
fun TopBarIconButton(
    kind: IconKind,
    contentDescription: String,
    tint: androidx.compose.ui.graphics.Color = LowstreamThemeTokens.colors.ink,
    size: androidx.compose.ui.unit.Dp = 22.dp,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .tactileClickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LowIcon(kind = kind, contentDescription = contentDescription, size = size, tint = tint)
    }
}

/**
 * Absorbs leftover horizontal scroll/fling at the edges of a scrollable horizontal strip
 * so dragging chips or history cards never accidentally triggers a parent HorizontalPager flip.
 * Non-scrolling strips (maxValue == 0) pass horizontal gestures straight through to the pager.
 */
@Composable
fun Modifier.consumeHorizontalScrollEdge(scrollState: ScrollState): Modifier {
    val connection = remember(scrollState) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset = if (scrollState.maxValue > 0) Offset(available.x, 0f) else Offset.Zero

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
                if (scrollState.maxValue > 0) Velocity(available.x, 0f) else Velocity.Zero
        }
    }
    return this.nestedScroll(connection)
}

@Composable
fun ChipRow(
    items: List<String>,
    selectedItem: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    showDivider: Boolean = true,
) {
    val colors = LowstreamThemeTokens.colors
    val scrollState = rememberScrollState()
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup()
                .consumeHorizontalScrollEdge(scrollState)
                .horizontalScroll(scrollState)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { label ->
                val selected = label == selectedItem
                val ink by animateColorAsState(
                    if (selected) colors.ink else colors.muted,
                    tween(150, easing = LowEase),
                    label = "tab",
                )
                val line by animateFloatAsState(
                    if (selected) 1f else 0f,
                    tween(180, easing = LowEase),
                    label = "tabLine",
                )
                val source = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .pressScaleFor(source, scale = 0.97f)
                        .selectable(selected, interactionSource = source, indication = null, role = Role.Tab) { onSelect(label) }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = ink,
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        modifier = Modifier
                            .drawBehind {
                                if (line > 0f) {
                                    val y = size.height + 5.dp.toPx()
                                    val half = size.width * line / 2f
                                    drawLine(
                                        color = colors.ink,
                                        start = Offset(size.width / 2f - half, y),
                                        end = Offset(size.width / 2f + half, y),
                                        strokeWidth = 1.5.dp.toPx(),
                                    )
                                }
                            },
                    )
                }
            }
        }
        if (showDivider) HairlineRule(alpha = 0.55f)
    }
}

@Composable
fun SideNav(selected: MainTab, onSelect: (MainTab) -> Unit) {
    val colors = LowstreamThemeTokens.colors
    Column(
        Modifier
            .fillMaxHeight()
            .widthIn(min = 84.dp, max = 112.dp)
            .selectableGroup()
            .padding(top = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MainTab.entries.forEach { tab ->
            val active = selected == tab
            val color by animateColorAsState(
                if (active) colors.ink else colors.muted,
                tween(150, easing = LowEase),
                label = "sideNavTint",
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .sizeIn(minHeight = 52.dp)
                    .selectable(active, role = Role.Tab) { onSelect(tab) }
                    .padding(vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = tab.label,
                    color = color,
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                )
                Box(
                    Modifier
                        .size(4.5.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (active) colors.accent else androidx.compose.ui.graphics.Color.Transparent),
                )
            }
        }
    }
    Box(Modifier.width(0.75.dp).fillMaxHeight().background(colors.rule))
}

/**
 * Quiet editorial top masthead: lowercase wordmark on the left, subtle utility icons on the right.
 * No tab row and no heavy rule underneath so full-bleed hero media sits flush below.
 */
@Composable
fun TopMasthead(
    onHomeClick: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LowstreamThemeTokens.colors

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .sizeIn(minHeight = 48.dp)
                .tactileClickable(role = Role.Button, scale = 0.99f, onClick = onHomeClick),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            LowstreamLogo(size = 20.dp)
            Text(
                text = "lowstream",
                color = colors.ink,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                letterSpacing = (-0.03).em,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
        }
        TopBarIconButton(
            kind = IconKind.SUBS,
            contentDescription = "Subscriptions",
            tint = colors.muted,
            size = 20.dp,
            onClick = onOpenSubscriptions,
        )
        TopBarIconButton(
            kind = IconKind.SETTINGS,
            contentDescription = "Settings",
            tint = colors.muted,
            size = 20.dp,
            onClick = onOpenSettings,
        )
    }
}

/**
 * Pure typographic bottom navigation (`home · search · saved`) with a single hairline top rule
 * and a swipe-synced 4.5dp Shinonome dawn-coral indicator dot read strictly inside drawBehind.
 */
@Composable
fun EditorialBottomBar(
    selectedTab: MainTab,
    pageFractionProvider: () -> Float,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LowstreamThemeTokens.colors
    val tabs = MainTab.entries

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface),
    ) {
        HairlineRule(alpha = 0.55f)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .selectableGroup()
                .drawBehind {
                    val clamped = pageFractionProvider().coerceIn(0f, (tabs.size - 1).toFloat())
                    val slotW = size.width / tabs.size
                    val centerX = slotW * clamped + slotW / 2f
                    val dotR = 2.25.dp.toPx()
                    val centerY = size.height - 11.dp.toPx()
                    drawCircle(
                        color = colors.accent,
                        radius = dotR,
                        center = Offset(centerX, centerY),
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                val isSelected = tab == selectedTab
                val tint by animateColorAsState(
                    if (isSelected) colors.ink else colors.muted,
                    tween(150, easing = LowEase),
                    label = "bottomTabTint",
                )
                val source = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minHeight = 56.dp)
                        .pressScaleFor(source, scale = 0.96f)
                        .selectable(isSelected, interactionSource = source, indication = null, role = Role.Tab) {
                            onSelect(tab)
                        }
                        .padding(bottom = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tab.label,
                        color = tint,
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        letterSpacing = (-0.01).em,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun SectionLabel(
    text: String,
    uppercase: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Text(
        text = if (uppercase) text.uppercase() else text,
        color = LowstreamThemeTokens.colors.muted,
        fontFamily = if (uppercase) JetBrainsMonoFamily else InterFontFamily,
        fontSize = if (uppercase) 12.sp else 14.sp,
        fontWeight = if (uppercase) FontWeight.Normal else FontWeight.SemiBold,
        letterSpacing = if (uppercase) 0.06.em else 0.em,
        modifier = modifier
            .fillMaxWidth()
            .semantics { heading() }
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 10.dp),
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
                .tactileClickable(scale = 0.99f, role = Role.Button, onClick = onClick)
                .padding(horizontal = 22.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.ink,
                    fontFamily = InterFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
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
        Modifier.tactileClickable(scale = 0.99f, role = Role.Button, onClick = onClick)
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
                    fontWeight = FontWeight.SemiBold,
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
fun ToggleSettingRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = LowstreamThemeTokens.colors
    val source = remember { MutableInteractionSource() }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(checked, interactionSource = source, indication = androidx.compose.foundation.LocalIndication.current, role = Role.Switch, onValueChange = onCheckedChange)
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
                    fontWeight = FontWeight.SemiBold,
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
            LowstreamToggleVisual(checked = checked)
        }
        HairlineRule(modifier = Modifier.padding(horizontal = 22.dp))
    }
}

@Composable
private fun LowstreamToggleVisual(checked: Boolean) {
    val colors = LowstreamThemeTokens.colors
    val trackColor by animateColorAsState(
        if (checked) colors.ink else colors.rule, tween(180, easing = LowEase), label = "tgTrack",
    )
    val knobColor by animateColorAsState(
        if (checked) colors.surface else colors.muted, tween(180, easing = LowEase), label = "tgKnob",
    )
    val knobOffset by animateDpAsState(
        if (checked) 22.dp else 0.dp, tween(180, easing = LowEase), label = "tgKnobOff",
    )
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

@Composable
fun LowstreamToggle(
    checked: Boolean,
    label: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    val source = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .sizeIn(minWidth = 52.dp, minHeight = 48.dp)
            .pressScaleFor(source, scale = 0.96f)
            .toggleable(checked, interactionSource = source, role = Role.Switch, onValueChange = onCheckedChange)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        LowstreamToggleVisual(checked = checked)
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
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            color = colors.muted,
            fontFamily = InterFontFamily,
            fontSize = 14.sp,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .tactileClickable(role = Role.Button, onClick = onAction),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = actionLabel,
                    color = colors.ink,
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.drawBehind {
                        val y = size.height + 4.dp.toPx()
                        drawLine(colors.ink, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx())
                    },
                )
            }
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
                        .width(148.dp)
                        .height(84.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.soft),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.fillMaxWidth(0.92f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(colors.soft))
                    Box(modifier = Modifier.fillMaxWidth(0.70f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(colors.soft))
                    Box(modifier = Modifier.fillMaxWidth(0.48f).height(11.dp).clip(RoundedCornerShape(4.dp)).background(colors.soft))
                }
            }
            HairlineRule(modifier = Modifier.padding(horizontal = 22.dp))
        }
    }
}
