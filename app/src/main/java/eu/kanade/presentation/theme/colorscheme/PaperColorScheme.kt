package eu.kanade.presentation.theme.colorscheme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** White cards on a soft grey with one red, the same look as the PC app. */
internal object PaperColorScheme : BaseColorScheme() {

    override val darkScheme = darkColorScheme(
        primary = Color(0xFFFF6B6F),
        onPrimary = Color(0xFF3B0003),
        primaryContainer = Color(0xFF8E1317),
        onPrimaryContainer = Color(0xFFFFDAD8),
        inversePrimary = Color(0xFFC91F25),
        secondary = Color(0xFFFF6B6F),
        onSecondary = Color(0xFF3B0003),
        secondaryContainer = Color(0xFF4A1C1E),
        onSecondaryContainer = Color(0xFFFFDAD8),
        tertiary = Color(0xFFE6E1E5),
        onTertiary = Color(0xFF17151A),
        tertiaryContainer = Color(0xFF3A373D),
        onTertiaryContainer = Color(0xFFE6E1E5),
        background = Color(0xFF111013),
        onBackground = Color(0xFFF0EDF0),
        surface = Color(0xFF111013),
        onSurface = Color(0xFFF0EDF0),
        surfaceVariant = Color(0xFF29272C),
        onSurfaceVariant = Color(0xFFC6C1C9),
        surfaceTint = Color(0xFFFF6B6F),
        inverseSurface = Color(0xFFF0EDF0),
        inverseOnSurface = Color(0xFF29272C),
        outline = Color(0xFF918C95),
        outlineVariant = Color(0xFF434046),
        surfaceContainerLowest = Color(0xFF0C0B0E),
        surfaceContainerLow = Color(0xFF19181C),
        surfaceContainer = Color(0xFF1E1D21),
        surfaceContainerHigh = Color(0xFF29272C),
        surfaceContainerHighest = Color(0xFF343237),
    )

    override val lightScheme = lightColorScheme(
        primary = Color(0xFFC91F25),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFCE3E3),
        onPrimaryContainer = Color(0xFF7D0D11),
        inversePrimary = Color(0xFFFF9A9D),
        secondary = Color(0xFFC91F25),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFFCE3E3),
        onSecondaryContainer = Color(0xFF7D0D11),
        tertiary = Color(0xFF17151A),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFE2E0E1),
        onTertiaryContainer = Color(0xFF17151A),
        background = Color(0xFFEFEDEE),
        onBackground = Color(0xFF17151A),
        surface = Color(0xFFEFEDEE),
        onSurface = Color(0xFF17151A),
        surfaceVariant = Color(0xFFFFFFFF),
        onSurfaceVariant = Color(0xFF5F5B63),
        surfaceTint = Color(0xFFFFFFFF),
        inverseSurface = Color(0xFF2B282E),
        inverseOnSurface = Color(0xFFF5F2F5),
        outline = Color(0xFF8B868F),
        outlineVariant = Color(0xFFDDDADF),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFFAF9FA),
        surfaceContainer = Color.White,
        surfaceContainerHigh = Color.White,
        surfaceContainerHighest = Color.White,
    )
}
