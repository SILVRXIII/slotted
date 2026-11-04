package com.slotted.app.ui.common

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val artColorCache = LruCache<String, Int>(400)

/**
 * The main colour of a game's art (vibrant swatch first), tuned so it reads well as a text fill:
 * saturated, and never so pale that it disappears inside its white outline.
 */
@Composable
fun rememberArtColor(path: String?, fallback: Color): Color {
    val context = LocalContext.current
    val extracted by produceState<Int?>(initialValue = path?.let { artColorCache.get(it) }, path) {
        if (path == null || value != null) return@produceState
        value = runCatching {
            if (!File(path).exists()) return@runCatching null
            val req = ImageRequest.Builder(context).data(File(path)).size(96).allowHardware(false).build()
            val bmp = (context.imageLoader.execute(req) as? SuccessResult)?.drawable?.toBitmap(config = Bitmap.Config.ARGB_8888)
                ?: return@runCatching null
            withContext(Dispatchers.Default) {
                val p = Palette.from(bmp).maximumColorCount(16).generate()
                val sw = p.vibrantSwatch ?: p.darkVibrantSwatch ?: p.lightVibrantSwatch ?: p.dominantSwatch
                sw?.rgb?.let { tuneForText(it) }
            }
        }.getOrNull()?.also { artColorCache.put(path, it) }
    }
    val target = extracted?.let { Color(it) } ?: fallback
    val animated by animateColorAsState(target, tween(400), label = "artColor")
    return animated
}

private fun tuneForText(rgb: Int): Int {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(rgb, hsv)
    hsv[1] = (hsv[1] * 1.25f).coerceIn(0.55f, 1f)  // punchy
    hsv[2] = hsv[2].coerceIn(0.55f, 0.85f)         // not too dark, not washed out
    return android.graphics.Color.HSVToColor(hsv)
}

/**
 * Bubbly title text: a thick white outline with a soft drop shadow, filled with [color].
 */
@Composable
fun PopText(
    text: String,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    outline: Dp = 5.dp,
) {
    val px = with(LocalDensity.current) { outline.toPx() }
    Box(modifier) {
        // outline (drawn wider than the fill so it shows around the glyphs) + drop shadow
        Text(
            text, maxLines = maxLines, overflow = TextOverflow.Ellipsis, color = Color.White,
            style = style.copy(
                drawStyle = Stroke(width = px * 2, join = StrokeJoin.Round),
                shadow = Shadow(Color(0x552A2F5A), Offset(0f, px * 0.8f), px * 1.2f),
            ),
        )
        Text(text, maxLines = maxLines, overflow = TextOverflow.Ellipsis, color = color, style = style)
    }
}
