package lan.home.foreman.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import lan.home.foreman.R

/** Roboto Flex, the font Material 3 Expressive is drawn for, cut for letters of about [size]. Scripts it lacks come from the phone's own fonts. */
@OptIn(ExperimentalTextApi::class)
private fun flex(size: Float) = FontFamily(listOf(400, 500, 700).map { w ->
    Font(R.font.roboto_flex, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w), FontVariation.Setting("opsz", size)))
})
private val Small = flex(14f)
private val Large = flex(28f)

/** Material 3's own sizes, with the emphasized styles that belong to them. */
val SiloTypography = Typography().run {
    fun TextStyle.small() = copy(fontFamily = Small)
    fun TextStyle.large() = copy(fontFamily = Large)
    Typography(
        displayLarge = displayLarge.large(),
        displayMedium = displayMedium.large(),
        displaySmall = displaySmall.large(),
        headlineLarge = headlineLarge.large(),
        headlineMedium = headlineMedium.large(),
        headlineSmall = headlineSmall.large(),
        titleLarge = titleLarge.large(),
        titleMedium = titleMedium.small(),
        titleSmall = titleSmall.small(),
        bodyLarge = bodyLarge.small(),
        bodyMedium = bodyMedium.small(),
        bodySmall = bodySmall.small(),
        labelLarge = labelLarge.small(),
        labelMedium = labelMedium.small(),
        labelSmall = labelSmall.small(),
        displayLargeEmphasized = displayLargeEmphasized.large(),
        displayMediumEmphasized = displayMediumEmphasized.large(),
        displaySmallEmphasized = displaySmallEmphasized.large(),
        headlineLargeEmphasized = headlineLargeEmphasized.large(),
        headlineMediumEmphasized = headlineMediumEmphasized.large(),
        headlineSmallEmphasized = headlineSmallEmphasized.large(),
        titleLargeEmphasized = titleLargeEmphasized.large(),
        titleMediumEmphasized = titleMediumEmphasized.small(),
        titleSmallEmphasized = titleSmallEmphasized.small(),
        bodyLargeEmphasized = bodyLargeEmphasized.small(),
        bodyMediumEmphasized = bodyMediumEmphasized.small(),
        bodySmallEmphasized = bodySmallEmphasized.small(),
        labelLargeEmphasized = labelLargeEmphasized.small(),
        labelMediumEmphasized = labelMediumEmphasized.small(),
        labelSmallEmphasized = labelSmallEmphasized.small(),
    )
}

/** Which of them the parts of a page use. */
object SettingsTextStyles {
    private val t = SiloTypography
    /** The name of the app above the sign-in. */
    val largeTitle: TextStyle = t.headlineLargeEmphasized
    val sectionHeader: TextStyle = t.titleSmallEmphasized
    val rowLabel: TextStyle = t.bodyLarge
    /** Footers, and the second line of a row. */
    val rowDescription: TextStyle = t.bodyMedium
    val rowValue: TextStyle = t.bodyLarge
    /** A number somebody came to read. */
    val number: TextStyle = t.titleMediumEmphasized
    val accountName: TextStyle = t.headlineSmallEmphasized
    val badge: TextStyle = t.labelMediumEmphasized
}
