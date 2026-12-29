package lan.home.foreman.ui.theme

import androidx.annotation.StringRes
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import lan.home.foreman.R as CommonR
import kotlin.math.abs

/**
 * Shared visual tokens for the Theatre Glass & Inline Controls settings
 * redesign across Android Phone, Tablet, and Android TV.
 */
object TheatreGlassColors {
    /** Deep cinema canvas (`#060608`). */
    val Canvas = Color(0xFF060608)

    /** Single-layer dark translucent glass group surface (`rgba(255,255,255,0.045)`). */
    val Glass = Color.White.copy(alpha = 0.045f)

    /** Subtle glass hover/pressed tint. */
    val GlassPressed = Color.White.copy(alpha = 0.075f)

    /** Crisp glass border (`rgba(255,255,255,0.068)`). */
    val GlassBorder = Color.White.copy(alpha = 0.068f)

    /** 1dp top specular hairline (`rgba(255,255,255,0.09)`). */
    val TopSpecular = Color.White.copy(alpha = 0.09f)

    /** Internal row divider inside a glass group (`rgba(255,255,255,0.06)`). */
    val Divider = Color.White.copy(alpha = 0.06f)

    /** Primary settings text (`#F4F4F7`). */
    val PrimaryText = Color(0xFFF4F4F7)

    /** Secondary settings text (`rgba(244,244,247,0.76)`). */
    val SecondaryText = Color(0xFFF4F4F7).copy(alpha = 0.76f)

    /** Muted/tertiary text (`rgba(244,244,247,0.68)`). */
    val TertiaryText = Color(0xFFF4F4F7).copy(alpha = 0.68f)

    /** Unified green switch track when ON (`#30D158`) — Phone, Tablet, and TV. */
    val SwitchOn = Color(0xFF30D158)

    /** Neutral dark switch track when OFF on dark glass. */
    val SwitchOff = Color.White.copy(alpha = 0.16f)

    /** Neutral dark switch track when OFF on a focused white TV platter. */
    val SwitchOffOnFocusedPlatter = Color(0xFF060608).copy(alpha = 0.24f)

    /** Destructive / danger action color (`#FF453A`). */
    val Danger = Color(0xFFFF453A)

    /** Warning / caution banner accent. */
    val Warning = Color(0xFFFF9F0A)

    /** Inline segmented pill container track. */
    val PillTrack = Color.White.copy(alpha = 0.06f)

    /** Inline segmented pill selected fill on dark glass. */
    val PillSelected = Color.White.copy(alpha = 0.18f)

    /** Subtle `Custom` device-override badge background. */
    val CustomBadgeBackground = Color.White.copy(alpha = 0.11f)

    /** Android TV single-layer resting row glass fill. */
    val TvRowResting = Color.White.copy(alpha = 0.036f)

    /** Android TV focused row platter (`#F4F4F7`). */
    val TvRowFocused = Color(0xFFF4F4F7)

    /** Text color on the focused Android TV platter. */
    val TvRowFocusedContent = Color(0xFF060608)

    /** Selected left-rail category surface (Tablet & TV). */
    val RailSelected = Color.White.copy(alpha = 0.10f)
}

