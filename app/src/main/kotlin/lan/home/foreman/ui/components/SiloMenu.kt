package lan.home.foreman.ui.components

import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lan.home.foreman.ui.theme.MenuDimens
import lan.home.foreman.ui.theme.SettingsTextStyles
import lan.home.foreman.ui.theme.SiloAccent
import lan.home.foreman.ui.theme.SiloForeground
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.clip

internal object SiloMenuColors {
    val Icon = SiloForeground.copy(alpha = 0.82f)
    val Detail = SiloForeground.copy(alpha = 0.72f)
    val Separator = Color.White.copy(alpha = 0.1f)
}

/** The app's dropdown menu: a [SiloMenuPopup] over the control that shares its parent layout. [onClosed] is as there. */
@Composable
fun SiloDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    onClosed: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val press = if (expanded) rememberMenuPress() else null
    SiloMenuPopup(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.widthIn(min = MenuDimens.minWidth),
        press = press,
        scrollState = scrollState,
        onClosed = onClosed,
        content = content,
    )
}

/**
 * One row of a [SiloDropdownMenu], laid out as in an iOS menu: a tick, a plain
 * [icon], then the label over an optional [detail] line.
 *
 * @param checked Whether the row is ticked. Null in menus whose rows are
 *   actions rather than choices, which then have no column for ticks.
 * @param showDivider Draws a hairline above this row, to separate groups.
 * @param alignWithChoices Keeps the tick's column, for an action below rows that have ticks.
 * @param iconWidth Room for the icon. Raise it to line the labels up under a header's title.
 */
@Composable
fun SiloMenuItem(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    detail: String? = null,
    checked: Boolean? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    navigates: Boolean = false,
    showDivider: Boolean = false,
    alignWithChoices: Boolean = checked != null,
    iconWidth: Dp = 24.dp,
) {
    if (showDivider) SiloMenuDivider()
    val color = if (destructive) SiloAccent.Red else SiloForeground
    val role = if (checked == null) Role.Button else Role.RadioButton
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(if (checked == true) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(enabled = enabled, role = role, onClick = onClick)
            .semantics { if (checked != null) selected = checked }
            .heightIn(min = MenuDimens.rowMinHeight)
            .alpha(if (enabled) 1f else 0.38f)
            .padding(start = if (alignWithChoices) 10.dp else 14.dp, end = 14.dp)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (alignWithChoices) {
            Box(Modifier.width(30.dp), contentAlignment = Alignment.CenterStart) {
                if (checked == true) Icon(Icons.Rounded.Check, contentDescription = null, Modifier.size(20.dp), tint = color)
            }
        }
        if (icon != null) {
            Box(Modifier.width(iconWidth), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, Modifier.size(24.dp), tint = color)
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(label, style = SettingsTextStyles.menuLabel, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    color = SiloMenuColors.Detail,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (navigates) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = SiloMenuColors.Detail,
            )
        }
    }
}

/** Hairline between groups of menu rows. */
@Composable
fun SiloMenuDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = MenuDimens.rowHorizontalPadding, vertical = 4.dp)
            .fillMaxWidth()
            .height(0.75.dp)
            .background(SiloMenuColors.Separator),
    )
}
