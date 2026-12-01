package com.couchretro.hub.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ColorScheme
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

val Background = Color(0xFF0B0D12)
val Surface = Color(0xFF151922)
val SurfaceRaised = Color(0xFF1D2230)
val Primary = Color(0xFF8AA4FF)
val Secondary = Color(0xFFF9C74F)
val TextPrimary = Color(0xFFF5F7FF)
val TextSecondary = Color(0xFFAAB2C5)

private val CouchRetroColors: ColorScheme = darkColorScheme(
    primary = Primary,
    onPrimary = Color(0xFF101528),
    secondary = Secondary,
    onSecondary = Color(0xFF211A00),
    background = Background,
    onBackground = TextPrimary,
    surface = Surface,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceRaised,
    onSurfaceVariant = TextSecondary,
    error = Color(0xFFFF6B6B),
    onError = Color.Black,
)

private val CouchRetroTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        letterSpacing = 0.2.sp,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
    ),
)

@Composable
fun CouchRetroTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CouchRetroColors,
        typography = CouchRetroTypography,
        content = content,
    )
}
