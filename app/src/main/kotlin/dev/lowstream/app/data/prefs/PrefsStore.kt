package dev.lowstream.app.data.prefs

import android.content.Context
import dev.lowstream.app.model.AppPrefs
import dev.lowstream.app.model.ThemeAccent
import dev.lowstream.app.model.ThemeMode
import dev.lowstream.app.model.ThemePalette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PrefsStore(context: Context) {
    private val prefs = context.getSharedPreferences("lowstream_prefs", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(readAll())
    val state: StateFlow<AppPrefs> = _state.asStateFlow()

    private fun readAll(): AppPrefs {
        val themeStr = prefs.getString(KEY_THEME, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
        val theme = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.SYSTEM)
        val paletteStr = prefs.getString(KEY_PALETTE, ThemePalette.EDITORIAL.name) ?: ThemePalette.EDITORIAL.name
        val palette = runCatching { ThemePalette.valueOf(paletteStr) }.getOrDefault(ThemePalette.EDITORIAL)
        val accentStr = prefs.getString(KEY_ACCENT, ThemeAccent.AUTO.name) ?: ThemeAccent.AUTO.name
        val accent = runCatching { ThemeAccent.valueOf(accentStr) }.getOrDefault(ThemeAccent.AUTO)
        return AppPrefs(
            defaultQuality = prefs.getString(KEY_QUALITY, "1080p") ?: "1080p",
            backgroundAudio = prefs.getBoolean(KEY_BG_AUDIO, true),
            sponsorBlockEnabled = prefs.getBoolean(KEY_SPONSOR_BLOCK, true),
            themeMode = theme,
            themePalette = palette,
            themeAccent = accent,
            playbackSpeed = prefs.getFloat(KEY_SPEED, 1.0f),
        )
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        _state.value = _state.value.copy(themeMode = mode)
    }

    fun setThemePalette(palette: ThemePalette) {
        prefs.edit().putString(KEY_PALETTE, palette.name).apply()
        _state.value = _state.value.copy(themePalette = palette)
    }

    fun setThemeAccent(accent: ThemeAccent) {
        prefs.edit().putString(KEY_ACCENT, accent.name).apply()
        _state.value = _state.value.copy(themeAccent = accent)
    }

    fun setDefaultQuality(quality: String) {
        prefs.edit().putString(KEY_QUALITY, quality).apply()
        _state.value = _state.value.copy(defaultQuality = quality)
    }

    fun setBackgroundAudio(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BG_AUDIO, enabled).apply()
        _state.value = _state.value.copy(backgroundAudio = enabled)
    }

    fun setSponsorBlockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SPONSOR_BLOCK, enabled).apply()
        _state.value = _state.value.copy(sponsorBlockEnabled = enabled)
    }

    fun setPlaybackSpeed(speed: Float) {
        prefs.edit().putFloat(KEY_SPEED, speed).apply()
        _state.value = _state.value.copy(playbackSpeed = speed)
    }

    companion object {
        private const val KEY_THEME = "theme_mode"
        private const val KEY_PALETTE = "theme_palette"
        private const val KEY_ACCENT = "theme_accent"
        private const val KEY_QUALITY = "default_quality"
        private const val KEY_BG_AUDIO = "background_audio"
        private const val KEY_SPONSOR_BLOCK = "sponsor_block"
        private const val KEY_SPEED = "playback_speed"
    }
}
