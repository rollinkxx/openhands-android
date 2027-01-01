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

/** Metadata text (time, cost). Darker than [Muted] so it clears 4.5:1 on [Paper] and white. */
val MetaInk = Color(0xFF554B40)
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

/**
 * Type scale actually used by the UI. Material's own defaults are deliberately overridden: the app
 * previously declared this object but never read it (`MaterialTheme.typography` had zero call sites),
 * so every size was hardcoded and this file was a decoy. [AppType] below is the single source the
 * screens reference.
 *
 * Sizes follow the review in docs: message text 15 sp / 21 sp (line ratio 1.4), metadata 12 sp /
 * 16 sp, chips 13.5 sp / 18 sp, titles 22 sp / 28 sp, monospace results 12.5 sp / 17 sp.
 */
private val AppTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
    ),
)

/**
 * Named text styles for the chat surface. Keeping them here (instead of literals inside composables)
 * is what makes the type scale testable and keeps the composer's placeholder on the same baseline as
 * the text the user types.
 */
object AppType {
    /**
     * Message bubbles (agent and user). 16 sp / 24 sp is Material 3's `bodyLarge`; the ratio of 1.5 is
     * what makes a paragraph readable, and 15/20 (1.33) was too tight. SemiBold is the weight the
     * owner chose after reading the previous build.
     */
    val message = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    )

    /** Timestamps, cost, token counts, queue labels. */
    val meta = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
    )

    /** Buttons and chips. */
    val chip = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
    )

    /** Screen titles. */
    val title = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    )

    /** Smallest label used by cards and badges (code labels, counters). */
    val tiny = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
    )

    /** Tool results and code blocks. 11 sp was the hardest text in the app to read. */
    val mono = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )

    /** Markdown headings inside a message: above the body size, below the screen title. */
    val heading3 = message.copy(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
    val heading2 = message.copy(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
    val heading1 = message.copy(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)

    /** Composer text and its placeholder: same size so the baseline never shifts. */
    val composer = message
}

@Composable
fun OpenHandsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Palette,
        typography = AppTypography,
        content = content,
    )
}
