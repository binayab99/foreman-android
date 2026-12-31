package lan.home.foreman.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Phone spacing scale. The TV app has carried a `Spacing` scale since its
 * first cut; the phone never did, so every dp lived at its use site and
 * drifted section by section. This is the phone half of that pair — roughly
 * the tvOS scale halved, which is where the iPhone values in
 * `SiloTheme.swift` already sit.
 */
object Spacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp

    /** Horizontal inset for scrolling page content. */
    val pageGutter = 16.dp
}

/**
 * Metrics for the grouped-settings surface.
 *
 * Mirrors the Apple apps' Settings (silo-apple #546): a native inset-grouped
 * list on a black ground, one-line rows with the current value trailing, a
 * title-case section header above each group and an optional footer below it.
 * Overview rows carry a graphite icon tile; sub-page rows are text only.
 *
 * Every value the settings tree needs lives here so the next visual pass has
 * one file to edit instead of literals spread across the settings files.
 */
object SettingsDimens {
    /** Page gutter for the settings list. */
    val pageGutter = Spacing.pageGutter

    /** The widest a page's content gets; wider windows centre it. */
    val pageMaxWidth = 620.dp

    /** Leading gap above the first section. */
    val pageTopPadding = Spacing.sm

    /** Trailing scroll runway so the last card clears the navigation bar. */
    val pageBottomSpacer = Spacing.xxxl

    /** Gap between two groups, header and footer included. */
    val sectionGap = 24.dp

    /** Header and footer inset, aligned with the row text inside the group. */
    val headerStartInset = Spacing.lg

    /** Gap between a section header and its group. */
    val headerBottomGap = Spacing.sm

    /** Gap between a group and its footer. */
    val footerTopGap = Spacing.sm

    /** Minimum row height on a sub-page (Apple's 52pt grouped row). */
    val rowMinHeight = 60.dp

    /** Row content insets. */
    val rowHorizontalPadding = Spacing.lg
    val rowVerticalPadding = Spacing.md

    /** Gap between a row label and a description, where a row still has one. */
    val rowLabelGap = Spacing.xxs

    /** Gap between the row text block and its trailing control. */
    val rowTrailingGap = Spacing.sm

    /**
     * Minimum gap between a row label and the trailing value sharing its line.
     * Only binds when the label is long enough to reach the value.
     */
    val rowLabelValueGap = Spacing.md

    /**
     * Cap on a trailing value's width, so a long one (a server URL) cannot
     * crush the label it sits beside. The value ellipsizes at this width; the
     * label wraps.
     */
    val rowValueMaxWidth = 190.dp

    /** Gap between the icon tile and the row label. */
    val iconTileGap = 14.dp

    /** Disclosure chevron. */
    val chevronSize = 20.dp

    /** Menu-picker indicator and the search glyph. */
    val menuIndicatorSize = 18.dp

    /** Inset for prose blocks that sit inside a card rather than on a row. */
    val proseHorizontalPadding = Spacing.lg
    val proseVerticalPadding = Spacing.md

    /** Opacity applied to a disabled row's text and controls. */
    const val disabledAlpha = 0.45f
}
