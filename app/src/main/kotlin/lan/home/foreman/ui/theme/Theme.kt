package lan.home.foreman.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import lan.home.foreman.ui.components.MenuPressHost
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.MaterialExpressiveTheme

// iOS pins .preferredColorScheme(.dark) in ContentView.swift, so Android matches by
// always emitting the Plezy OLED scheme regardless of system or preference toggles.
private val SiloDarkColorScheme = darkColorScheme(
    primary = SiloAccent.Blue,
    onPrimary = Color(0xFF08305F),
    primaryContainer = Color(0xFF1D3859),
    onPrimaryContainer = Color(0xFFD6E6FF),
    secondary = Color(0xFFBCC7DB),
    onSecondary = Color(0xFF263141),
    secondaryContainer = Color(0xFF333F52),
    onSecondaryContainer = Color(0xFFDAE4F8),
    tertiary = SiloAccent.Violet,
    onTertiary = Color(0xFF38205F),
    tertiaryContainer = Color(0xFF44336A),
    onTertiaryContainer = Color(0xFFEADDFF),
    error = SiloAccent.Red,
    onError = Color(0xFF690005),
    errorContainer = ErrorRedContainer,
    onErrorContainer = OnErrorContainer,
    background = SiloPageBackground,
    onBackground = SiloOnSurface,
    surface = SiloSurface,
    onSurface = SiloOnSurface,
    surfaceVariant = SiloSurfaceVariant,
    onSurfaceVariant = SiloSecondaryText,
    // `darkColorScheme` leaves the container ladder on M3's purple-tinted
    // baseline, so anything reaching for `surfaceContainer*` used to land off
    // the Silo palette entirely (the cast bars did, and the settings cards
    // avoided the roles by borrowing `primaryContainer`). Populated so the
    // roles mean what they say.
    surfaceContainerLowest = SiloSurfaceContainerLowest,
    surfaceContainerLow = SiloSurfaceContainerLow,
    surfaceContainer = SiloSurfaceContainer,
    surfaceContainerHigh = SiloSurfaceContainerHigh,
    surfaceContainerHighest = SiloSurfaceContainerHighest,
    surfaceDim = SiloSurfaceDim,
    surfaceBright = SiloSurfaceBright,
    outline = SiloOutline,
    outlineVariant = SiloOutline,
    inverseSurface = SiloOnSurface,
    inverseOnSurface = SiloBackground,
    inversePrimary = SiloBackground,
    scrim = SiloOverlay,
    surfaceTint = Color.Transparent,
)

@Composable
fun SiloTheme(
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
        }
    }

    MaterialExpressiveTheme(
        colorScheme = SiloDarkColorScheme,
        motionScheme = MotionScheme.expressive(),
        typography = SiloTypography,
        shapes = SiloShapes,
    ) {
        MenuPressHost(content)
    }
}
