package com.slotted.app.ui.common

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.slotted.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Shared rotation offset that L2 / R2 add to every cube (a quarter turn per press). */
object CubeSpin {
    var target by mutableFloatStateOf(0f)
        private set
    fun turn(dir: Int) { target += 90f * dir }
}

/** Square face bitmaps, shared across every cube on screen. */
private object CubeArt {
    val cache = object : LruCache<String, Bitmap>(40 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    var font: Typeface? = null
}

private const val FACE_PX = 320

private suspend fun loadSquare(context: Context, path: String): Bitmap? {
    CubeArt.cache.get(path)?.let { return it }
    if (!File(path).exists()) return null
    val req = ImageRequest.Builder(context).data(File(path)).size(FACE_PX * 2).allowHardware(false).build()
    val src = (context.imageLoader.execute(req) as? SuccessResult)?.drawable?.toBitmap(config = Bitmap.Config.ARGB_8888)
        ?: return null
    val out = withContext(Dispatchers.Default) {
        val side = min(src.width, src.height)
        val sx = (src.width - side) / 2
        val sy = ((src.height - side) * 0.3f).roundToInt() // keep the top of tall box art (titles live there)
        Bitmap.createBitmap(FACE_PX, FACE_PX, Bitmap.Config.ARGB_8888).also {
            AndroidCanvas(it).drawBitmap(src, Rect(sx, sy, sx + side, sy + side), Rect(0, 0, FACE_PX, FACE_PX), Paint(Paint.FILTER_BITMAP_FLAG))
        }
    }
    CubeArt.cache.put(path, out)
    return out
}

/** A face for games/consoles with no art yet: colour gradient, stripes and the title. */
private fun titleFace(context: Context, title: String, accent: Int): Bitmap {
    val key = "title|$title|$accent"
    CubeArt.cache.get(key)?.let { return it }
    if (CubeArt.font == null) CubeArt.font = runCatching { ResourcesCompat.getFont(context, R.font.cal_sans) }.getOrNull()
    val b = Bitmap.createBitmap(FACE_PX, FACE_PX, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(b)
    val dark = android.graphics.Color.rgb(
        (android.graphics.Color.red(accent) * 0.6f).toInt(),
        (android.graphics.Color.green(accent) * 0.6f).toInt(),
        (android.graphics.Color.blue(accent) * 0.7f).toInt(),
    )
    c.drawRect(0f, 0f, FACE_PX.toFloat(), FACE_PX.toFloat(), Paint().apply {
        shader = LinearGradient(0f, 0f, FACE_PX.toFloat(), FACE_PX.toFloat(), accent, dark, Shader.TileMode.CLAMP)
    })
    val stripe = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(30, 255, 255, 255); strokeWidth = 16f }
    var x = -FACE_PX.toFloat()
    while (x < FACE_PX) { c.drawLine(x, FACE_PX.toFloat(), x + FACE_PX, 0f, stripe); x += 48f }
    if (title.isNotBlank()) {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE; typeface = CubeArt.font; textSize = 40f
            setShadowLayer(6f, 0f, 2f, android.graphics.Color.argb(110, 0, 0, 0))
        }
        val w = (FACE_PX * 0.84f).toInt()
        val layout = StaticLayout.Builder.obtain(title, 0, title.length, tp, w)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(4).build()
        c.save(); c.translate((FACE_PX - w) / 2f, (FACE_PX - layout.height) / 2f); layout.draw(c); c.restore()
    }
    CubeArt.cache.put(key, b)
    return b
}

@Composable
private fun rememberFace(path: String?, title: String, accent: Color): Bitmap? {
    val context = LocalContext.current
    val fallback = remember(title, accent) { titleFace(context, title, accent.toArgb()) }
    val loaded by produceState<Bitmap?>(initialValue = path?.let { CubeArt.cache.get(it) }, path) {
        value = path?.let { runCatching { loadSquare(context, it) }.getOrNull() }
    }
    return loaded ?: fallback
}

// Cube geometry: 6 faces, each 4 corners (top-left, top-right, bottom-right, bottom-left) + outward normal.
private val FACES: Array<FloatArray> = arrayOf(
    floatArrayOf(-1f, 1f, 1f, 1f, 1f, 1f, 1f, -1f, 1f, -1f, -1f, 1f, 0f, 0f, 1f),     // front
    floatArrayOf(1f, 1f, 1f, 1f, 1f, -1f, 1f, -1f, -1f, 1f, -1f, 1f, 1f, 0f, 0f),     // right
    floatArrayOf(1f, 1f, -1f, -1f, 1f, -1f, -1f, -1f, -1f, 1f, -1f, -1f, 0f, 0f, -1f), // back
    floatArrayOf(-1f, 1f, -1f, -1f, 1f, 1f, -1f, -1f, 1f, -1f, -1f, -1f, -1f, 0f, 0f), // left
    floatArrayOf(-1f, 1f, -1f, 1f, 1f, -1f, 1f, 1f, 1f, -1f, 1f, 1f, 0f, 1f, 0f),     // top
    floatArrayOf(-1f, -1f, 1f, 1f, -1f, 1f, 1f, -1f, -1f, -1f, -1f, -1f, 0f, -1f, 0f), // bottom
)

/**
 * A slowly rotating 3D cube with art on its four sides and the accent colour on top and bottom.
 * Drawn with perspective-mapped bitmaps on a plain Canvas, so dozens can spin on screen cheaply.
 *
 * @param sides up to four image paths (front, right, back, left); missing ones get a title face.
 * @param phase start angle in degrees, so neighbouring cubes don't spin in lockstep.
 */
@Composable
fun SpinningCube(
    sides: List<String?>,
    title: String,
    accent: Color,
    modifier: Modifier = Modifier,
    speed: Float = 3f,
    phase: Float = 0f,
    tilt: Float = -16f,
    extraYaw: Float = 0f,
) {
    val faces = List(4) { i -> rememberFace(sides.getOrNull(i), title, accent) }
    val turn by animateFloatAsState(CubeSpin.target, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "turn")
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { t = (it - start) / 1e9f }
    }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    val shade = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val edge = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
    }
    val path = remember { Path() }
    val matrix = remember { Matrix() }
    val src = remember { floatArrayOf(0f, 0f, FACE_PX.toFloat(), 0f, FACE_PX.toFloat(), FACE_PX.toFloat(), 0f, FACE_PX.toFloat()) }
    val dst = remember { FloatArray(8) }
    val accentArgb = accent.toArgb()

    Canvas(modifier) {
        val yaw = Math.toRadians((t * speed + phase + extraYaw + turn).toDouble())
        val pitch = Math.toRadians(tilt.toDouble())
        val cy = cos(yaw).toFloat(); val sy = sin(yaw).toFloat()
        val cp = cos(pitch).toFloat(); val sp = sin(pitch).toFloat()
        val half = min(size.width, size.height) * 0.29f
        val camD = half * 5f
        val ox = size.width / 2; val oy = size.height / 2
        val lx = -0.35f; val ly = 0.6f; val lz = 0.72f // light direction

        // rotate a point: yaw around Y, then pitch around X; returns into out[0..2]
        val out = FloatArray(3)
        fun rot(x: Float, y: Float, z: Float) {
            val x1 = x * cy + z * sy
            val z1 = -x * sy + z * cy
            out[0] = x1
            out[1] = y * cp - z1 * sp
            out[2] = y * sp + z1 * cp
        }
        edge.strokeWidth = max(1.5f, half * 0.035f)

        drawIntoCanvas { canvas ->
            val nc = canvas.nativeCanvas
            for ((fi, f) in FACES.withIndex()) {
                rot(f[12], f[13], f[14])
                val nx = out[0]; val ny = out[1]; val nz = out[2]
                // face centre = normal * half; visible if it faces the camera at (0,0,camD)
                val vx = -nx * half; val vy = -ny * half; val vz = camD - nz * half
                if (nx * vx + ny * vy + nz * vz <= 0f) continue
                for (k in 0 until 4) {
                    rot(f[k * 3] * half, f[k * 3 + 1] * half, f[k * 3 + 2] * half)
                    val pz = camD / (camD - out[2])
                    dst[k * 2] = ox + out[0] * pz
                    dst[k * 2 + 1] = oy - out[1] * pz
                }
                path.reset()
                path.moveTo(dst[0], dst[1]); path.lineTo(dst[2], dst[3]); path.lineTo(dst[4], dst[5]); path.lineTo(dst[6], dst[7]); path.close()
                val bmp = if (fi < 4) faces[fi] else null
                if (bmp != null) {
                    matrix.setPolyToPoly(src, 0, dst, 0, 4)
                    nc.save(); nc.clipPath(path); nc.drawBitmap(bmp, matrix, paint); nc.restore()
                } else {
                    shade.color = accentArgb
                    nc.drawPath(path, shade)
                }
                // lighting: darken faces turned away from the light
                val lit = (0.55f + 0.45f * (nx * lx + ny * ly + nz * lz)).coerceIn(0.35f, 1f)
                shade.color = android.graphics.Color.argb(((1f - lit) * 200).toInt(), 10, 14, 40)
                nc.drawPath(path, shade)
                edge.color = android.graphics.Color.argb(200, 255, 255, 255)
                nc.drawPath(path, edge)
            }
        }
    }
}
