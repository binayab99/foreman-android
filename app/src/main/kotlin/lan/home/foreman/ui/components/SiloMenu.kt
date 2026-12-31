package lan.home.foreman.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import lan.home.foreman.ui.Text

/** A line of a menu. [checked] is null for something to do rather than something to choose. */
class MenuLine(val label: String, val detail: String? = null, val checked: Boolean? = null, val onClick: () -> Unit)

/** Material 3 Expressive's menu: every group of lines is a surface of its own, and the chosen line is filled and ticked. */
@Composable
fun SiloMenu(expanded: Boolean, close: () -> Unit, vararg groups: List<MenuLine>) = DropdownMenuPopup(expanded, close) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        groups.forEachIndexed { g, lines ->
            if (g > 0) Spacer(Modifier.height(2.dp))
            DropdownMenuGroup(MenuDefaults.groupShape(g, groups.size), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                lines.forEachIndexed { n, x ->
                    val text: @Composable () -> Unit = { Text(x.label) }
                    val detail: (@Composable () -> Unit)? = x.detail?.takeIf { it.isNotBlank() }?.let { { Text(it) } }
                    val tap = { close(); x.onClick() }
                    if (x.checked == null) DropdownMenuItem(onClick = tap, text = text, shape = MenuDefaults.itemShape(n, lines.size).shape, supportingText = detail)
                    else SelectableDropdownMenuItem(
                        selected = x.checked, onClick = tap, text = text, shapes = MenuDefaults.itemShape(n, lines.size), supportingText = detail,
                        selectedLeadingIcon = { Icon(Icons.Rounded.Check, null) },
                    )
                }
            }
        }
    }
}
