package com.example.braindump.ui.theme

import android.content.SharedPreferences

/** User-selectable theme. System is the default. */
enum class ThemeMode {
    System, Light, Dark;

    fun resolveDark(systemDark: Boolean): Boolean = when (this) {
        System -> systemDark
        Light -> false
        Dark -> true
    }
}

/**
 * Persists the theme mode in the existing "brain_dump_settings" preferences.
 *
 * Migration: installs that already saved the legacy boolean "dark_mode" keep that choice
 * (true -> Dark, false -> Light). Everyone else starts on System.
 */
object ThemePrefs {
    private const val KEY_MODE = "theme_mode"
    private const val KEY_LEGACY_DARK = "dark_mode"

    fun load(preferences: SharedPreferences): ThemeMode {
        val stored = preferences.getString(KEY_MODE, null)
        if (stored != null) {
            return ThemeMode.values().firstOrNull { it.name == stored } ?: ThemeMode.System
        }
        if (preferences.contains(KEY_LEGACY_DARK)) {
            return if (preferences.getBoolean(KEY_LEGACY_DARK, false)) ThemeMode.Dark else ThemeMode.Light
        }
        return ThemeMode.System
    }

    fun save(preferences: SharedPreferences, mode: ThemeMode) {
        val editor = preferences.edit().putString(KEY_MODE, mode.name)
        // Keep the legacy flag in sync so older builds still read a sensible value.
        if (mode != ThemeMode.System) editor.putBoolean(KEY_LEGACY_DARK, mode == ThemeMode.Dark)
        editor.apply()
    }
}
