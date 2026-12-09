package com.dwixlabs.camera.core.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val StudioObsidian = Color(0xFF0A0A0C)
val StudioSurface = Color(0xFF141418)
val StudioSurfaceVariant = Color(0xFF202026)
val StudioOutline = Color(0xFF32323B)
val StudioAmber = Color(0xFFF59E0B)
val StudioCoral = Color(0xFFFB7185)
val StudioEmerald = Color(0xFF34D399)
val StudioTextPrimary = Color(0xFFF8FAFC)
val StudioTextMuted = Color(0xFFA1A1AA)

private val CameraStudioColors = darkColorScheme(
    primary = StudioAmber,
    onPrimary = Color(0xFF1C1302),
    primaryContainer = Color(0xFF422006),
    onPrimaryContainer = Color(0xFFFDE68A),
    secondary = StudioCoral,
    onSecondary = Color(0xFF2B0711),
    secondaryContainer = Color(0xFF4C0519),
    onSecondaryContainer = Color(0xFFFECDD3),
    background = StudioObsidian,
    onBackground = StudioTextPrimary,
    surface = StudioSurface,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioSurfaceVariant,
    onSurfaceVariant = StudioTextMuted,
    outline = StudioOutline,
    error = Color(0xFFEF4444),
    onError = Color.White,
)

private val CameraTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

private val CameraShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
)

@Composable
fun DwixCameraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CameraStudioColors,
        typography = CameraTypography,
        shapes = CameraShapes,
        content = content,
    )
}
