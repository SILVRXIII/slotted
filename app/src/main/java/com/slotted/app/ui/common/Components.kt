package com.slotted.app.ui.common

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.slotted.app.ui.theme.Ui
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** One floating shape in the background. All motion is derived from time, so nothing allocates per frame. */
private class Floater(val kind: Int, val x: Float, val speed: Float, val size: Float, val phase: Float, val spin: Float, val color: Color)

/**
 * The playful "living" backdrop: a soft gradient tinted by whatever is focused, big drifting colour
 * blobs, candy-coloured bubbles / stars / rings / plus signs floating upward while they wobble and spin,
 * a polka-dot grid and a rolling wave along the bottom.
 */
@Composable
fun AnimatedBackground(accent: Color, modifier: Modifier = Modifier) {
    val tint by animateColorAsState(accent, tween(700), label = "bgTint")
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { t = (it - start) / 1e9f }
    }
    val floaters = remember {
        val r = java.util.Random(42)
        List(26) {
            Floater(
                kind = it % 4,
                x = r.nextFloat(),
                speed = 0.018f + r.nextFloat() * 0.03f,
                size = 10f + r.nextFloat() * 26f,
                phase = r.nextFloat() * 10f,
                spin = (r.nextFloat() - 0.5f) * 70f,
                color = Ui.Candy[it % Ui.Candy.size],
            )
        }
    }
    val star = remember { Path() }
    Canvas(modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        drawRect(Brush.verticalGradient(listOf(Ui.Bg, lerpColor(Ui.BgDeep, tint, 0.22f))))

        fun blob(cx: Float, cy: Float, r: Float, c: Color) = drawCircle(
            Brush.radialGradient(listOf(c, Color.Transparent), center = Offset(cx, cy), radius = r), r, Offset(cx, cy),
        )
        blob(w * (0.2f + 0.08f * cos(t * 0.21f)), h * (0.25f + 0.1f * sin(t * 0.33f)), w * 0.42f, tint.copy(alpha = 0.30f))
        blob(w * (0.85f + 0.06f * sin(t * 0.17f)), h * (0.8f + 0.08f * cos(t * 0.27f)), w * 0.38f, Ui.Candy[1].copy(alpha = 0.16f))
        blob(w * (0.6f + 0.1f * sin(t * 0.13f + 1f)), h * 0.1f, w * 0.3f, Ui.Candy[2].copy(alpha = 0.14f))

        // polka dots
        val step = 30.dp.toPx()
        val dot = Ui.Text.copy(alpha = 0.05f)
        var y = step / 2
        while (y < h) {
            var x = step / 2
            while (x < w) { drawCircle(dot, 1.6.dp.toPx(), Offset(x, y)); x += step }
            y += step
        }

        // floating shapes: rise from the bottom, wobble sideways, wrap around
        val unit = 1.dp.toPx()
        for (f in floaters) {
            val prog = ((t * f.speed + f.phase) % 1f)
            val cy = h * 1.1f - prog * h * 1.25f
            val cx = w * f.x + sin(t * 0.8f + f.phase * 3f) * 22f * unit
            val s = f.size * unit
            val alpha = 0.55f * (1f - abs(prog - 0.5f) * 1.2f).coerceIn(0f, 1f)
            val c = f.color.copy(alpha = alpha)
            rotate(t * f.spin + f.phase * 40f, Offset(cx, cy)) {
                when (f.kind) {
                    0 -> { // glossy bubble
                        drawCircle(c, s * 0.5f, Offset(cx, cy))
                        drawCircle(Color.White.copy(alpha = alpha * 0.7f), s * 0.14f, Offset(cx - s * 0.16f, cy - s * 0.16f))
                    }
                    1 -> { // star
                        star.reset()
                        for (i in 0 until 10) {
                            val rr = if (i % 2 == 0) s * 0.55f else s * 0.24f
                            val ang = Math.PI / 5 * i - Math.PI / 2
                            val px = cx + (rr * cos(ang)).toFloat(); val py = cy + (rr * sin(ang)).toFloat()
                            if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
                        }
                        star.close()
                        drawPath(star, c)
                    }
                    2 -> drawCircle(c, s * 0.42f, Offset(cx, cy), style = Stroke(width = s * 0.16f)) // ring
                    else -> { // plus
                        val arm = s * 0.5f; val th = s * 0.2f
                        drawRoundRect(c, Offset(cx - arm, cy - th / 2), Size(arm * 2, th), CornerRadius(th / 2))
                        drawRoundRect(c, Offset(cx - th / 2, cy - arm), Size(th, arm * 2), CornerRadius(th / 2))
                    }
                }
            }
        }

        // rolling waves along the bottom
        for (layer in 0..1) {
            val wave = Path()
            val base = h * (0.9f + layer * 0.04f)
            val amp = (10f - layer * 3f) * unit
            wave.moveTo(0f, h)
            var x = 0f
            while (x <= w) {
                wave.lineTo(x, base + sin(x / w * 6.28f * 1.5f + t * (0.6f + layer * 0.4f) + layer) * amp)
                x += 12f
            }
            wave.lineTo(w, h); wave.close()
            drawPath(wave, (if (layer == 0) tint else Color.White).copy(alpha = if (layer == 0) 0.22f else 0.5f))
        }
    }
}

private fun lerpColor(a: Color, b: Color, f: Float) = Color(
    a.red + (b.red - a.red) * f, a.green + (b.green - a.green) * f, a.blue + (b.blue - a.blue) * f, 1f,
)

@Composable
fun Glass(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    strong: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .shadow(if (strong) 10.dp else 4.dp, shape, ambientColor = Color(0x553D7BFF), spotColor = Color(0x553D7BFF))
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    if (strong) listOf(Color(0xF7FFFFFF), Color(0xE6F4F7FF))
                    else listOf(Color(0xD9FFFFFF), Color(0xB3F4F7FF))
                )
            )
            .border(1.5.dp, Brush.verticalGradient(listOf(Color.White, Color(0x331E2A5A))), shape),
        content = content,
    )
}

/** Clock, date and battery, top-right like a console home menu. */
@Composable
fun StatusCluster(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(10_000) } }
    var level by remember { mutableIntStateOf(-1) }
    var charging by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, i: Intent?) {
                i ?: return
                val l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val s = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                level = if (l >= 0) l * 100 / s else -1
                val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
            }
        }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        onDispose { context.unregisterReceiver(receiver) }
    }
    val is24 = android.text.format.DateFormat.is24HourFormat(context)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(now), color = Ui.TextDim, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.width(12.dp))
        Text(
            SimpleDateFormat(if (is24) "HH:mm" else "h:mm", Locale.getDefault()).format(now),
            color = Ui.Text, style = MaterialTheme.typography.headlineSmall,
        )
        if (level >= 0) {
            Spacer(Modifier.width(12.dp))
            Icon(
                when {
                    charging -> Icons.Rounded.BatteryChargingFull
                    level > 80 -> Icons.Rounded.BatteryFull
                    level > 40 -> Icons.Rounded.BatteryStd
                    else -> Icons.Rounded.BatteryAlert
                },
                null, tint = if (level <= 15 && !charging) Color(0xFFFF6B6B) else Ui.Text, modifier = Modifier.size(20.dp),
            )
            Text("$level%", color = Ui.TextDim, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** A controller-button glyph + label, e.g. (A) Play */
private val hintColors = mapOf(
    "A" to Color(0xFFFF4D6D), "B" to Color(0xFFFFB627), "X" to Color(0xFF3D7BFF), "Y" to Color(0xFF2EC4B6),
)

/** A controller-button glyph + label, e.g. (A) Play */
@Composable
fun Hint(button: String, label: String, color: Color = Ui.Text) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(24.dp).shadow(3.dp, CircleShape).clip(CircleShape)
                .background(hintColors[button] ?: Ui.Candy[4]),
            contentAlignment = Alignment.Center,
        ) {
            Text(button, color = Color.White, fontSize = if (button.length > 1) 8.sp else 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(6.dp))
        Text(label, color = color, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun HintBar(vararg hints: Pair<String, String>, modifier: Modifier = Modifier) {
    Glass(modifier, shape = RoundedCornerShape(50)) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            hints.forEach { (b, l) -> Hint(b, l) }
        }
    }
}

/** Local file image with a soft placeholder. */
@Composable
fun CoverImage(path: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop, corner: Dp = 10.dp) {
    Box(modifier.clip(RoundedCornerShape(corner)).background(Color(0x1A3D7BFF))) {
        if (path != null) {
            AsyncImage(model = File(path), contentDescription = null, contentScale = contentScale, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, color: Color = Ui.Glass) {
    Box(modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(text, color = Ui.Text, style = MaterialTheme.typography.labelMedium)
    }
}
