package lan.home.foreman.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import lan.home.foreman.ui.theme.SiloCard

private val OuterCorner = 24.dp
private val InnerCorner = 6.dp
private val SegmentGap = 2.dp

/** What the rows of one group share: where each of them is, and which one the finger is on. */
private class Segments {
    var spans by mutableStateOf(listOf<IntRange>())
    var at by mutableIntStateOf(-1)
    var card: LayoutCoordinates? = null
    val press: Animatable<Float, AnimationVector1D> = Animatable(0f)

    fun shape(n: Int, count: Int): RoundedCornerShape {
        val part = if (n == at) press.value.coerceIn(0f, 1f) else 0f
        val top = if (n == 0) OuterCorner else lerp(InnerCorner, OuterCorner, part)
        val bottom = if (n == count - 1) OuterCorner else lerp(InnerCorner, OuterCorner, part)
        return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
    }
}

private val LocalSegments = compositionLocalOf<Segments?> { null }

/**
 * A group of rows as Material 3 Expressive draws them: every row is a surface of its own, a hair apart, with
 * wide corners around the group and small ones inside. A row under the finger rounds off, see [segmentPress].
 * Each direct child is one row, whatever it is; what belongs on one surface goes in a Column.
 */
@Composable
fun SettingsSectionCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val group = remember { Segments() }
    val color = SiloCard
    CompositionLocalProvider(LocalSegments provides group) {
        Layout(
            content,
            modifier.fillMaxWidth().onPlaced { group.card = it }.drawBehind {
                val spans = group.spans
                spans.forEachIndexed { n, s ->
                    translate(0f, s.first.toFloat()) {
                        drawOutline(group.shape(n, spans.size).createOutline(Size(size.width, (s.last - s.first).toFloat()), layoutDirection, this), color)
                    }
                }
            },
        ) { children, constraints ->
            val rows = children.map { it.measure(constraints.copy(minWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else 0, minHeight = 0)) }.filter { it.height > 0 }
            val gap = SegmentGap.roundToPx()
            var y = 0
            val spans = rows.map { r -> (y..y + r.height).also { y += r.height + gap } }
            group.spans = spans
            layout(rows.maxOfOrNull { it.width } ?: constraints.minWidth, (y - gap).coerceAtLeast(0)) {
                rows.forEachIndexed { n, r -> r.placeWithLayer(0, spans[n].first) { clip = true; shape = group.shape(n, rows.size) } }
            }
        }
    }
}

/** Rounds the surface this is on while [source] is pressed. Does nothing outside a [SettingsSectionCard]. */
@Composable
internal fun Modifier.segmentPress(source: InteractionSource): Modifier {
    val group = LocalSegments.current ?: return this
    val spec: FiniteAnimationSpec<Float> = MaterialTheme.motionScheme.fastSpatialSpec()
    val here = remember { arrayOfNulls<LayoutCoordinates>(1) }
    LaunchedEffect(source, group) {
        source.interactions.collect {
            when (it) {
                is PressInteraction.Press -> {
                    val row = here[0]?.takeIf { c -> c.isAttached }; val card = group.card?.takeIf { c -> c.isAttached }
                    if (row != null && card != null) {
                        val y = card.localPositionOf(row, Offset(0f, row.size.height / 2f)).y
                        group.at = group.spans.indexOfFirst { s -> y >= s.first && y <= s.last }
                        group.press.animateTo(1f, spec)
                    }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> group.press.animateTo(0f, spec)
            }
        }
    }
    return onPlaced { here[0] = it }
}
