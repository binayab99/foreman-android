package lan.home.foreman.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** Silo's own look: its blue on near black. */
internal val SiloDark = darkColorScheme(
    primary = Color(0xFFA6CBFF), onPrimary = Color(0xFF08305F), primaryContainer = Color(0xFF1D3859), onPrimaryContainer = Color(0xFFD6E6FF),
    secondary = Color(0xFFBCC7DB), onSecondary = Color(0xFF263141), secondaryContainer = Color(0xFF333F52), onSecondaryContainer = Color(0xFFDAE4F8),
    tertiary = Color(0xFFC2A9FF), onTertiary = Color(0xFF38205F), tertiaryContainer = Color(0xFF44336A), onTertiaryContainer = Color(0xFFEADDFF),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005), errorContainer = Color(0xFF8C1D18), onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF060608), onBackground = Color(0xFFEDEDED), surface = Color(0xFF060608), onSurface = Color(0xFFEDEDED),
    surfaceVariant = Color(0xFF24242A), onSurfaceVariant = Color(0xFFB9B9C1),
    surfaceDim = Color(0xFF060608), surfaceBright = Color(0xFF2C2C33), surfaceContainerLowest = Color(0xFF000000), surfaceContainerLow = Color(0xFF141417),
    surfaceContainer = Color(0xFF1C1C20), surfaceContainerHigh = Color(0xFF24242A), surfaceContainerHighest = Color(0xFF2C2C33),
    outline = Color(0xFF7A7A84), outlineVariant = Color(0xFF3A3A42),
    inverseSurface = Color(0xFFEDEDED), inverseOnSurface = Color(0xFF1C1C20), inversePrimary = Color(0xFF285EA3), scrim = Color.Black, surfaceTint = Color.Transparent,
)

/** The same look by day. */
internal val SiloLight = lightColorScheme(
    primary = Color(0xFF285EA3), onPrimary = Color.White, primaryContainer = Color(0xFFD6E6FF), onPrimaryContainer = Color(0xFF0B2E57),
    secondary = Color(0xFF535F72), onSecondary = Color.White, secondaryContainer = Color(0xFFD8E2F5), onSecondaryContainer = Color(0xFF1E2A3B),
    tertiary = Color(0xFF6A49B0), onTertiary = Color.White, tertiaryContainer = Color(0xFFEADDFF), onTertiaryContainer = Color(0xFF2B1259),
    error = Color(0xFFBA1A1A), onError = Color.White, errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF6E0A0A),
    background = Color(0xFFF1F2F7), onBackground = Color(0xFF1A1B20), surface = Color(0xFFF8F9FD), onSurface = Color(0xFF1A1B20),
    surfaceVariant = Color(0xFFE1E3EB), onSurfaceVariant = Color(0xFF494B55),
    surfaceDim = Color(0xFFD9DAE1), surfaceBright = Color.White, surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF5F6FA),
    surfaceContainer = Color(0xFFF1F2F7), surfaceContainerHigh = Color(0xFFE9EAF1), surfaceContainerHighest = Color(0xFFE3E5EC),
    outline = Color(0xFF747680), outlineVariant = Color(0xFFC5C7D0),
    inverseSurface = Color(0xFF2F3036), inverseOnSurface = Color(0xFFF1F0F7), inversePrimary = Color(0xFFA6CBFF), scrim = Color.Black, surfaceTint = Color.Transparent,
)

/**
 * The colours in use, set by [SiloTheme]. Everything below reads them when it is drawn, so a colour from here must not be
 * kept in a top-level value or in loaded data: use [Accent] there.
 */
internal object Palette {
    var scheme: ColorScheme by mutableStateOf(SiloDark)
    var light by mutableStateOf(false)
    fun pick(dark: Long, day: Long) = Color(if (light) day else dark)
}

val SiloOnSurface get() = Palette.scheme.onSurface
val SiloSecondaryText get() = Palette.scheme.onSurface.copy(alpha = if (Palette.light) 0.70f else 0.60f)
/** For removing and other things that cannot be undone. */
val SiloDestructive get() = Palette.pick(0xFFEF4444, 0xFFBA1A1A)

/** The page, and the groups of rows on it: lighter than the page in both themes, as Material 3 Expressive has it. */
val SiloCanvas get() = if (Palette.light) Palette.scheme.surfaceContainer else Palette.scheme.surface
val SiloCard get() = if (Palette.light) Palette.scheme.surfaceBright else Palette.scheme.surfaceContainer

/** What tells kinds of pages and states apart. The first two come from the theme, so they follow the wallpaper; the rest mean something and stay. */
object SiloAccent {
    val Blue get() = Palette.scheme.primary
    val Violet get() = Palette.scheme.tertiary
    val Mint get() = Palette.pick(0xFF79D9C5, 0xFF006B5B)
    val Amber get() = Palette.pick(0xFFFFBE78, 0xFF8A5100)
    val Rose get() = Palette.pick(0xFFFF9DBA, 0xFFA5305C)
    val Red get() = Palette.scheme.error
}

/** An accent by name, for lists that outlive a change of theme. */
enum class Accent {
    Blue, Violet, Mint, Amber, Rose, Red, Quiet;
    val color: Color get() = when (this) {
        Blue -> SiloAccent.Blue; Violet -> SiloAccent.Violet; Mint -> SiloAccent.Mint; Amber -> SiloAccent.Amber; Rose -> SiloAccent.Rose; Red -> SiloAccent.Red
        Quiet -> TheatreGlassColors.SecondaryText
    }
}

/** Text and small marks of the settings lists. */
object TheatreGlassColors {
    val PrimaryText get() = Palette.scheme.onSurface
    val SecondaryText get() = Palette.scheme.onSurface.copy(alpha = 0.76f)
    val TertiaryText get() = Palette.scheme.onSurface.copy(alpha = 0.68f)
    val CustomBadgeBackground get() = Palette.scheme.onSurface.copy(alpha = 0.11f)
    val Danger get() = Palette.pick(0xFFFF453A, 0xFFC62828)
    val Warning get() = Palette.pick(0xFFFF9F0A, 0xFFB26200)
}
