package com.appstudio.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Font: the web app uses Manrope. To match exactly, download Manrope (500/600/700/800)
 * into app/src/main/res/font/ as manrope_medium.ttf, manrope_semibold.ttf, manrope_bold.ttf,
 * manrope_extrabold.ttf and replace the line below with:
 *
 * val AppFont = FontFamily(
 *     Font(R.font.manrope_medium, FontWeight.Medium),
 *     Font(R.font.manrope_semibold, FontWeight.SemiBold),
 *     Font(R.font.manrope_bold, FontWeight.Bold),
 *     Font(R.font.manrope_extrabold, FontWeight.ExtraBold))
 */
val AppFont: FontFamily = FontFamily.SansSerif

class AppPalette(
    val key: String, val name: String,
    val bg: Color, val ink: Color, val muted: Color, val line: Color, val line2: Color,
    val accent: Color, val soft: Color, val aline: Color,
    val g1: Color, val g2: Color, val g3: Color
)

object Palettes {
    val Blue = AppPalette(
        "blue", "Blue",
        Color(0xFFF4F6FB), Color(0xFF0E1A33), Color(0xFF5B6784), Color(0xFFE3E8F2), Color(0xFFCBD3E4),
        Color(0xFF2556F5), Color(0xFFE8EEFF), Color(0xFF9DB3FA),
        Color(0xFF2347E0), Color(0xFF3F74F8), Color(0xFF6BA1FF)
    )
    val Purple = AppPalette(
        "purple", "Purple",
        Color(0xFFF5F2FF), Color(0xFF1D1440), Color(0xFF675F8C), Color(0xFFE6E0FA), Color(0xFFCFC6F2),
        Color(0xFF6240F2), Color(0xFFECE7FF), Color(0xFFB3A2F7),
        Color(0xFF5B38EE), Color(0xFF8A5CF6), Color(0xFFB77BF7)
    )
    val Green = AppPalette(
        "green", "Green",
        Color(0xFFEEF6F1), Color(0xFF10261D), Color(0xFF577064), Color(0xFFDCEBE2), Color(0xFFBFD6C8),
        Color(0xFF0B7A55), Color(0xFFDDF3E8), Color(0xFF8CCDB0),
        Color(0xFF06694A), Color(0xFF0B9A6B), Color(0xFF3CC48E)
    )
    val all = listOf(Blue, Purple, Green)
    fun byKey(k: String) = all.firstOrNull { it.key == k } ?: Blue
}

object Ui {
    val surface = Color.White
    val ok = Color(0xFF12805C)
    val warn = Color(0xFFA16207)
    val danger = Color(0xFFD13D45)
    val badge = Color(0xFFE5484D)
    val formError = Color(0xFFCC3333)
}

val LocalPalette = staticCompositionLocalOf { Palettes.Blue }

/** .card / .group / .b : surface + 1px line border + soft accent shadow, 10dp radius */
fun Modifier.card(p: AppPalette, radius: Dp = 10.dp): Modifier {
    val s = RoundedCornerShape(radius)
    return this
        .shadow(4.dp, s, ambientColor = p.accent.copy(alpha = 0.10f), spotColor = p.accent.copy(alpha = 0.10f))
        .background(Ui.surface, s)
        .border(1.dp, p.line, s)
}
