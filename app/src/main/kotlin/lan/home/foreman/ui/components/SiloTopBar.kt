package lan.home.foreman.ui.components

import lan.home.foreman.R as CommonR
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledTonalIconButton

/** The title large above the page. It shrinks into the bar as the page scrolls; [hero] is the overview's, larger still. */
@Composable
fun SiloTopBar(
    title: String,
    scrollBehavior: TopAppBarScrollBehavior,
    onBackClick: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    hero: Boolean = false,
) {
    val name: @Composable () -> Unit = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) }
    val back: @Composable () -> Unit = {
        if (onBackClick != null) {
            FilledTonalIconButton(onBackClick, IconButtonDefaults.shapes(), Modifier.padding(horizontal = 8.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CommonR.string.common_navigateBack))
            }
        }
    }
    val colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent)
    if (hero) LargeFlexibleTopAppBar(name, navigationIcon = back, actions = actions, colors = colors, scrollBehavior = scrollBehavior)
    else MediumFlexibleTopAppBar(name, navigationIcon = back, actions = actions, colors = colors, scrollBehavior = scrollBehavior)
}
