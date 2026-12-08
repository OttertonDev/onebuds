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
    val PrimaryBlue = Color(0xFF377AFF)
    val SurfaceCard = Color(0xFF2E2E2E)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFB8B8BF)
    val SpinnerBlue = Color(0xFF0481FF)
    val SpinnerGreen = Color(0xFF00D593)
}

val RobotoFontFamily = FontFamily(
    Font(
        resId = R.font.roboto,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(400),
            FontVariation.width(100f),
        ),
    ),
    Font(
        resId = R.font.roboto,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(500),
            FontVariation.width(100f),
        ),
    ),
    Font(
        resId = R.font.roboto,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(600),
            FontVariation.width(100f),
        ),
    ),
    Font(
        resId = R.font.roboto,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(700),
            FontVariation.width(100f),
        ),
    ),
)

private val OneBudsTypography = Typography(
    defaultFontFamily = RobotoFontFamily,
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
