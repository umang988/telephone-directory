package com.telephonedirectory.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.telephonedirectory.app.R

// Colours picked from the "Telephone & Address Directory" sheet.
object Paper {
    val Canvas = Color(0xFFF3E4D8)
    val Page = Color(0xFFFCF0E4)
    val Sheet = Color(0xFFFFF7F0)
    val SheetBorder = Color(0xFFEBD8CA)
    val Line = Color(0xFFEBD9CC)
    val Title = Color(0xFF9C7773)
    val Accent = Color(0xFFD2A26C)
    val Ink = Color(0xFF5E4A47)
    val Muted = Color(0xFFA8928C)
    val Hint = Color(0xFFD4BDB0)
    val Error = Color(0xFFD45C68)
}

/** The three pastel paints used for icon badges and blobs. */
enum class Tint(val light: Color, val deep: Color) {
    Pink(Color(0xFFF9C6C3), Color(0xFFEC959A)),
    Yellow(Color(0xFFFDDC85), Color(0xFFF5B942)),
    Blue(Color(0xFFB4CDEB), Color(0xFF7199CB));

    val brush: Brush get() = Brush.linearGradient(listOf(light, deep))

    companion object {
        fun at(index: Int): Tint = entries[Math.floorMod(index, entries.size)]
    }
}

val Nunito = FontFamily(
    Font(R.font.nunito_semibold, FontWeight.Normal),
    Font(R.font.nunito_semibold, FontWeight.Medium),
    Font(R.font.nunito_semibold, FontWeight.SemiBold),
    Font(R.font.nunito_bold, FontWeight.Bold),
    Font(R.font.nunito_extrabold, FontWeight.ExtraBold),
    Font(R.font.nunito_black, FontWeight.Black),
)

private val base = TextStyle(fontFamily = Nunito, color = Paper.Ink)

private val typography = Typography(
    displaySmall = base.copy(fontWeight = FontWeight.Black, fontSize = 40.sp, lineHeight = 44.sp, color = Paper.Title),
    headlineSmall = base.copy(fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = base.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = base.copy(fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, letterSpacing = 2.sp, color = Paper.Accent),
    bodyLarge = base.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = base.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodySmall = base.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp, color = Paper.Muted),
    labelLarge = base.copy(fontWeight = FontWeight.ExtraBold, fontSize = 15.sp),
    labelMedium = base.copy(fontWeight = FontWeight.Bold, fontSize = 12.sp),
    labelSmall = base.copy(fontWeight = FontWeight.ExtraBold, fontSize = 10.sp, letterSpacing = 1.2.sp, color = Paper.Muted),
)

private val colors = lightColorScheme(
    primary = Paper.Title,
    onPrimary = Color.White,
    secondary = Paper.Accent,
    onSecondary = Color.White,
    background = Paper.Page,
    onBackground = Paper.Ink,
    surface = Paper.Sheet,
    onSurface = Paper.Ink,
    surfaceVariant = Paper.Page,
    onSurfaceVariant = Paper.Muted,
    surfaceContainerHigh = Paper.Sheet,
    outline = Paper.SheetBorder,
    error = Paper.Error,
)

@Composable
fun DirectoryTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
