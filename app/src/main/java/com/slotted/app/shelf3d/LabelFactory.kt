package com.slotted.app.shelf3d

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.slotted.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/** What the shelf needs to know about one game. */
data class ShelfItem(
    val key: Long,
    val title: String,
    val model: String,
    val labelArt: String?,   // file path of art to print on the label (box art when no custom label)
    val accent: Int,         // platform colour, used for generated labels
    val shellTint: Int? = null,
)

/**
 * Turns art into label bitmaps shaped for each model's sticker:
 * carts get the art centre-cropped to the label aspect, discs get a square crop
 * (the disc's UVs map the square onto the printable ring). Games without art get a
 * generated "blank cartridge" label with the title written on it.
 */
class LabelFactory(private val context: Context) {
    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val titleFont = runCatching { ResourcesCompat.getFont(context, R.font.cal_sans) }.getOrNull()

    fun cacheKey(item: ShelfItem) = "${item.model}|${item.labelArt}|${item.title}"

    fun cached(item: ShelfItem): Bitmap? = cache.get(cacheKey(item))

    suspend fun make(item: ShelfItem): Bitmap {
        cached(item)?.let { return it }
        val spec = ModelSpecs.get(item.model)
        val aspect = if (spec.kind == MediaKind.DISC) 1f else spec.labelAspect
        val w = 512
        val h = (w / aspect).roundToInt().coerceIn(128, 1024)
        val art = item.labelArt?.let { loadArt(it) }
        val bmp = withContext(Dispatchers.Default) {
            if (art != null) cropTo(art, w, h) else titleLabel(item, w, h, spec.kind)
        }
        cache.put(cacheKey(item), bmp)
        return bmp
    }

    private suspend fun loadArt(path: String): Bitmap? {
        if (!File(path).exists()) return null
        val req = ImageRequest.Builder(context).data(File(path)).size(768).allowHardware(false).build()
        val result = context.imageLoader.execute(req)
        return (result as? SuccessResult)?.drawable?.toBitmap(config = Bitmap.Config.ARGB_8888)
    }

    private fun cropTo(src: Bitmap, w: Int, h: Int): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val scale = max(w / src.width.toFloat(), h / src.height.toFloat())
        val sw = (w / scale).roundToInt(); val sh = (h / scale).roundToInt()
        val sx = (src.width - sw) / 2
        // Bias the crop upward a little: box art titles and logos usually sit near the top.
        val sy = ((src.height - sh) * 0.35f).roundToInt()
        c.drawBitmap(src, Rect(sx, sy, sx + sw, sy + sh), Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    private fun titleLabel(item: ShelfItem, w: Int, h: Int, kind: MediaKind): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val base = item.accent
        val dark = blend(base, Color.BLACK, 0.55f)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, w * 0.4f, h.toFloat(), base, dark, Shader.TileMode.CLAMP)
        })
        // diagonal stripes for a retro sticker feel
        val stripe = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(28, 255, 255, 255); strokeWidth = 18f }
        var x = -h.toFloat()
        while (x < w) { c.drawLine(x, h.toFloat(), x + h, 0f, stripe); x += 56f }

        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = titleFont
            textSize = if (kind == MediaKind.DISC) 46f else (h * 0.16f).coerceIn(30f, 64f)
            setShadowLayer(6f, 0f, 2f, Color.argb(120, 0, 0, 0))
        }
        val boxW = if (kind == MediaKind.DISC) (w * 0.56f).roundToInt() else (w * 0.86f).roundToInt()
        val layout = StaticLayout.Builder.obtain(item.title, 0, item.title.length, tp, boxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(4).build()
        c.save()
        // discs: text sits in the upper half of the printable ring, clear of the hub
        val top = if (kind == MediaKind.DISC) h * 0.16f else (h - layout.height) / 2f
        c.translate((w - boxW) / 2f, top)
        layout.draw(c)
        c.restore()
        return out
    }

    private fun blend(a: Int, b: Int, t: Float) = Color.rgb(
        (Color.red(a) * (1 - t) + Color.red(b) * t).roundToInt(),
        (Color.green(a) * (1 - t) + Color.green(b) * t).roundToInt(),
        (Color.blue(a) * (1 - t) + Color.blue(b) * t).roundToInt(),
    )
}
