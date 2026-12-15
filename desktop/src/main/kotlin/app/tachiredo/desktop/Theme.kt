package app.tachiredo.desktop

import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** A dark reading room: near-black with a warm gold, the covers carry the colour. */
internal val colors = darkColorScheme(
    primary = Color(0xFFE8C77F),
    onPrimary = Color(0xFF2B1F00),
    primaryContainer = Color(0xFF3A2F14),
    onPrimaryContainer = Color(0xFFF4DDA6),
    secondary = Color(0xFFC9BFA8),
    tertiary = Color(0xFF9DB4FF),
    background = Color(0xFF0C0B10),
    onBackground = Color(0xFFEAE6DD),
    surface = Color(0xFF0C0B10),
    onSurface = Color(0xFFEAE6DD),
    onSurfaceVariant = Color(0xFFB4AEA2),
    surfaceContainerLowest = Color(0xFF08070B),
    surfaceContainerLow = Color(0xFF121116),
    surfaceContainer = Color(0xFF17151B),
    surfaceContainerHigh = Color(0xFF1E1C24),
    surfaceContainerHighest = Color(0xFF26232C),
    outlineVariant = Color(0xFF38343F),
)

internal val typography = Typography(
    headlineLarge = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
)
