package lan.home.foreman

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import lan.home.foreman.ui.theme.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/** Everything that is written can be read, at night and by day. */
class LookTest {
    @After fun back() { Palette.scheme = SiloDark; Palette.light = false }

    private fun contrast(text: Color, on: Color): Float {
        val a = text.compositeOver(on).luminance(); val b = on.luminance()
        return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
    }

    @Test fun readable() {
        for (light in listOf(false, true)) {
            Palette.light = light; Palette.scheme = if (light) SiloLight else SiloDark; val s = Palette.scheme
            fun check(name: String, text: Color, on: Color, least: Float = 4.5f) = contrast(text, on).let { assertTrue("light=$light $name $it", it >= least) }
            for ((where, on) in listOf("page" to SiloCanvas, "card" to SiloCard)) {
                check("text on $where", SiloOnSurface, on, 7f); check("second on $where", TheatreGlassColors.SecondaryText, on); check("third on $where", TheatreGlassColors.TertiaryText, on)
                check("quiet on $where", SiloSecondaryText, on); check("remove on $where", SiloDestructive, on)
                Accent.entries.forEach { check("$it on $where", it.color, on) }
            }
            // A button row and a banner are tinted with the colour of their own text.
            Accent.entries.forEach { check("$it on its tint", it.color, it.color.copy(alpha = 0.16f).compositeOver(SiloCard)) }
            listOf(Triple("primary", s.onPrimary, s.primary), Triple("primary container", s.onPrimaryContainer, s.primaryContainer), Triple("secondary container", s.onSecondaryContainer, s.secondaryContainer),
                Triple("tertiary container", s.onTertiaryContainer, s.tertiaryContainer), Triple("error", s.onError, s.error), Triple("error container", s.onErrorContainer, s.errorContainer), Triple("snack", s.inverseOnSurface, s.inverseSurface),
                Triple("choices", s.onSurfaceVariant, s.surfaceContainerHighest)).forEach { (n, text, on) -> check(n, text, on) }
            check("outline", s.outline, SiloCard, 3f)
        }
    }

    /** What is kept in lists follows a change of theme. */
    @Test fun accentsFollowTheTheme() {
        val area = lan.home.foreman.ui.areas.first().second.first(); val night = area.tint.color
        Palette.light = true; Palette.scheme = SiloLight
        assertNotEquals(night, area.tint.color)
    }
}
