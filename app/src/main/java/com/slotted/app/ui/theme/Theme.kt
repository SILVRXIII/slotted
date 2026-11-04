package com.slotted.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.slotted.app.R

object Ui {
    // Bright, playful palette: soft sky-white backdrop, ink-navy text, candy accents.
    val Bg = Color(0xFFF3F6FF)
    val BgDeep = Color(0xFFDDE6FF)
    val Glass = Color(0xB3FFFFFF)
    val GlassStrong = Color(0xE6FFFFFF)
    val GlassBorder = Color(0x1F1E2A5A)
    val Text = Color(0xFF1C2147)
    val TextDim = Color(0xFF545C86)
    val TextFaint = Color(0xFF8A91B4)
    val Accent = Color(0xFF3D7BFF)
    val Heart = Color(0xFFFF3D7F)

    /** Candy colours used for the floating background shapes, logo letters and button glyphs. */
    val Candy = listOf(
        Color(0xFFFF4D6D), Color(0xFFFFB627), Color(0xFF2EC4B6), Color(0xFF3D7BFF),
        Color(0xFF9B5DE5), Color(0xFF00BBF9), Color(0xFF8AC926), Color(0xFFFF7AC6),
    )
}

val CalSans = FontFamily(Font(R.font.cal_sans, FontWeight.Normal))
val Outfit = FontFamily(
    Font(R.font.outfit_400, FontWeight.Normal),
    Font(R.font.outfit_500, FontWeight.Medium),
    Font(R.font.outfit_600, FontWeight.SemiBold),
    Font(R.font.outfit_700, FontWeight.Bold),
)

private val typography = Typography(
    displayLarge = TextStyle(fontFamily = CalSans, fontSize = 44.sp, letterSpacing = 0.sp),
    displayMedium = TextStyle(fontFamily = CalSans, fontSize = 34.sp),
    headlineLarge = TextStyle(fontFamily = CalSans, fontSize = 28.sp),
    headlineMedium = TextStyle(fontFamily = CalSans, fontSize = 24.sp),
    headlineSmall = TextStyle(fontFamily = CalSans, fontSize = 20.sp),
    titleLarge = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    titleSmall = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Medium, fontSize = 14.sp),
    bodyLarge = TextStyle(fontFamily = Outfit, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = Outfit, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Outfit, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.6.sp),
    labelSmall = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.8.sp),
)

@Composable
fun SlottedTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Ui.Accent,
            onPrimary = Color.White,
            secondaryContainer = Color(0xFFE3EBFF),
            onSecondaryContainer = Ui.Text,
            background = Ui.Bg,
            surface = Color.White,
            surfaceVariant = Color(0xFFEDF1FF),
            surfaceContainerHigh = Color(0xFFF7F9FF),
            onSurface = Ui.Text,
            onSurfaceVariant = Ui.TextDim,
            outline = Color(0xFFC5CCE8),
        ),
        typography = typography,
        content = content,
    )
}
