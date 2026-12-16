package app.tachiredo.desktop

import androidx.compose.material3.Typography
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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

/** The accent the user picked, kept in a small file; every colour that was gold follows it. */
internal object Accent {
    val choices = linkedMapOf(
        "Gold" to Color(0xFFE8C77F), "Teal" to Color(0xFF7FD6C8), "Rose" to Color(0xFFF0A3B5),
        "Sky" to Color(0xFF8FC1FF), "Lavender" to Color(0xFFC3A7F5),
    )
    val backgrounds = linkedMapOf(
        "Night" to Color(0xFF0C0B10), "Graphite" to Color(0xFF16181C), "Navy" to Color(0xFF0A1020),
        "Forest" to Color(0xFF0A120E), "Plum" to Color(0xFF130B16),
    )
    private val file get() = java.io.File(Store.dataDir(), "accent.txt")
    var name by androidx.compose.runtime.mutableStateOf(runCatching { file.readText().trim() }.getOrDefault("Gold").takeIf { it in choices } ?: "Gold")
        private set

    fun pick(value: String) { name = value; runCatching { file.parentFile.mkdirs(); file.writeText(value) } }

    /** White cards on a soft grey with one red: the default look. The dark ones are under Settings, Appearance. */
    val paper: Boolean get() = !Options.amoled && Options["look", "Paper"] == "Paper"

    private val light = androidx.compose.material3.lightColorScheme(
        primary = Color(0xFFC91F25), onPrimary = Color.White,
        primaryContainer = Color(0xFFFCE3E3), onPrimaryContainer = Color(0xFF7D0D11),
        secondary = Color(0xFF4A464E), onSecondary = Color.White,
        secondaryContainer = Color(0xFFEDEBED), onSecondaryContainer = Color(0xFF17151A),
        tertiary = Color(0xFF17151A), onTertiary = Color.White,
        background = Color(0xFFEBE9EA), onBackground = Color(0xFF17151A),
        surface = Color.White, onSurface = Color(0xFF17151A),
        surfaceVariant = Color(0xFFF1EFF1), onSurfaceVariant = Color(0xFF5F5B63),
        surfaceContainerLowest = Color(0xFFE2E0E1), surfaceContainerLow = Color(0xFFF7F6F7),
        surfaceContainer = Color(0xFFF1EFF1), surfaceContainerHigh = Color(0xFFFAF9FA),
        surfaceContainerHighest = Color.White,
        outline = Color(0xFF8B868F), outlineVariant = Color(0xFFDDDADF),
    )

    fun scheme(reading: Boolean = false): androidx.compose.material3.ColorScheme {
        if (paper && !reading) return light
        val c = choices.getValue(name)
        val base = backgrounds[Options["look", "Paper"]] ?: colors.background
        fun step(f: Float) = androidx.compose.ui.graphics.lerp(base, Color.White, f)
        return colors.copy(
            background = if (Options.amoled) Color.Black else base,
            surface = if (Options.amoled) Color.Black else base,
            surfaceContainerLowest = androidx.compose.ui.graphics.lerp(base, Color.Black, 0.3f),
            surfaceContainerLow = step(0.03f),
            surfaceContainer = step(0.05f),
            surfaceContainerHigh = step(0.08f),
            surfaceContainerHighest = step(0.11f),
            primary = c,
            primaryContainer = androidx.compose.ui.graphics.lerp(Color(0xFF0C0B10), c, 0.22f),
            onPrimaryContainer = androidx.compose.ui.graphics.lerp(c, Color.White, 0.35f),
        )
    }
}
