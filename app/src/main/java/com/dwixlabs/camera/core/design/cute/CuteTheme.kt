package com.dwixlabs.camera.core.design.cute

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val CuteColorScheme = lightColorScheme(
    primary = CuteColors.HotPink,
    onPrimary = Color.White,
    primaryContainer = CuteColors.BabyPink,
    onPrimaryContainer = CuteColors.Berry,
    secondary = CuteColors.LilacDeep,
    onSecondary = Color.White,
    secondaryContainer = CuteColors.Lilac,
    onSecondaryContainer = CuteColors.Berry,
    tertiary = CuteColors.SparkleYellow,
    background = CuteColors.BlushTop,
    onBackground = CuteColors.Berry,
    surface = CuteColors.Cream,
    onSurface = CuteColors.Berry,
    surfaceVariant = CuteColors.BlushMid,
    onSurfaceVariant = CuteColors.BerryMuted,
    outline = CuteColors.SoftPink,
    error = Color(0xFFC2185B),
    onError = Color.White,
)

private val CuteTypography = Typography(
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, lineHeight = 13.sp),
)

private val CuteShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
)

/**
 * Tema khusus layar kamera. Sengaja TIDAK mengganti DwixCameraTheme global,
 * sehingga layar Gallery / Settings / Connectivity tetap tampil seperti semula.
 */
@Composable
fun CuteCameraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CuteColorScheme,
        typography = CuteTypography,
        shapes = CuteShapes,
        content = content,
    )
}
