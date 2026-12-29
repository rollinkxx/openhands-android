package dev.rollinkxx.openhands.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Paper = Color(0xFFFBF7EF)
val Ink = Color(0xFF1C1915)
val Tangerine = Color(0xFFFFB25E)
val Coral = Color(0xFFFF7E6B)
val Muted = Color(0xFF7B6F61)
val OnlineGreen = Color(0xFF19B36D)
val AmberSoft = Color(0xFFFFCF8F)
val AmberInk = Color(0xFF8A5600)
val GreenSoft = Color(0xFFBFE8D0)
val GreenInk = Color(0xFF1B5E3F)
val RedSoft = Color(0xFFFFD3CC)
val RedInk = Color(0xFFD0463A)
val ErrorRed = Color(0xFFC0392B)
val PaperLine = Color(0xFFE7DFD3)

private val Palette = lightColorScheme(
    primary = Tangerine,
    onPrimary = Ink,
    secondary = Coral,
    onSecondary = Ink,
    background = Paper,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
)

private val AppTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
    ),
)

@Composable
fun OpenHandsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Palette,
        typography = AppTypography,
        content = content,
    )
}
