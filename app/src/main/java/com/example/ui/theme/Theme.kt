package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.AppThemePreset

private fun buildColorScheme(p: FinTrackPalette): ColorScheme {
    return if (p.isLight) {
        lightColorScheme(
            primary = p.text100,
            onPrimary = p.bg950,
            primaryContainer = p.surface800,
            onPrimaryContainer = p.text100,
            secondary = p.emerald400,
            onSecondary = Color.White,
            secondaryContainer = p.emeraldSurface,
            onSecondaryContainer = p.emerald400,
            tertiary = p.sky400,
            onTertiary = Color.White,
            tertiaryContainer = p.skySurface,
            onTertiaryContainer = p.sky300,
            background = p.bg950,
            onBackground = p.text100,
            surface = p.surface900,
            onSurface = p.text100,
            surfaceVariant = p.surface850,
            onSurfaceVariant = p.text400,
            surfaceContainerLowest = p.surface900,
            surfaceContainerLow = p.bg925,
            surfaceContainer = p.surface900,
            surfaceContainerHigh = p.surface850,
            surfaceContainerHighest = p.surface800,
            outline = p.borderStrong,
            outlineVariant = p.borderSubtle,
            error = p.rose400,
            onError = Color.White,
            errorContainer = p.roseSurface,
            onErrorContainer = p.rose400
        )
    } else {
        darkColorScheme(
            primary = p.text100,
            onPrimary = p.bg950,
            primaryContainer = p.surface800,
            onPrimaryContainer = p.text100,
            secondary = p.emerald400,
            onSecondary = p.bg950,
            secondaryContainer = p.emeraldSurface,
            onSecondaryContainer = p.emerald400,
            tertiary = p.sky400,
            onTertiary = p.bg950,
            tertiaryContainer = p.skySurface,
            onTertiaryContainer = p.sky300,
            background = p.bg950,
            onBackground = p.text100,
            surface = p.surface900,
            onSurface = p.text100,
            surfaceVariant = p.surface850,
            onSurfaceVariant = p.text400,
            surfaceContainerLowest = p.bg950,
            surfaceContainerLow = p.bg925,
            surfaceContainer = p.surface900,
            surfaceContainerHigh = p.surface850,
            surfaceContainerHighest = p.surface800,
            outline = p.borderStrong,
            outlineVariant = p.borderSubtle,
            error = p.rose400,
            onError = p.bg950,
            errorContainer = p.roseSurface,
            onErrorContainer = p.rose400
        )
    }
}

private val FinTrackShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FinTrackTheme(
    preset: AppThemePreset = AppThemeState.currentPreset,
    content: @Composable () -> Unit
) {
    AppThemeState.apply(preset)
    val activePalette = AppThemeState.palette
    val colorScheme = buildColorScheme(activePalette)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = activePalette.isLight
            controller.isAppearanceLightNavigationBars = activePalette.isLight
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = FinTrackTypography,
        shapes = FinTrackShapes,
        content = content
    )
}
