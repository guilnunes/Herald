// Brander :: herald (Scriptorium Catalog family). Built with Armature engine 1.3.0. Generated, do not edit.
package digital.brander.theme.herald

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Roles that Material 3 has no slot for. Read with ArmatureTheme.extra */
@Immutable
data class ArmatureExtraColors(
    val background: Color,
    val foreground: Color,
    val card: Color,
    val cardForeground: Color,
    val popover: Color,
    val popoverForeground: Color,
    val primary: Color,
    val primaryForeground: Color,
    val secondary: Color,
    val secondaryForeground: Color,
    val muted: Color,
    val mutedForeground: Color,
    val accent: Color,
    val accentForeground: Color,
    val destructive: Color,
    val destructiveForeground: Color,
    val border: Color,
    val input: Color,
    val ring: Color,
    val highlight: Color,
)

val ArmatureLightExtra = ArmatureExtraColors(
    background = Color(0xFFF2E8CC),
    foreground = Color(0xFF161922),
    card = Color(0xFFFBF7EA),
    cardForeground = Color(0xFF161922),
    popover = Color(0xFFFBF7EA),
    popoverForeground = Color(0xFF161922),
    primary = Color(0xFF1E467F),
    primaryForeground = Color(0xFFFBF7EA),
    secondary = Color(0xFFE7D8AE),
    secondaryForeground = Color(0xFF222632),
    muted = Color(0xFFE7D8AE),
    mutedForeground = Color(0xFF454B5A),
    accent = Color(0xFFF3E5BF),
    accentForeground = Color(0xFF161922),
    destructive = Color(0xFF931F19),
    destructiveForeground = Color(0xFFFBF7EA),
    border = Color(0xFFCDB57C),
    input = Color(0xFF5B6070),
    ring = Color(0xFF1E467F),
    highlight = Color(0xFF7C6322),
)
val ArmatureDarkExtra = ArmatureExtraColors(
    background = Color(0xFF1D1813),
    foreground = Color(0xFFF2E8CC),
    card = Color(0xFF2A221B),
    cardForeground = Color(0xFFF2E8CC),
    popover = Color(0xFF3A3026),
    popoverForeground = Color(0xFFF2E8CC),
    primary = Color(0xFF9DBCEA),
    primaryForeground = Color(0xFF120F0B),
    secondary = Color(0xFF3A3026),
    secondaryForeground = Color(0xFFF2E8CC),
    muted = Color(0xFF2A221B),
    mutedForeground = Color(0xFFB8A57E),
    accent = Color(0xFF3A2F1C),
    accentForeground = Color(0xFFDEC175),
    destructive = Color(0xFFF0A391),
    destructiveForeground = Color(0xFF120F0B),
    border = Color(0xFF56473A),
    input = Color(0xFFB8A57E),
    ring = Color(0xFF9DBCEA),
    highlight = Color(0xFFDEC175),
)

val ArmatureLightScheme = lightColorScheme(
    background = Color(0xFFF2E8CC),
    onBackground = Color(0xFF161922),
    surfaceContainerLow = Color(0xFFFBF7EA),
    onSurface = Color(0xFF161922),
    surfaceContainerHigh = Color(0xFFFBF7EA),
    primary = Color(0xFF1E467F),
    onPrimary = Color(0xFFFBF7EA),
    secondaryContainer = Color(0xFFE7D8AE),
    onSecondaryContainer = Color(0xFF222632),
    surfaceVariant = Color(0xFFE7D8AE),
    onSurfaceVariant = Color(0xFF454B5A),
    tertiaryContainer = Color(0xFFF3E5BF),
    onTertiaryContainer = Color(0xFF161922),
    error = Color(0xFF931F19),
    onError = Color(0xFFFBF7EA),
    outlineVariant = Color(0xFFCDB57C),
    outline = Color(0xFF5B6070),
    secondary = Color(0xFF1E467F),
    tertiary = Color(0xFF7C6322),
    surface = Color(0xFFF2E8CC),
    surfaceBright = Color(0xFFFBF7EA),
    surfaceDim = Color(0xFFE7D8AE),
    surfaceContainerLowest = Color(0xFFFBF7EA),
    surfaceContainer = Color(0xFFFBF7EA),
    surfaceContainerHighest = Color(0xFFE7D8AE),
    primaryContainer = Color(0xFFF3E5BF),
    onPrimaryContainer = Color(0xFF161922),
    onSecondary = Color(0xFFFBF7EA),
    onTertiary = Color(0xFFF2E8CC),
    inverseSurface = Color(0xFF161922),
    inverseOnSurface = Color(0xFFF2E8CC),
)
val ArmatureDarkScheme = darkColorScheme(
    background = Color(0xFF1D1813),
    onBackground = Color(0xFFF2E8CC),
    surfaceContainerLow = Color(0xFF2A221B),
    onSurface = Color(0xFFF2E8CC),
    surfaceContainerHigh = Color(0xFF3A3026),
    primary = Color(0xFF9DBCEA),
    onPrimary = Color(0xFF120F0B),
    secondaryContainer = Color(0xFF3A3026),
    onSecondaryContainer = Color(0xFFF2E8CC),
    surfaceVariant = Color(0xFF2A221B),
    onSurfaceVariant = Color(0xFFB8A57E),
    tertiaryContainer = Color(0xFF3A2F1C),
    onTertiaryContainer = Color(0xFFDEC175),
    error = Color(0xFFF0A391),
    onError = Color(0xFF120F0B),
    outlineVariant = Color(0xFF56473A),
    outline = Color(0xFFB8A57E),
    secondary = Color(0xFF9DBCEA),
    tertiary = Color(0xFFDEC175),
    surface = Color(0xFF1D1813),
    surfaceBright = Color(0xFF2A221B),
    surfaceDim = Color(0xFF2A221B),
    surfaceContainerLowest = Color(0xFF2A221B),
    surfaceContainer = Color(0xFF2A221B),
    surfaceContainerHighest = Color(0xFF2A221B),
    primaryContainer = Color(0xFF3A2F1C),
    onPrimaryContainer = Color(0xFFDEC175),
    onSecondary = Color(0xFF120F0B),
    onTertiary = Color(0xFF1D1813),
    inverseSurface = Color(0xFFF2E8CC),
    inverseOnSurface = Color(0xFF1D1813),
)

object ArmatureDimens {
    val space0 = 0.dp
    val space1 = 4.dp
    val space2 = 8.dp
    val space3 = 12.dp
    val space4 = 16.dp
    val space5 = 20.dp
    val space6 = 24.dp
    val space8 = 32.dp
    val space10 = 40.dp
    val space12 = 48.dp
    val space16 = 64.dp
    val space20 = 80.dp
    val touchMin = 48.dp
    val touch = 56.dp
    val focusWidth = 3.dp
    val radiusComponent = 4.dp
    val radiusContainer = 8.dp
}

/** Sizes in sp so they follow the user's system font scale. Font families are wired in the app module (res/font). */
object ArmatureTypeScale {
    val caption = 14.sp
    val label = 16.sp
    val body = 18.sp
    val bodyLg = 20.sp
    val titleSm = 22.sp
    val title = 28.sp
    val headline = 35.sp
    val display = 44.sp
    val displayLg = 55.sp
}

/**
 * Material 3 typography from the type scale. Pass the app's bundled font families.
 * Display and headline styles use the display face only from the title size up.
 */
fun armatureTypography(
    display: FontFamily,
    ui: FontFamily,
): Typography {
    val s = ArmatureTypeScale
    fun style(f: FontFamily, size: androidx.compose.ui.unit.TextUnit, lh: Float, w: FontWeight = FontWeight.Normal) =
        TextStyle(fontFamily = f, fontWeight = w, fontSize = size, lineHeight = size * lh)
    return Typography(
        displayLarge = style(display, s.displayLg, 1.2f, FontWeight.SemiBold),
        displayMedium = style(display, s.display, 1.2f, FontWeight.SemiBold),
        displaySmall = style(display, s.headline, 1.2f, FontWeight.Medium),
        headlineLarge = style(display, s.headline, 1.2f, FontWeight.Medium),
        headlineMedium = style(display, s.title, 1.2f, FontWeight.Medium),
        headlineSmall = style(ui, s.titleSm, 1.35f, FontWeight.Bold),
        titleLarge = style(ui, s.titleSm, 1.35f, FontWeight.Bold),
        titleMedium = style(ui, s.bodyLg, 1.35f, FontWeight.SemiBold),
        titleSmall = style(ui, s.label, 1.35f, FontWeight.SemiBold),
        bodyLarge = style(ui, s.bodyLg, 1.55f),
        bodyMedium = style(ui, s.body, 1.55f),
        bodySmall = style(ui, s.label, 1.55f),
        labelLarge = style(ui, s.label, 1.35f, FontWeight.SemiBold),
        labelMedium = style(ui, s.caption, 1.35f, FontWeight.SemiBold),
        labelSmall = style(ui, s.caption, 1.35f),
    )
}

/** Long-form reading style (notes, articles, transcripts). */
fun armatureReadingStyle(reading: FontFamily) =
    TextStyle(fontFamily = reading, fontSize = ArmatureTypeScale.bodyLg, lineHeight = ArmatureTypeScale.bodyLg * 1.7f)

val ArmatureShapes = Shapes(
    extraSmall = RoundedCornerShape(ArmatureDimens.radiusComponent),
    small = RoundedCornerShape(ArmatureDimens.radiusComponent),
    medium = RoundedCornerShape(ArmatureDimens.radiusContainer),
    large = RoundedCornerShape(ArmatureDimens.radiusContainer),
)

val LocalArmatureExtra = staticCompositionLocalOf { ArmatureLightExtra }

object ArmatureTheme {
    /** Family policy: "never". The palette is the identity. Android wallpaper colors would erase the manila and tincture system. Dark theme, font scale, contrast level and reduced motion from the OS are still always honored. */
    const val DYNAMIC_COLOR_POLICY = "never"
    val extra: ArmatureExtraColors @Composable get() = LocalArmatureExtra.current
}

@Composable
fun ArmatureTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    /** User setting. Ignored when the family policy is "never". */
    useWallpaperColors: Boolean = false,
    typography: Typography = Typography(),
    content: @Composable () -> Unit,
) {
    val allowDynamic = false
    val scheme = when {
        allowDynamic && darkTheme -> dynamicDarkColorScheme(LocalContext.current)
        allowDynamic -> dynamicLightColorScheme(LocalContext.current)
        darkTheme -> ArmatureDarkScheme
        else -> ArmatureLightScheme
    }
    CompositionLocalProvider(LocalArmatureExtra provides if (darkTheme) ArmatureDarkExtra else ArmatureLightExtra) {
        MaterialTheme(colorScheme = scheme, typography = typography, shapes = ArmatureShapes, content = content)
    }
}
