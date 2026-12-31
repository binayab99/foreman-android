package lan.home.foreman.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle

/** Material 3's own sizes, with the emphasized styles that belong to them. */
val SiloTypography = Typography()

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
