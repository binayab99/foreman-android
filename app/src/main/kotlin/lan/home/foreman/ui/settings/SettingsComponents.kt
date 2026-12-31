package lan.home.foreman.ui.settings

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import lan.home.foreman.ui.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import lan.home.foreman.ui.components.LabelValueLine
import lan.home.foreman.ui.components.MenuLine
import lan.home.foreman.ui.components.SiloMenu
import lan.home.foreman.ui.theme.SettingsDimens
import lan.home.foreman.ui.theme.SettingsTextStyles
import lan.home.foreman.ui.theme.SiloAccent
import lan.home.foreman.ui.theme.SiloCard
import lan.home.foreman.ui.theme.SiloDestructive
import lan.home.foreman.ui.theme.TheatreGlassColors

private val IconDiameter = 42.dp

private const val IndicatorAlpha = 0.55f

/**
 * A settings group: a title-case header above the grouped rows and an
 * optional footer below them, as in the Apple apps' inset-grouped lists.
 */
@Composable
fun SettingsSection(
    title: String?,
    modifier: Modifier = Modifier,
    footer: String? = null,
    footerColor: Color = TheatreGlassColors.SecondaryText,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            SettingsSectionHeader(title)
        }
        SettingsSectionCard(content = content)
        if (!footer.isNullOrBlank()) {
            SettingsSectionFooter(footer, color = footerColor)
        }
    }
}

/** Keep the localized casing and expose section boundaries to screen readers. */
@Composable
fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = SettingsTextStyles.sectionHeader,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .semantics { heading() }
            .padding(horizontal = SettingsDimens.headerStartInset)
            .padding(bottom = SettingsDimens.headerBottomGap),
    )
}

/** Section footer: the explanation that would otherwise ride on each row. */
@Composable
fun SettingsSectionFooter(text: String, color: Color = TheatreGlassColors.SecondaryText) {
    Text(
        text = text,
        style = SettingsTextStyles.rowDescription,
        color = color,
        modifier = Modifier.padding(
            start = SettingsDimens.headerStartInset,
            end = SettingsDimens.headerStartInset,
            top = SettingsDimens.footerTopGap,
        ),
    )
}

/** The shape behind an icon. Every accent has its own, so that kinds of pages are told apart by more than their colour. */
@Composable
private fun shapeOf(tint: Color): Shape = when (tint) {
    SiloAccent.Violet -> MaterialShapes.Cookie4Sided
    SiloAccent.Mint -> MaterialShapes.Sunny
    SiloAccent.Amber -> MaterialShapes.Pentagon
    SiloAccent.Rose -> MaterialShapes.Cookie6Sided
    else -> MaterialShapes.Cookie9Sided
}.toShape()

/** Tonal shape behind a row's icon. */
@Composable
internal fun SettingsIconTile(
    icon: ImageVector,
    tint: Color = SiloAccent.Blue,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    size: Dp = IconDiameter,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(shapeOf(tint))
            .background(tint.copy(alpha = if (enabled) 0.20f else 0.08f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) tint else tint.copy(alpha = SettingsDimens.disabledAlpha),
            modifier = Modifier.size(size / 2),
        )
    }
}

/** Quiet "Custom" indicator pill on playback rows holding a device override. */
@Composable
fun SettingsCustomBadge(modifier: Modifier = Modifier) {
    Text(
        text = "Unsaved",
        style = SettingsTextStyles.badge,
        color = TheatreGlassColors.SecondaryText,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(TheatreGlassColors.CustomBadgeBackground)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/** Disclosure chevron. */
@Composable
fun SettingsRowChevron(enabled: Boolean = true) {
    Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = IndicatorAlpha * if (enabled) 1f else SettingsDimens.disabledAlpha),
        modifier = Modifier.size(SettingsDimens.chevronSize),
    )
}

/**
 * The one settings row.
 *
 * Every other row type in this package is this one with a different trailing
 * slot: an optional icon tile, the label, the current [value] trailing on the
 * label's line, then the control.
 *
 * @param description A second line under the label. The Apple lists put this
 *   in the group footer instead; it remains for rows whose explanation is
 *   per-item (a diagnostics report's date and size).
 * @param strong Whether the value is what the row is for, see [Stat].
 * @param interaction The gesture of a row that is toggled rather than clicked, so that it reacts to the finger too.
 */
@Composable
fun SettingsRow(
    label: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    value: String? = null,
    icon: ImageVector? = null,
    labelColor: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
    overridden: Boolean = false,
    onClick: (() -> Unit)? = null,
    iconTint: Color = SiloAccent.Blue,
    interaction: MutableInteractionSource? = null,
    nested: Boolean = false,
    textAction: Boolean = false,
    strong: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val secondary = TheatreGlassColors.SecondaryText
    val contentAlpha = if (enabled) 1f else SettingsDimens.disabledAlpha
    val largeText = LocalDensity.current.fontScale > 1.3f
    val stackAction = largeText && textAction
    val showIcon = icon != null && !largeText
    val own = remember { MutableInteractionSource() }
    val source = interaction ?: own
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (icon != null) 72.dp else SettingsDimens.rowMinHeight)
            .then(if (onClick != null || interaction != null) Modifier.segmentPress(source) else Modifier)
            .then(
                if (onClick != null) {
                    Modifier.clickable(source, LocalIndication.current, enabled = enabled, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(
                horizontal = SettingsDimens.rowHorizontalPadding,
                vertical = SettingsDimens.rowVerticalPadding,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (nested && !largeText) {
            Icon(
                Icons.Filled.SubdirectoryArrowRight, contentDescription = null,
                tint = TheatreGlassColors.SecondaryText,
                modifier = Modifier.size(18.dp).scale(
                    scaleX = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f,
                    scaleY = 1f,
                ),
            )
            Spacer(Modifier.width(8.dp))
        }
        if (showIcon) {
            SettingsIconTile(icon, iconTint, enabled)
            Spacer(modifier = Modifier.width(SettingsDimens.iconTileGap))
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(SettingsDimens.rowLabelGap),
        ) {
            val labelText: @Composable () -> Unit = {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = label,
                        style = SettingsTextStyles.rowLabel,
                        color = labelColor.copy(alpha = labelColor.alpha * contentAlpha),
                    )
                    if (overridden) SettingsCustomBadge()
                }
            }
            // Give larger type the full line for both the label and its value.
            if (value != null && !largeText) {
                LabelValueLine(
                    label = labelText,
                    value = { SettingsRowValue(value = value, enabled = enabled, strong = strong) },
                    gap = SettingsDimens.rowLabelValueGap,
                    valueMaxWidth = SettingsDimens.rowValueMaxWidth,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                labelText()
                if (value != null) {
                    SettingsRowValue(value = value, enabled = enabled, stacked = true, strong = strong)
                }
            }
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    style = SettingsTextStyles.rowDescription,
                    color = secondary.copy(alpha = secondary.alpha * contentAlpha),
                )
            }
            if (stackAction) Row(content = trailing)
        }
        if (!stackAction) trailing()
    }
}

/** A row that is there for its number. */
@Composable
fun Stat(label: String, value: String, description: String? = null) = SettingsRow(label, value = value, description = description, strong = true)

/** A row that navigates somewhere, optionally showing the current value. */
@Composable
fun SettingsNavigationRow(
    label: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    value: String? = null,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    showChevron: Boolean = onClick != null,
    enabled: Boolean = true,
    labelColor: Color = MaterialTheme.colorScheme.onSurface,
    iconTint: Color = SiloAccent.Blue,
) {
    SettingsRow(
        label = label,
        modifier = modifier,
        description = description,
        value = value,
        icon = icon,
        iconTint = iconTint,
        labelColor = labelColor,
        enabled = enabled,
        onClick = onClick,
    ) {
        if (showChevron) {
            Spacer(modifier = Modifier.width(SettingsDimens.rowTrailingGap))
            SettingsRowChevron(enabled = enabled)
        }
    }
}

/**
 * Destructive row: the label in [SiloDestructive] and no chevron, like the
 * Apple apps' "Reset Playback Overrides".
 */
@Composable
fun SettingsDestructiveRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    value: String? = null,
    enabled: Boolean = true,
) {
    SettingsNavigationRow(
        label = label,
        modifier = modifier,
        description = description,
        value = value,
        onClick = onClick,
        showChevron = false,
        enabled = enabled,
        labelColor = SiloDestructive,
    )
}

/**
 * A full-width tonal button in a group, tinted with its label's colour.
 */
@Composable
fun SettingsButtonRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    labelColor: Color = SiloDestructive,
    enabled: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .segmentPress(source)
            .background(labelColor.copy(alpha = if (enabled) 0.14f else 0.05f))
            .clickable(source, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = SettingsDimens.rowHorizontalPadding, vertical = SettingsDimens.rowVerticalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = labelColor.copy(alpha = if (enabled) 1f else SettingsDimens.disabledAlpha),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SettingsRowValue(value: String, enabled: Boolean, stacked: Boolean = false, strong: Boolean = false) {
    val secondary = if (strong) TheatreGlassColors.PrimaryText else TheatreGlassColors.SecondaryText
    Text(
        text = value,
        style = if (strong) SettingsTextStyles.number else SettingsTextStyles.rowValue,
        color = if (enabled) secondary else secondary.copy(alpha = secondary.alpha * SettingsDimens.disabledAlpha),
        textAlign = if (stacked) TextAlign.Start else TextAlign.End,
    )
}

/**
 * Settings row with a switch. The whole row toggles, not just the thumb.
 */
@Composable
fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    overridden: Boolean = false,
    nested: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    SettingsRow(
        label = label,
        interaction = source,
        nested = nested,
        labelColor = MaterialTheme.colorScheme.onSurface,
        description = description,
        icon = icon,
        enabled = enabled,
        overridden = overridden,
        modifier = modifier.toggleable(
            value = checked,
            interactionSource = source,
            indication = LocalIndication.current,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onCheckedChange,
        ),
    ) {
        Spacer(modifier = Modifier.width(SettingsDimens.rowTrailingGap))
        // The row owns the gesture; the switch is the indicator.
        SettingsSwitch(checked, null, enabled)
    }
}

/** The one switch of the app, ticked while on so that colour is not the only sign. */
@Composable
internal fun SettingsSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, enabled: Boolean = true) = Switch(
    checked = checked,
    onCheckedChange = onCheckedChange,
    enabled = enabled,
    thumbContent = if (checked) ({ Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) else null,
)

/**
 * A row that opens a menu of options: the current value with a menu indicator, and a popup that marks the current
 * choice. It reports the picked option by its position in [options] and marks [selectedIndex] (none when out of range).
 */
@Composable
fun SettingsIndexedDropdownRow(
    label: String,
    value: String,
    options: List<String>,
    selectedIndex: Int,
    onIndexSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    overridden: Boolean = false,
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        SettingsRow(
            label = label,
            description = description,
            value = value,
            icon = icon,
            enabled = enabled,
            overridden = overridden,
            onClick = { expanded = true },
        ) {
            Spacer(modifier = Modifier.width(SettingsDimens.rowTrailingGap))
            Icon(
                imageVector = Icons.Filled.UnfoldMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(
                    alpha = IndicatorAlpha * if (enabled) 1f else SettingsDimens.disabledAlpha,
                ),
                modifier = Modifier.size(SettingsDimens.menuIndicatorSize),
            )
        }

        // Anchored at the row's trailing edge, beside the value it changes.
        Box(modifier = Modifier.align(Alignment.BottomEnd)) {
            SiloMenu(expanded, { expanded = false }, options.mapIndexed { n, x -> MenuLine(x, checked = n == selectedIndex) { onIndexSelected(n) } })
        }
    }
}

/**
 * A prose block inside a group, for the notices that are explanation rather
 * than setting.
 */
@Composable
fun SettingsProse(
    body: String,
    modifier: Modifier = Modifier,
    title: String? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = SettingsDimens.proseHorizontalPadding,
                vertical = SettingsDimens.proseVerticalPadding,
            ),
        verticalArrangement = Arrangement.spacedBy(SettingsDimens.rowLabelGap),
    ) {
        if (title != null) {
            Text(
                text = title,
                style = SettingsTextStyles.rowLabel,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = body,
            style = SettingsTextStyles.rowDescription,
            color = TheatreGlassColors.SecondaryText,
        )
    }
}

/**
 * The overview's search capsule (Apple `SettingsSearchField`): a magnifier, a
 * "Search" placeholder, and a clear button once there is text.
 */
@Composable
fun SettingsSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Search",
) {
    val label = lan.home.foreman.tr(placeholder)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(start = SettingsDimens.rowHorizontalPadding, end = if (query.isEmpty()) 16.dp else 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = TheatreGlassColors.SecondaryText,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TheatreGlassColors.SecondaryText,
                    modifier = Modifier.clearAndSetSemantics {}, // The field itself carries this text as its label.
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Search,
                ),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            )
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }, shapes = IconButtonDefaults.shapes()) {
                Icon(
                    imageVector = Icons.Filled.Cancel,
                    contentDescription = lan.home.foreman.tr("Clear search"),
                    tint = TheatreGlassColors.SecondaryText,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/**
 * One of a few choices, as a connected group of toggle buttons. They stand under each other if the longest choice does
 * not fit its equal share of the width.
 */
@Composable
internal fun SettingsChoices(
    options: List<String>,
    selectedIndex: Int,
    enabled: Boolean,
    onIndexSelected: (Int) -> Unit,
) {
    if (options.isEmpty()) return
    val style = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val gap = ButtonGroupDefaults.ConnectedSpaceBetween
        val side = 10.dp
        val available = (maxWidth - gap * (options.size - 1)) / options.size - side * 2
        val density = LocalDensity.current
        val stacked = available < 32.dp || options.any { text ->
            measurer.measure(lan.home.foreman.tr(text), style, softWrap = false).size.width > with(density) { available.roundToPx() }
        }
        val round = 24.dp; val small = 8.dp
        @Composable
        fun choice(index: Int, modifier: Modifier) {
            val first = index == 0; val last = index == options.lastIndex
            ToggleButton(
                checked = index == selectedIndex,
                onCheckedChange = { onIndexSelected(index) },
                enabled = enabled,
                modifier = modifier.heightIn(min = 48.dp).semantics { role = Role.RadioButton },
                shapes = when {
                    stacked -> ToggleButtonShapes(
                        shape = RoundedCornerShape(if (first) round else small, if (first) round else small, if (last) round else small, if (last) round else small),
                        pressedShape = RoundedCornerShape(small), checkedShape = RoundedCornerShape(round),
                    )
                    first -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    last -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest, contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                contentPadding = PaddingValues(horizontal = side, vertical = 8.dp),
            ) { Text(options[index], style = style, textAlign = TextAlign.Center) }
        }
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) { options.indices.forEach { choice(it, Modifier.fillMaxWidth()) } }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) { options.indices.forEach { choice(it, Modifier.weight(1f)) } }
        }
    }
}

/** Something that needs attention, above the groups. */
@Composable
fun SettingsStatusBanner(
    title: String,
    detail: String?,
    modifier: Modifier = Modifier,
    accent: Color = SiloAccent.Amber,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(accent.copy(alpha = 0.16f).compositeOver(SiloCard))
            .padding(SettingsDimens.rowHorizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SettingsIconTile(Icons.Filled.PriorityHigh, accent)
        Column(Modifier.weight(1f).align(Alignment.CenterVertically), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleMediumEmphasized, color = accent)
            if (!detail.isNullOrBlank()) Text(detail, style = SettingsTextStyles.rowDescription, color = TheatreGlassColors.PrimaryText)
        }
    }
}
