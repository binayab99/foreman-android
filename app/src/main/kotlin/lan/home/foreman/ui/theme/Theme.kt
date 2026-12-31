package lan.home.foreman.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowCompat
import lan.home.foreman.Prefs

/** Android offers the wallpaper's colours from version 12 on. */
val wallpaperColors = Build.VERSION.SDK_INT >= 31

@Composable
fun SiloTheme(prefs: Prefs, content: @Composable () -> Unit) {
    val context = LocalContext.current; val view = LocalView.current
    val light = when (prefs.theme) { "light" -> true; "dark" -> false; else -> !isSystemInDarkTheme() }
    val scheme = remember(light, prefs.wallpaper, LocalConfiguration.current) {
        if (prefs.wallpaper && wallpaperColors) (if (light) dynamicLightColorScheme(context) else dynamicDarkColorScheme(context)) else if (light) SiloLight else SiloDark
    }
    if (Palette.scheme !== scheme) Palette.scheme = scheme
    if (Palette.light != light) Palette.light = light
    val canvas = SiloCanvas.toArgb()
    if (!view.isInEditMode) SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        window.setBackgroundDrawable(canvas.toDrawable())
        WindowCompat.getInsetsController(window, view).apply { isAppearanceLightStatusBars = light; isAppearanceLightNavigationBars = light }
    }
    MaterialExpressiveTheme(colorScheme = scheme, motionScheme = MotionScheme.expressive(), typography = SiloTypography, shapes = SiloShapes, content = content)
}
