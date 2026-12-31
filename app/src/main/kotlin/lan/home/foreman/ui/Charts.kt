package lan.home.foreman.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import lan.home.foreman.tr
import lan.home.foreman.ui.theme.*
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** One colour per way of playing, the same on every chart. Checked for colour blindness on the cards of both themes. */
val seriesColors = listOf(Color(0xFF3987E5), Color(0xFF199E70), Color(0xFFC98500))
private val Track get() = Palette.scheme.surfaceContainerHighest
/** From few to many: away from the card's own colour, so towards white at night and towards dark by day. */
private val Few get() = Palette.pick(0xFF184F95, 0xFFB7D3F6)
private val Many get() = Palette.pick(0xFFB7D3F6, 0xFF184F95)

class Bucket(val label: String, val parts: List<Double>) { val total get() = parts.sum() }

/** Columns over time, each made of its [names]. Tap one to read it. Without a tap the line above shows the highest. */
@Composable
fun Columns(buckets: List<Bucket>, names: List<String>, value: (Double) -> String) {
    var at by remember(buckets) { mutableIntStateOf(-1) }
    val top = buckets.maxOfOrNull { it.total } ?: 0.0
    val shown = buckets.getOrNull(at) ?: buckets.maxByOrNull { it.total } ?: return
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text((if (at < 0) tr("Highest") + ": " else "") + shown.label + ", " + value(shown.total), style = SettingsTextStyles.number)
        Canvas(Modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = tr("Highest") + ": " + shown.label + ", " + value(shown.total) }
            .pointerInput(buckets) { detectTapGestures { p -> at = (p.x / (size.width / buckets.size.toFloat())).toInt().coerceIn(0, buckets.lastIndex).let { if (it == at) -1 else it } } }) {
            val step = size.width / buckets.size; val gap = if (step > 6.dp.toPx()) 2.dp.toPx() else step * 0.2f
            val w = (step - gap).coerceAtMost(28.dp.toPx())
            listOf(0f, 0.5f).forEach { f -> drawLine(Track, Offset(0f, size.height * f), Offset(size.width, size.height * f), 1.dp.toPx()) }
            buckets.forEachIndexed { n, b ->
                val x = n * step + (step - w) / 2; var y = size.height
                val live = b.parts.withIndex().filter { it.value > 0 }
                live.forEach { (k, v) ->
                    val h = (v / top * size.height).toFloat(); val last = k == live.last().index
                    val cut = if (last || h <= 3.dp.toPx()) 0f else 2.dp.toPx()
                    val color = seriesColors[k].copy(alpha = if (at < 0 || at == n) 1f else 0.4f)
                    // Only the free end is round.
                    if (last) { val r = minOf(4.dp.toPx(), w / 2, h); drawRoundRect(color, Offset(x, y - h), Size(w, h), CornerRadius(r)); if (h > r) drawRect(color, Offset(x, y - h + r), Size(w, h - r)) }
                    else drawRect(color, Offset(x, y - h + cut), Size(w, h - cut))
                    y -= h
                }
            }
            drawLine(Palette.scheme.outline, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Small(buckets.first().label, SiloSecondaryText); if (buckets.size > 1) Small(buckets.last().label, SiloSecondaryText) }
        if (names.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            names.forEachIndexed { k, n ->
                Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(10.dp).background(seriesColors[k], CircleShape)); Spacer(Modifier.width(6.dp)); Small(tr(n) + if (at < 0) "" else " " + value(shown.parts[k])) }
            }
        }
    }
}

/** When people watch: seven days by 24 hours, the stronger the more. [values] by day (Sunday first) and hour. */
@Composable
fun Heat(values: Map<Pair<Int, Int>, Long>) {
    var at by remember(values) { mutableStateOf<Pair<Int, Int>?>(null) }
    val top = values.maxByOrNull { it.value } ?: return
    val days = (0..6).map { d -> (if (d == 0) DayOfWeek.SUNDAY else DayOfWeek.of(d)).getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
    val (d, h) = at ?: top.key
    val line = (if (at == null) tr("Highest") + ": " else "") + "${days[d]}, %02d:00, ".format(h) + tr(lan.home.foreman.count(values[d to h] ?: 0, "play"))
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(line, style = SettingsTextStyles.number)
        Row {
            Column(Modifier.width(40.dp)) { (1..7).forEach { n -> Box(Modifier.height(20.dp), contentAlignment = Alignment.CenterStart) { androidx.compose.material3.Text(days[n % 7], style = SettingsTextStyles.badge, color = SiloSecondaryText, maxLines = 1, overflow = TextOverflow.Clip) } } }
            Canvas(Modifier.weight(1f).height(140.dp).semantics { contentDescription = line }.pointerInput(values) {
                detectTapGestures { p -> at = ((((p.y / (size.height / 7f)).toInt().coerceIn(0, 6)) + 1) % 7) to (p.x / (size.width / 24f)).toInt().coerceIn(0, 23) }
            }) {
                val w = size.width / 24; val hgt = size.height / 7; val g = 1.dp.toPx()
                for (row in 0..6) for (x in 0..23) {
                    val key = (row + 1) % 7 to x; val v = values[key] ?: 0
                    val pos = Offset(x * w + g, row * hgt + g); val s = Size(w - 2 * g, hgt - 2 * g)
                    drawRoundRect(if (v == 0L) Track else lerp(Few, Many, v.toFloat() / top.value), pos, s, CornerRadius(2.dp.toPx()))
                    if (at == key) drawRoundRect(Palette.scheme.onSurface, pos, s, CornerRadius(2.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 40.dp), horizontalArrangement = Arrangement.SpaceBetween) { listOf("0", "6", "12", "18", "24").forEach { Small(it, SiloSecondaryText) } }
    }
}

/** A name, its value, and a bar that shows it next to the largest. */
@Composable
fun Ranked(name: String, value: String, part: Float, detail: String? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), style = SettingsTextStyles.rowLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(12.dp)); Text(value, style = SettingsTextStyles.number)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).background(Track, CircleShape)) { Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).height(6.dp).background(seriesColors[0], CircleShape)) }
        if (!detail.isNullOrBlank()) Small(detail, SiloSecondaryText)
    }
}
