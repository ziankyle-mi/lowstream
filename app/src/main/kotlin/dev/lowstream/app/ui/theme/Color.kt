package dev.lowstream.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import dev.lowstream.app.model.ThemeAccent
import dev.lowstream.app.model.ThemePalette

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

// Editorial (default) — Warm archival paper & matte obsidian void
val LightLowstreamColors = LowstreamColors(
    surface = Color(0xFFF7F6F2),
    soft = Color(0xFFEFEEE8),
    ink = Color(0xFF161614),
    muted = Color(0xFF6B685F),
    rule = Color(0xFFDCDAD2),
    accent = Color(0xFFE05A34),
    isDark = false,
)

val DarkLowstreamColors = LowstreamColors(
    surface = Color(0xFF0E0F10),
    soft = Color(0xFF161718),
    ink = Color(0xFFECEAE3),
    muted = Color(0xFF8F8C84),
    rule = Color(0xFF232422),
    accent = Color(0xFFFF734C),
    isDark = true,
)

fun paletteColors(palette: ThemePalette, dark: Boolean): LowstreamColors = when (palette) {
    ThemePalette.EDITORIAL -> if (dark) DarkLowstreamColors else LightLowstreamColors
    ThemePalette.PURE_VOID -> if (dark) {
        LowstreamColors(
            surface = Color(0xFF000000),
            soft = Color(0xFF0E0E0E),
            ink = Color(0xFFF2F1EC),
            muted = Color(0xFF8C8B86),
            rule = Color(0xFF1E1E1D),
            accent = Color(0xFFFF734C),
            isDark = true,
        )
    } else {
        LowstreamColors(
            surface = Color(0xFFFFFFFF),
            soft = Color(0xFFF4F4F2),
            ink = Color(0xFF111110),
            muted = Color(0xFF666661),
            rule = Color(0xFFE2E2DD),
            accent = Color(0xFFE05A34),
            isDark = false,
        )
    }
    ThemePalette.SHINONOME -> if (dark) {
        // Daybreak: deep midnight indigo #151944, twilight lavender #837BC7, dawn coral #FF734C, sunlit cream #FFE6AC
        LowstreamColors(
            surface = Color(0xFF111433),
            soft = Color(0xFF181C47),
            ink = Color(0xFFF6EED9),
            muted = Color(0xFFA098D6),
            rule = Color(0xFF272C5E),
            accent = Color(0xFFFF734C),
            isDark = true,
        )
    } else {
        LowstreamColors(
            surface = Color(0xFFFAF4E6),
            soft = Color(0xFFF2E9D5),
            ink = Color(0xFF151944),
            muted = Color(0xFF5D578F),
            rule = Color(0xFFE0D6BF),
            accent = Color(0xFFE05A34),
            isDark = false,
        )
    }
    ThemePalette.SUMI -> if (dark) {
        // Pure monochrome charcoal & bone ink, zero chromatic accent
        LowstreamColors(
            surface = Color(0xFF131412),
            soft = Color(0xFF1B1C19),
            ink = Color(0xFFEAE8E0),
            muted = Color(0xFF8C8A81),
            rule = Color(0xFF292B26),
            accent = Color(0xFFEAE8E0),
            isDark = true,
        )
    } else {
        LowstreamColors(
            surface = Color(0xFFF3F1EA),
            soft = Color(0xFFE9E6DC),
            ink = Color(0xFF171715),
            muted = Color(0xFF66645B),
            rule = Color(0xFFD5D1C5),
            accent = Color(0xFF171715),
            isDark = false,
        )
    }
    ThemePalette.KOKE -> if (dark) {
        // Kyoto moss & deep cedar
        LowstreamColors(
            surface = Color(0xFF0F1311),
            soft = Color(0xFF161C19),
            ink = Color(0xFFE8ECE6),
            muted = Color(0xFF8B998E),
            rule = Color(0xFF232C26),
            accent = Color(0xFF7FA886),
            isDark = true,
        )
    } else {
        LowstreamColors(
            surface = Color(0xFFF3F5F0),
            soft = Color(0xFFE9ECE5),
            ink = Color(0xFF151C17),
            muted = Color(0xFF5C6B60),
            rule = Color(0xFFD5DDD4),
            accent = Color(0xFF3E6B48),
            isDark = false,
        )
    }
    ThemePalette.AIZOME -> if (dark) {
        // Traditional indigo dye & archival cool slate
        LowstreamColors(
            surface = Color(0xFF0E131B),
            soft = Color(0xFF151C27),
            ink = Color(0xFFE8ECF2),
            muted = Color(0xFF8B98AB),
            rule = Color(0xFF222C3B),
            accent = Color(0xFF7CA4E0),
            isDark = true,
        )
    } else {
        LowstreamColors(
            surface = Color(0xFFF2F5F9),
            soft = Color(0xFFE7ECF3),
            ink = Color(0xFF141B26),
            muted = Color(0xFF5A677B),
            rule = Color(0xFFD3DCE8),
            accent = Color(0xFF2E579B),
            isDark = false,
        )
    }
}

fun accentSwatchColor(accent: ThemeAccent, base: LowstreamColors): Color = when (accent) {
    ThemeAccent.AUTO -> base.accent
    ThemeAccent.CORAL -> if (base.isDark) Color(0xFFFF734C) else Color(0xFFE05A34)
    ThemeAccent.MONO -> base.ink
    ThemeAccent.LAVENDER -> if (base.isDark) Color(0xFF9C93E3) else Color(0xFF5A51AD)
    ThemeAccent.AMBER -> if (base.isDark) Color(0xFFE8BA6C) else Color(0xFFA8741E)
    ThemeAccent.SAGE -> if (base.isDark) Color(0xFF7FA886) else Color(0xFF3E6B48)
}

fun resolveLowstreamColors(
    palette: ThemePalette,
    accent: ThemeAccent,
    dark: Boolean,
): LowstreamColors {
    val base = paletteColors(palette, dark)
    return base.copy(accent = accentSwatchColor(accent, base))
}
