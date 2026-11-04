package com.slotted.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.slotted.app.R

object Ui {
    val Bg = Color(0xFF0D1020)
    val BgDeep = Color(0xFF070914)
    val Glass = Color(0x1AFFFFFF)
    val GlassStrong = Color(0x2EFFFFFF)
    val GlassBorder = Color(0x33FFFFFF)
    val Text = Color(0xFFF2F4FF)
    val TextDim = Color(0xFFA8AFCF)
    val TextFaint = Color(0xFF6E7597)
    val Accent = Color(0xFF7C8CFF)
    val Heart = Color(0xFFFF5D8F)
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
        colorScheme = darkColorScheme(
            primary = Ui.Accent,
            onPrimary = Color.White,
            background = Ui.Bg,
            surface = Color(0xFF161A30),
            surfaceVariant = Color(0xFF20263F),
            onSurface = Ui.Text,
            onSurfaceVariant = Ui.TextDim,
            outline = Ui.GlassBorder,
        ),
        typography = typography,
        content = content,
    )
}
