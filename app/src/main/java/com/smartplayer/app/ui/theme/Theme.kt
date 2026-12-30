package com.smartplayer.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartplayer.app.data.model.AppThemeMode

// Smart Player Signature Palette: Deep Black / Slate + Electric Blue Accent
val ElectricBlue = Color(0xFF2979FF)
val ElectricBlueLight = Color(0xFF82B1FF)
val ElectricBlueDark = Color(0xFF1565C0)
val ElectricBlueContainer = Color(0xFF102A56)

val DarkBackground = Color(0xFF0A0D12)
val DarkSurface = Color(0xFF121721)
val DarkSurfaceVariant = Color(0xFF1C2331)
val DarkOutline = Color(0xFF2B3548)

val AmoledBackground = Color(0xFF000000)
val AmoledSurface = Color(0xFF0A0C10)
val AmoledSurfaceVariant = Color(0xFF141820)

val LightBackground = Color(0xFFF6F8FC)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE9EEF7)

private val DarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = ElectricBlueContainer,
    onPrimaryContainer = ElectricBlueLight,
    secondary = ElectricBlueLight,
    onSecondary = Color(0xFF001C3B),
    secondaryContainer = Color(0xFF1A2842),
    onSecondaryContainer = Color(0xFFD6E4FF),
    background = DarkBackground,
    onBackground = Color(0xFFF1F5FA),
    surface = DarkSurface,
    onSurface = Color(0xFFF1F5FA),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFF9AA8BE),
    outline = DarkOutline,
    error = Color(0xFFFF5252),
    onError = Color.White
)

private val AmoledColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0B2248),
    onPrimaryContainer = ElectricBlueLight,
    secondary = ElectricBlueLight,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF121C30),
    onSecondaryContainer = Color(0xFFD6E4FF),
    background = AmoledBackground,
    onBackground = Color(0xFFF4F7FC),
    surface = AmoledSurface,
    onSurface = Color(0xFFF4F7FC),
    surfaceVariant = AmoledSurfaceVariant,
    onSurfaceVariant = Color(0xFF909EB5),
    outline = Color(0xFF222A3A),
    error = Color(0xFFFF5252),
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = ElectricBlueDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E4FF),
    onPrimaryContainer = Color(0xFF001B3F),
    secondary = ElectricBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3ECFF),
    onSecondaryContainer = Color(0xFF0B254D),
    background = LightBackground,
    onBackground = Color(0xFF0F1724),
    surface = LightSurface,
    onSurface = Color(0xFF0F1724),
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF526075),
    outline = Color(0xFFCFD8E6),
    error = Color(0xFFD32F2F),
    onError = Color.White
)

private val SmartPlayerTypography = Typography(
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 14.sp
    )
)

private val SmartPlayerShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun SmartPlayerTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        AppThemeMode.DARK -> DarkColorScheme
        AppThemeMode.AMOLED -> AmoledColorScheme
        AppThemeMode.LIGHT -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SmartPlayerTypography,
        shapes = SmartPlayerShapes,
        content = content
    )
}
