package com.vinodbala.callmanager.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = Color(0xFF0F4C81),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD4E4F7),
    onPrimaryContainer = Color(0xFF001C37),
    secondary = Color(0xFF0D7C66),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC8F0E5),
    onSecondaryContainer = Color(0xFF00201A),
    tertiary = Color(0xFFB45309),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE4C4),
    onTertiaryContainer = Color(0xFF331400),
    error = Color(0xFFBA1A1A),
    background = Color(0xFFF6F8FB),
    onBackground = Color(0xFF191C20),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF191C20),
    surfaceVariant = Color(0xFFE7ECF3),
    onSurfaceVariant = Color(0xFF42474E)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9ECAFF),
    onPrimary = Color(0xFF00325B),
    primaryContainer = Color(0xFF004980),
    onPrimaryContainer = Color(0xFFD4E4F7),
    secondary = Color(0xFF7CD9C0),
    onSecondary = Color(0xFF00382D),
    secondaryContainer = Color(0xFF005142),
    onSecondaryContainer = Color(0xFFC8F0E5),
    tertiary = Color(0xFFFFB77C),
    onTertiary = Color(0xFF4D2700),
    tertiaryContainer = Color(0xFF6E3900),
    onTertiaryContainer = Color(0xFFFFDCBE),
    error = Color(0xFFFFB4AB),
    background = Color(0xFF0E141B),
    onBackground = Color(0xFFE2E2E6),
    surface = Color(0xFF151C24),
    onSurface = Color(0xFFE2E2E6),
    surfaceVariant = Color(0xFF232C37),
    onSurfaceVariant = Color(0xFFC2C7CF)
)

@Composable
fun VinodBalaCallManagerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
