package lan.home.foreman.ui

import lan.home.foreman.tr
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val SUPPORT_URL = "https://buymemomo.com/binayab"

/** The heart from Orbit SSH: it beats, throws confetti ([burst] gets its centre), then opens the donation page. */
@Composable
fun SupportHeart(say: (String) -> Unit, burst: (Offset) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var center by remember { mutableStateOf(Offset.Zero) }
    var busy by remember { mutableStateOf(false) }
    var pulse by remember { mutableFloatStateOf(1f) }
    val scale by animateFloatAsState(pulse, spring(dampingRatio = .45f, stiffness = 700f), label = "heart")
    fun open() = try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SUPPORT_URL))) } catch (e: Exception) { say("Could not open $SUPPORT_URL") }
    IconButton({
        if (Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) open()
        else if (!busy) {
            busy = true
            burst(center)
            scope.launch {
                pulse = .88f; delay(100)
                pulse = 1.34f; delay(600)
                open()
                pulse = 1f; busy = false
            }
        }
    }, Modifier.onGloballyPositioned { center = it.boundsInRoot().center }) { Icon(Icons.Rounded.Favorite, tr("Support this app"), Modifier.size(20.dp).scale(scale), Color.Red) }
}

private class Bit(val vx: Float, val vy: Float, val gravity: Float, val size: Float, val angle: Float, val spin: Float, val delay: Float, val life: Float, val color: Color, val shape: Int)
private class Firework(val x: Float, val y: Float, val delay: Float, val color: Color, val hearts: Boolean)

private val Yellow = Color(0xFFFFD447)
private val Green = Color(0xFF3DDC97)
private val Blue = Color(0xFF6E8BFF)
private val Confetti = listOf(Color(0xFFFF3B5C), Color(0xFFFF8A3D), Yellow, Green, Blue, Color(0xFFE86A92), Color(0xFFB993FF))
private val Fireworks = listOf(Firework(.20f, .25f, .40f, Yellow, false), Firework(.72f, .22f, .55f, Color(0xFFFF6F91), true), Firework(.48f, .42f, .72f, Blue, false), Firework(.86f, .48f, .88f, Green, true))

/** Plays once from [origin], then calls [done]. Draw it over the whole screen. Lengths are in dp and seconds. */
@Composable
fun SupportConfetti(origin: Offset, done: () -> Unit) {
    val bits = remember {
        val r = Random(812)
        List(150) { i ->
            val a = PI.toFloat() * (-.96f + 1.92f * r.nextFloat()); val speed = 70f + r.nextFloat() * 143f
            Bit(cos(a) * speed, -sin(a) * speed - 33f, 120f + r.nextFloat() * 100f, 1f + r.nextFloat() * 1.7f, r.nextFloat() * 360f, (r.nextFloat() - .5f) * 700f, r.nextFloat() * .18f, 1.4f + r.nextFloat() * 1.6f, Confetti[i % Confetti.size], i % 5)
        }
    }
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (t < 2.25f) withFrameNanos { t = (it - start) / 1e9f }
        done()
    }
    Canvas(Modifier.fillMaxSize()) {
        for (b in bits) {
            val age = t - b.delay; val fade = 1f - age / b.life
            if (age < 0f || fade <= 0f) continue
            translate(origin.x + (b.vx * age).dp.toPx(), origin.y + (b.vy * age + b.gravity * age * age / 2).dp.toPx()) {
                rotate(b.angle + b.spin * age, Offset.Zero) { bit(b.shape, b.size.dp.toPx(), b.color.copy(alpha = fade)) }
            }
        }
        for (f in Fireworks) {
            val age = t - f.delay; val fade = 1f - age / 1.15f
            if (age < 0f || fade <= 0f) continue
            val c = Offset(size.width * f.x, size.height * f.y); val n = if (f.hearts) 24 else 30; val color = f.color.copy(alpha = fade)
            drawCircle(f.color.copy(alpha = fade * .35f), (6 + age * 7).dp.toPx(), c)
            repeat(n) { i ->
                val a = 2 * PI.toFloat() * i / n; val radius = age * (50 + 7 * sin(i.toFloat()))
                val p = c + Offset((cos(a) * radius).dp.toPx(), (sin(a) * radius + 60 * age * age).dp.toPx())
                if (f.hearts && i % 4 == 0) translate(p.x, p.y) { drawPath(heart(1.4.dp.toPx()), color) } else drawCircle(color, 1.dp.toPx(), p)
            }
        }
    }
}

private fun DrawScope.bit(shape: Int, s: Float, c: Color) = when (shape) {
    0 -> drawRect(c, Offset(-s, -s / 2), Size(s * 2, s))
    1 -> drawCircle(c, s, Offset.Zero)
    2 -> drawPath(Path().apply { moveTo(0f, -s); lineTo(s, 0f); lineTo(0f, s); lineTo(-s, 0f); close() }, c)
    3 -> drawLine(c, Offset(0f, -s * 2), Offset(0f, s * 2), s / 2)
    else -> drawPath(heart(s), c)
}

private fun heart(s: Float) = Path().apply {
    moveTo(0f, s)
    cubicTo(-s * 1.6f, 0f, -s * .9f, -s * 1.3f, 0f, -s * .5f)
    cubicTo(s * .9f, -s * 1.3f, s * 1.6f, 0f, 0f, s)
    close()
}
