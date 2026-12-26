package dev.lowstream.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class LowstreamColors(
    val surface: Color,
    val soft: Color,
    val ink: Color,
    val muted: Color,
    val rule: Color,
    val accent: Color,
    val isDark: Boolean,
) {
    val pressed: Color get() = ink.copy(alpha = 0.08f)
    val badgeScrim: Color get() = Color.Black.copy(alpha = 0.72f)
    val badgeInk: Color get() = Color.White
}

// Warm archival light — muted #6B685F (~5.1:1 on #F7F6F2), Shinonome dawn coral accent
val LightLowstreamColors = LowstreamColors(
    surface = Color(0xFFF7F6F2),
    soft = Color(0xFFEFEEE8),
    ink = Color(0xFF161614),
    muted = Color(0xFF6B685F),
    rule = Color(0xFFDCDAD2),
    accent = Color(0xFFE05A34),
    isDark = false,
)

// Matte dark void — #8F8C84 muted (~5.8:1 on #0E0F10), Shinonome dawn coral accent (#FF734C)
val DarkLowstreamColors = LowstreamColors(
    surface = Color(0xFF0E0F10),
    soft = Color(0xFF161718),
    ink = Color(0xFFECEAE3),
    muted = Color(0xFF8F8C84),
    rule = Color(0xFF232422),
    accent = Color(0xFFFF734C),
    isDark = true,
)
