package com.hugoapps.labbench.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import com.hugoapps.labbench.data.ThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = LabTealDark,
    onPrimary = LabOnTealDark,
    primaryContainer = LabTealContainerDark,
    onPrimaryContainer = LabOnTealContainerDark,
    secondary = LabSecondaryDark,
    secondaryContainer = LabSecondaryContainerDark,
    tertiary = LabAmberWarningDark,
    tertiaryContainer = LabAmberContainerDark,
    background = LabDarkBackground,
    surface = LabDarkSurface,
    surfaceVariant = LabDarkSurfaceVariant
)

private val LightColorScheme = lightColorScheme(
    primary = LabTealLight,
    onPrimary = LabOnTealLight,
    primaryContainer = LabTealContainerLight,
    onPrimaryContainer = LabOnTealContainerLight,
    secondary = LabSecondaryLight,
    secondaryContainer = LabSecondaryContainerLight,
    tertiary = LabAmberWarningLight,
    tertiaryContainer = LabAmberContainerLight,
    background = LabLightBackground,
    surface = LabLightSurface,
    surfaceVariant = LabLightSurfaceVariant
)

@Composable
fun LabBenchTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = LabTypography,
        content = content
    )
}
