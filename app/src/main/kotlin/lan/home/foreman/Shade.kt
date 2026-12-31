package lan.home.foreman

import android.app.Activity
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.RemoteViews
import android.window.SplashScreenView
import androidx.core.view.WindowCompat
import lan.home.foreman.ui.theme.Palette
import lan.home.foreman.ui.theme.wallpaperColors

/** The colours of what Android draws for the app, the widget and the opening screen, by what is chosen under Appearance. */
enum class Shade(val style: Int, val bg: Int, val cell: Int, val text: Int, val quiet: Int, val mint: Int, val amber: Int, val red: Int, val off: Int) {
    Dark(R.style.AppTheme, R.drawable.widget_bg_dark, R.drawable.widget_cell_dark, R.color.dark_text, R.color.dark_quiet, R.color.dark_mint, R.color.dark_amber, R.color.dark_red, R.color.dark_off),
    Light(R.style.AppTheme_light, R.drawable.widget_bg_light, R.drawable.widget_cell_light, R.color.light_text, R.color.light_quiet, R.color.light_mint, R.color.light_amber, R.color.light_red, R.color.light_off),
    Auto(R.style.AppTheme_auto, R.drawable.widget_bg_auto, R.drawable.widget_cell_auto, R.color.auto_text, R.color.auto_quiet, R.color.auto_mint, R.color.auto_amber, R.color.auto_red, R.color.auto_off),
    Walldark(R.style.AppTheme_walldark, R.drawable.widget_bg_walldark, R.drawable.widget_cell_walldark, R.color.walldark_text, R.color.walldark_quiet, R.color.walldark_mint, R.color.walldark_amber, R.color.walldark_red, R.color.walldark_off),
    Walllight(R.style.AppTheme_walllight, R.drawable.widget_bg_walllight, R.drawable.widget_cell_walllight, R.color.walllight_text, R.color.walllight_quiet, R.color.walllight_mint, R.color.walllight_amber, R.color.walllight_red, R.color.walllight_off),
    Wallauto(R.style.AppTheme_wallauto, R.drawable.widget_bg_wallauto, R.drawable.widget_cell_wallauto, R.color.wallauto_text, R.color.wallauto_quiet, R.color.wallauto_mint, R.color.wallauto_amber, R.color.wallauto_red, R.color.wallauto_off);

    companion object {
        fun of(theme: String, wallpaper: Boolean) = when (theme) {
            "light" -> if (wallpaper) Walllight else Light
            "dark" -> if (wallpaper) Walldark else Dark
            else -> if (wallpaper) Wallauto else Auto
        }
        fun of(p: Prefs) = of(p.theme, p.wallpaper && wallpaperColors)

        /** Android 12 and later draw the opening screen this way from the next start on. Before that it is always dark. */
        fun opening(a: Activity, p: Prefs) { if (Build.VERSION.SDK_INT >= 31) a.splashScreen.setSplashScreenTheme(of(p).style) }

        /**
         * From the opening screen straight to the first page. Android's own way of closing it can show black in between, which stands out when the theme is light.
         * An app that closes it itself gets a copy laid over its page, so that copy is kept from being seen.
         */
        fun close(a: Activity) {
            if (Build.VERSION.SDK_INT < 31) return
            (a.window.decorView as? ViewGroup)?.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
                override fun onChildViewAdded(parent: View?, child: View?) { if (child is SplashScreenView) child.alpha = 0f }
                override fun onChildViewRemoved(parent: View?, child: View?) = Unit
            })
            a.splashScreen.setOnExitAnimationListener {
                it.remove()
                // Taking it away puts the status bar's icons back to how they were before the theme was set.
                WindowCompat.getInsetsController(a.window, a.window.decorView).apply { isAppearanceLightStatusBars = Palette.light; isAppearanceLightNavigationBars = Palette.light }
            }
        }
    }
}

/** From Android 12 on the home screen looks the colour up itself, so the widget turns dark or light and follows the wallpaper at once. */
fun RemoteViews.paint(c: android.content.Context, view: Int, method: String, color: Int) =
    if (Build.VERSION.SDK_INT >= 31) setColor(view, method, color) else setInt(view, method, c.getColor(color))
