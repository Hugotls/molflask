package com.hugoapps.labbench.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light")
}

data class AppSettings(
    val pipettingFloorUl: Double = DEFAULT_PIPETTING_FLOOR_UL,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val disclaimerAccepted: Boolean = false
) {
    companion object {
        const val DEFAULT_PIPETTING_FLOOR_UL = 0.5
        const val MIN_PIPETTING_FLOOR_UL = 0.1
        const val MAX_PIPETTING_FLOOR_UL = 5.0
    }
}

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun load(): AppSettings {
        val floorBits = prefs.getLong(
            KEY_PIPETTING_FLOOR,
            java.lang.Double.doubleToRawLongBits(AppSettings.DEFAULT_PIPETTING_FLOOR_UL)
        )
        val floor = java.lang.Double.longBitsToDouble(floorBits)
            .coerceIn(AppSettings.MIN_PIPETTING_FLOOR_UL, AppSettings.MAX_PIPETTING_FLOOR_UL)
        val themeName = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        val theme = ThemeMode.entries.firstOrNull { it.name == themeName } ?: ThemeMode.SYSTEM
        val accepted = prefs.getBoolean(KEY_DISCLAIMER_ACCEPTED, false)
        return AppSettings(
            pipettingFloorUl = floor,
            themeMode = theme,
            disclaimerAccepted = accepted
        )
    }

    fun setPipettingFloorUl(valueUl: Double) {
        val clamped = valueUl.coerceIn(AppSettings.MIN_PIPETTING_FLOOR_UL, AppSettings.MAX_PIPETTING_FLOOR_UL)
        prefs.edit()
            .putLong(KEY_PIPETTING_FLOOR, java.lang.Double.doubleToRawLongBits(clamped))
            .apply()
        _settings.value = _settings.value.copy(pipettingFloorUl = clamped)
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _settings.value = _settings.value.copy(themeMode = mode)
    }

    fun acceptDisclaimer() {
        prefs.edit().putBoolean(KEY_DISCLAIMER_ACCEPTED, true).apply()
        _settings.value = _settings.value.copy(disclaimerAccepted = true)
    }

    companion object {
        private const val PREFS_NAME = "labbench_settings"
        private const val KEY_PIPETTING_FLOOR = "pipetting_floor_ul"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DISCLAIMER_ACCEPTED = "disclaimer_accepted"
    }
}
