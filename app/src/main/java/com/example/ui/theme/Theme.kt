package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.example.data.model.AppThemeMode
import com.example.data.model.ComponentShapeStyle
import com.example.data.model.UiCustomizationConfig

val LocalSonicCustomization = staticCompositionLocalOf { UiCustomizationConfig() }

@Composable
fun SonicClickerTheme(
    customization: UiCustomizationConfig = UiCustomizationConfig(),
    content: @Composable () -> Unit
) {
    val primaryColor = Color(customization.buttonColorArgb.toInt())
    val toggleColor = Color(customization.toggleColorArgb.toInt())
    val customBg = Color(customization.backgroundColorArgb.toInt())

    val colorScheme = when (customization.themeMode) {
        AppThemeMode.LIGHT -> {
            val bg = if (customBg.luminance() > 0.5f) customBg else Color(0xFFF3F6FC)
            lightColorScheme(
                primary = primaryColor,
                onPrimary = if (primaryColor.luminance() > 0.55f) Color(0xFF07101E) else Color.White,
                primaryContainer = primaryColor.copy(alpha = 0.16f),
                onPrimaryContainer = Color(0xFF0A1C33),
                secondary = toggleColor,
                onSecondary = Color(0xFF061510),
                secondaryContainer = toggleColor.copy(alpha = 0.16f),
                onSecondaryContainer = Color(0xFF092A1E),
                tertiary = Color(0xFF5A6BFF),
                background = bg,
                onBackground = Color(0xFF0D1422),
                surface = Color(0xFFFFFFFF),
                onSurface = Color(0xFF0D1422),
                surfaceVariant = Color(0xFFE5ECF6),
                onSurfaceVariant = Color(0xFF435068),
                outline = Color(0xFFC2CEE0),
                error = Color(0xFFD92B4B),
                onError = Color.White
            )
        }
        AppThemeMode.DARK -> {
            val bg = if (customBg.luminance() < 0.25f) customBg else Color(0xFF070B14)
            darkColorScheme(
                primary = primaryColor,
                onPrimary = if (primaryColor.luminance() > 0.55f) Color(0xFF06101C) else Color.White,
                primaryContainer = primaryColor.copy(alpha = 0.18f),
                onPrimaryContainer = Color(0xFFD8F7FF),
                secondary = toggleColor,
                onSecondary = Color(0xFF041A12),
                secondaryContainer = toggleColor.copy(alpha = 0.18f),
                onSecondaryContainer = Color(0xFFD2FFEE),
                tertiary = Color(0xFF7B8BFF),
                background = bg,
                onBackground = Color(0xFFEAF1FF),
                surface = Color(0xFF0F172A),
                onSurface = Color(0xFFEAF1FF),
                surfaceVariant = Color(0xFF18243E),
                onSurfaceVariant = Color(0xFF9FB0CE),
                outline = Color(0xFF2B3A5C),
                error = Color(0xFFFF4769),
                onError = Color.White
            )
        }
        AppThemeMode.AMOLED -> {
            darkColorScheme(
                primary = primaryColor,
                onPrimary = if (primaryColor.luminance() > 0.55f) Color(0xFF06101C) else Color.White,
                primaryContainer = primaryColor.copy(alpha = 0.20f),
                onPrimaryContainer = Color(0xFFD8F7FF),
                secondary = toggleColor,
                onSecondary = Color(0xFF041A12),
                secondaryContainer = toggleColor.copy(alpha = 0.20f),
                onSecondaryContainer = Color(0xFFD2FFEE),
                tertiary = Color(0xFF7B8BFF),
                background = Color(0xFF000000),
                onBackground = Color(0xFFF2F6FF),
                surface = Color(0xFF080B12),
                onSurface = Color(0xFFF2F6FF),
                surfaceVariant = Color(0xFF111827),
                onSurfaceVariant = Color(0xFF9AA9C4),
                outline = Color(0xFF232E47),
                error = Color(0xFFFF4769),
                onError = Color.White
            )
        }
    }

    val radius = when (customization.shapeStyle) {
        ComponentShapeStyle.ROUNDED -> customization.cornerRadiusDp.coerceIn(4f, 28f).dp
        ComponentShapeStyle.PILL -> 28.dp
        ComponentShapeStyle.SHARP -> 4.dp
    }

    val shapes = Shapes(
        small = RoundedCornerShape(radius * 0.65f),
        medium = RoundedCornerShape(radius),
        large = RoundedCornerShape(radius * 1.25f)
    )

    CompositionLocalProvider(LocalSonicCustomization provides customization) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildSonicTypography(customization.fontSizeScale),
            shapes = shapes,
            content = content
        )
    }
}
