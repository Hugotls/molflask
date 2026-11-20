package com.hugoapps.labbench.ui.theme

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import com.hugoapps.labbench.data.ThemeMode

private val DefaultLightScrim = AndroidColor.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DefaultDarkScrim = AndroidColor.argb(0x80, 0x1b, 0x1b, 0x1b)

private tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}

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

    val view = LocalView.current
    if (!view.isInEditMode) {
        val activity = view.context.findComponentActivity()
        DisposableEffect(activity, darkTheme) {
            activity?.enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.auto(
                    lightScrim = AndroidColor.TRANSPARENT,
                    darkScrim = AndroidColor.TRANSPARENT,
                    detectDarkMode = { darkTheme }
                ),
                navigationBarStyle = SystemBarStyle.auto(
                    lightScrim = DefaultLightScrim,
                    darkScrim = DefaultDarkScrim,
                    detectDarkMode = { darkTheme }
                )
            )
            onDispose {}
        }
    }

    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = LabTypography,
        content = content
    )
}
