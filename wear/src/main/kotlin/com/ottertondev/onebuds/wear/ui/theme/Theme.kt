package com.ottertondev.onebuds.wear.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.MaterialTheme

/**
 * A dark, high-contrast scheme. Watches are read at a glance and mostly outdoors
 * or in bed, so the palette avoids mid-greys for text.
 */
private val Scheme = androidx.wear.compose.material3.ColorScheme(
    primary = Color(0xFF9BD4FF),
    onPrimary = Color(0xFF00344F),
    secondary = Color(0xFFB6CBE0),
    onSecondary = Color(0xFF20323F),
    background = Color(0xFF000000),
    onBackground = Color(0xFFEAF1F7),
    surfaceContainer = Color(0xFF101518),
    onSurface = Color(0xFFEAF1F7),
    onSurfaceVariant = Color(0xFFA9B7C1),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

@Composable
fun OneBudsTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
