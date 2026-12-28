package com.zenkit.flashlight.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 与 clock / weather 一致的 ZenKit 大圆角体系。 */
val FlashlightCardShape = RoundedCornerShape(24.dp)
val FlashlightLargeShape = RoundedCornerShape(30.dp)
val FlashlightSmallShape = RoundedCornerShape(16.dp)
val FlashlightPillShape = RoundedCornerShape(percent = 50)

/** Material 3 色板之外的手电筒语义色：光晕、主按钮亮灭态、提示条。 */
@Immutable
data class FlashlightPalette(
    val isDark: Boolean,
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val card: Color,
    val cardBorder: Color,
    val mutedText: Color,
    val divider: Color,
    val track: Color,
    val innerTile: Color,
    val glow: Color,
    val buttonOn: Color,
    val onButtonOn: Color,
    val buttonOff: Color,
    val buttonOffBorder: Color,
    val warningContainer: Color,
    val warningContent: Color,
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF2E6BE6),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE1EBFF),
    onPrimaryContainer = Color(0xFF0D2C6B),
    secondary = Color(0xFF4C82F0),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF2F3F6),
    onBackground = Color(0xFF121418),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF121418),
    surfaceVariant = Color(0xFFF2F4F7),
    onSurfaceVariant = Color(0xFF6C7280),
    outline = Color(0xFFD9DCE3),
    outlineVariant = Color(0xFFEAECF0),
    error = Color(0xFFE5484D),
    onError = Color(0xFFFFFFFF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF79A2FF),
    onPrimary = Color(0xFF0A1B3F),
    primaryContainer = Color(0xFF1C3059),
    onPrimaryContainer = Color(0xFFDCE7FF),
    secondary = Color(0xFF8FB0FF),
    onSecondary = Color(0xFF0A1B3F),
    background = Color(0xFF0D0F13),
    onBackground = Color(0xFFF2F3F6),
    surface = Color(0xFF17191F),
    onSurface = Color(0xFFF2F3F6),
    surfaceVariant = Color(0xFF22252D),
    onSurfaceVariant = Color(0xFF9AA0AC),
    outline = Color(0xFF3A3F4B),
    outlineVariant = Color(0xFF262A33),
    error = Color(0xFFFF6B6F),
    onError = Color(0xFF2A0505),
)

private val LightPalette = FlashlightPalette(
    isDark = false,
    backgroundTop = Color(0xFFF7F8FA),
    backgroundBottom = Color(0xFFEDEFF3),
    card = Color(0xFFFFFFFF),
    cardBorder = Color(0x0F121418),
    mutedText = Color(0xFF6E7480),
    divider = Color(0xFFEDEFF3),
    track = Color(0x14121418),
    innerTile = Color(0xFFF1F4F8),
    glow = Color(0x552E6BE6),
    buttonOn = Color(0xFF2E6BE6),
    onButtonOn = Color(0xFFFFFFFF),
    buttonOff = Color(0xFFFFFFFF),
    buttonOffBorder = Color(0x1F121418),
    warningContainer = Color(0xFFFFF3E0),
    warningContent = Color(0xFF8A4B00),
)

private val DarkPalette = FlashlightPalette(
    isDark = true,
    backgroundTop = Color(0xFF101217),
    backgroundBottom = Color(0xFF08090C),
    card = Color(0xFF17191F),
    cardBorder = Color(0xFF262A33),
    mutedText = Color(0xFF9AA0AC),
    divider = Color(0xFF23262E),
    track = Color(0x1FFFFFFF),
    innerTile = Color(0xFF23262C),
    glow = Color(0x6679A2FF),
    buttonOn = Color(0xFF79A2FF),
    onButtonOn = Color(0xFF0A1B3F),
    buttonOff = Color(0xFF17191F),
    buttonOffBorder = Color(0xFF2A2E38),
    warningContainer = Color(0xFF3A2D1A),
    warningContent = Color(0xFFFFD7A8),
)

private val FlashlightTypography = Typography(
    headlineMedium = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
)

private val FlashlightShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = FlashlightCardShape,
    extraLarge = FlashlightLargeShape,
)

/** 应用主题：柔和灰蓝底色 + 白色大圆角卡片 + 蓝色主色，深色模式同源切换。 */
@Composable
fun FlashlightTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkPalette else LightPalette
    CompositionLocalProvider(LocalFlashlightPalette provides palette) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            shapes = FlashlightShapes,
            typography = FlashlightTypography,
            content = content,
        )
    }
}

val LocalFlashlightPalette = staticCompositionLocalOf { LightPalette }

/** 扩展色入口：`FlashlightDesign.palette.glow`。 */
object FlashlightDesign {
    val palette: FlashlightPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalFlashlightPalette.current
}
