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
import kotlin.math.cos
import kotlin.math.sin

/** Slow-moving colour blobs + dot grid, tinted by whatever is focused (the iiSU-style "living" background). */
@Composable
fun AnimatedBackground(accent: Color, modifier: Modifier = Modifier) {
    val tint by animateColorAsState(accent, tween(700), label = "bgTint")
    val t = rememberInfiniteTransition(label = "bg")
    val phase by t.animateFloat(0f, (Math.PI * 2).toFloat(), infiniteRepeatable(tween(26_000, easing = LinearEasing), RepeatMode.Restart), label = "phase")
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(Ui.Bg, Ui.BgDeep)))
        val w = size.width; val h = size.height
        fun blob(cx: Float, cy: Float, r: Float, c: Color) = drawCircle(
            Brush.radialGradient(listOf(c, Color.Transparent), center = Offset(cx, cy), radius = r), r, Offset(cx, cy),
        )
        blob(w * (0.25f + 0.08f * cos(phase)), h * (0.3f + 0.1f * sin(phase * 2)), w * 0.45f, tint.copy(alpha = 0.32f))
        blob(w * (0.8f + 0.06f * sin(phase)), h * (0.75f + 0.08f * cos(phase)), w * 0.4f, tint.copy(alpha = 0.18f))
        blob(w * (0.55f + 0.1f * sin(phase + 1f)), h * (0.05f), w * 0.3f, Color.White.copy(alpha = 0.05f))
        // dot grid
        val step = 28.dp.toPx()
        val dot = Color.White.copy(alpha = 0.045f)
        var y = step / 2
        while (y < h) {
            var x = step / 2
            while (x < w) { drawCircle(dot, 1.3.dp.toPx(), Offset(x, y)); x += step }
            y += step
        }
    }
}

@Composable
fun Glass(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    strong: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    if (strong) listOf(Color(0x3DFFFFFF), Color(0x1FFFFFFF))
                    else listOf(Color(0x26FFFFFF), Color(0x0FFFFFFF))
                )
            )
            .border(1.dp, Brush.verticalGradient(listOf(Color(0x55FFFFFF), Color(0x14FFFFFF))), shape),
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
@Composable
fun Hint(button: String, label: String, color: Color = Ui.Text) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(22.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.92f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(button, color = Ui.BgDeep, fontSize = if (button.length > 1) 8.sp else 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(6.dp))
        Text(label, color = color, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun HintBar(vararg hints: Pair<String, String>, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
        hints.forEach { (b, l) -> Hint(b, l) }
    }
}

/** Local file image with a soft placeholder. */
@Composable
fun CoverImage(path: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop, corner: Dp = 10.dp) {
    Box(modifier.clip(RoundedCornerShape(corner)).background(Color(0x22FFFFFF))) {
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
