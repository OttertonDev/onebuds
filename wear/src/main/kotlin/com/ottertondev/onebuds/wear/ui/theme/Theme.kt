package com.ottertondev.onebuds.wear.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Typography
import com.ottertondev.onebuds.wear.R

/**
 * Exact visual tokens from the OneBuds Wear OS Figma file.
 */
object OneBudsColors {
    val Background = Color(0xFF000000)
    val PrimaryBlue = Color(0xFF387AFF)
    val SurfaceCard = Color(0xFF2E2E2E)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFB8B8BF)
    val SpinnerBlue = Color(0xFF0481FF)
    val SpinnerGreen = Color(0xFF00D593)
    val MaxLevelOrange = Color(0xFFE65B17)
    val ChargingGreen = Color(0xFF30D158)
    val ForgetRed = Color(0xFFFF6B6B)
    val RingTrack = Color(0xFF595961)
    val RadioOutline = Color(0xFF8A8A91)
    val SliderDot = Color(0xFFABABAB)
    val ToggleOffTrack = Color(0xFF3A3A3C)
    val Divider = Color(0x1FFFFFFF)
    val CrownBlueDim = Color(0x80387AFF)
}

/**
 * One UI Sans APP VF, Samsung's variable brand font.
 *
 * The font exposes a single `wght` axis (100..900) with nine named instances.
 * Each entry points at the same resource and pins the axis to the instance
 * value, so Compose's weight matching picks the right face without shipping
 * nine static files.
 *
 * The font has no Thai glyphs. Compose passes the family to Android's
 * Minikin font fallback, which renders Thai runs (for example a Thai Bluetooth
 * device name) from the system Thai font, so no glyph is dropped.
 */
val OneUiSansFontFamily = FontFamily(
    Font(
        resId = R.font.one_ui_sans,
        weight = FontWeight.Thin,
        variationSettings = FontVariation.Settings(FontVariation.weight(100)),
    ),
    Font(
        resId = R.font.one_ui_sans,
        weight = FontWeight.ExtraLight,
        variationSettings = FontVariation.Settings(FontVariation.weight(200)),
    ),
    Font(
        resId = R.font.one_ui_sans,
        weight = FontWeight.Light,
        variationSettings = FontVariation.Settings(FontVariation.weight(300)),
    ),
    Font(
        resId = R.font.one_ui_sans,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        resId = R.font.one_ui_sans,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        resId = R.font.one_ui_sans,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
    Font(
        resId = R.font.one_ui_sans,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    ),
    Font(
        resId = R.font.one_ui_sans,
        weight = FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(800)),
    ),
    Font(
        resId = R.font.one_ui_sans,
        weight = FontWeight.Black,
        variationSettings = FontVariation.Settings(FontVariation.weight(900)),
    ),
)

private val OneBudsTypography = Typography(
    defaultFontFamily = OneUiSansFontFamily,
)

private val Scheme = ColorScheme(
    primary = OneBudsColors.PrimaryBlue,
    onPrimary = OneBudsColors.TextPrimary,
    secondary = OneBudsColors.SurfaceCard,
    onSecondary = OneBudsColors.TextPrimary,
    background = OneBudsColors.Background,
    onBackground = OneBudsColors.TextPrimary,
    surfaceContainer = OneBudsColors.SurfaceCard,
    onSurface = OneBudsColors.TextPrimary,
    onSurfaceVariant = OneBudsColors.TextSecondary,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

@Composable
fun OneBudsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Scheme,
        typography = OneBudsTypography,
        content = content,
    )
}
