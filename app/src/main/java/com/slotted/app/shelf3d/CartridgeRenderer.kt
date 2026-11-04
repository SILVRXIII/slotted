package com.slotted.app.shelf3d

import android.content.Context
import android.graphics.Bitmap
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Colors
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.ToneMapper
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.DisplayHelper
import com.google.android.filament.android.TextureHelper
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.Utils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.tan
import android.opengl.Matrix as GlMatrix

/**
 * Renders a cover-flow shelf of 3D cartridges / discs with Filament.
 *
 * Only the ~9 games around the focus are real 3D objects ("slots"); as you scroll, slots are
 * recycled and their label texture swapped for the next game's art. All Filament calls happen
 * on the main thread (the thread that created the Engine).
 */
class CartridgeRenderer(
    private val context: Context,
    private val textureView: TextureView,
    private val modelOverrideDir: () -> File?,
) : Choreographer.FrameCallback {

    companion object {
        init { Utils.init() } // loads filament, gltfio and filament-utils native libs
        private const val WINDOW = 4 // slots on each side of the focus
        private const val SPIN_DEG_PER_SEC = 16f // one full turn every ~22 s
    }

    // ---- public state / callbacks
    var onFocusChanged: ((Int) -> Unit)? = null
    var onInsertFinished: (() -> Unit)? = null
    val focusIndex get() = target.roundToInt().coerceIn(0, max(items.size - 1, 0))

    // ---- filament core
    private val engine: Engine = Engine.create()
    private val renderer: Renderer = engine.createRenderer()
    private val scene: Scene = engine.createScene()
    private val view: View = engine.createView()
    private val camera: Camera = engine.createCamera(EntityManager.get().create())
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private val displayHelper = DisplayHelper(context)
    private var swapChain: SwapChain? = null
    private val materialProvider = UbershaderProvider(engine)
    private val assetLoader = AssetLoader(engine, materialProvider, EntityManager.get())
    private val resourceLoader = ResourceLoader(engine)
    private val lights = IntArray(3)
    private val indirectLight: IndirectLight
    private val colorGrading: ColorGrading
    private val sampler = TextureSampler(
        TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.CLAMP_TO_EDGE,
    )
    private val choreographer = Choreographer.getInstance()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val labels = LabelFactory(context)
    private val modelBytes = HashMap<String, ByteArray>()

    // ---- shelf state
    private var items: List<ShelfItem> = emptyList()
    private var current = 0f          // animated focus position (fractional index)
    private var target = 0f           // where we're heading
    private var lastReportedFocus = -1
    private var viewportWidth = 1
    private var viewportHeight = 1
    private var time = 0f
    private var lastFrameNanos = 0L
    private var running = false
    private var destroyed = false

    // inspect (rotate the focused cartridge with a vertical drag or the right stick)
    private var inspectYaw = 0f
    private var inspectPitch = 0f
    private var inspectYawTarget = 0f
    private var inspectPitchTarget = 0f

    // insert animation (0 = idle, >0 running)
    private var insertT = -1f
    private var insertDone = false

    private inner class Slot(val model: String, val asset: FilamentAsset) {
        var index = -1
        var labelKey: String? = null
        var texture: Texture? = null
        var inScene = false
        val labelMaterials = ArrayList<MaterialInstance>()
        val shellMaterials = ArrayList<MaterialInstance>()
        val accentMaterials = ArrayList<MaterialInstance>()
        val baseShellColor = FloatArray(4)
    }

    private val active = HashMap<Int, Slot>() // game index -> slot
    private val pool = ArrayList<Slot>()      // idle slots, reused by model

    init {
        view.scene = scene
        view.camera = camera
        view.blendMode = View.BlendMode.TRANSLUCENT
        view.antiAliasing = View.AntiAliasing.FXAA
        view.multiSampleAntiAliasingOptions = view.multiSampleAntiAliasingOptions.apply {
            enabled = true; sampleCount = 4
        }
        colorGrading = ColorGrading.Builder().toneMapper(ToneMapper.Linear()).build(engine)
        view.colorGrading = colorGrading
        renderer.clearOptions = renderer.clearOptions.apply {
            clear = true
            clearColor = floatArrayOf(0f, 0f, 0f, 0f)
        }
        camera.setExposure(16f, 1f / 125f, 100f)

        // Lighting: soft "studio" light from spherical harmonics + key, fill and rim lights.
        indirectLight = IndirectLight.Builder()
            .irradiance(1, floatArrayOf(1.0f, 1.0f, 1.05f))
            .intensity(30_000f)
            .build(engine)
        scene.indirectLight = indirectLight
        val em = EntityManager.get()
        fun light(i: Int, dx: Float, dy: Float, dz: Float, lux: Float) {
            lights[i] = em.create()
            LightManager.Builder(LightManager.Type.DIRECTIONAL)
                .color(1f, 0.98f, 0.95f).intensity(lux).direction(dx, dy, dz).castShadows(false)
                .build(engine, lights[i])
            scene.addEntity(lights[i])
        }
        light(0, -0.35f, -0.55f, -1f, 85_000f) // key, from upper right front
        light(1, 0.7f, -0.2f, -0.6f, 30_000f)  // fill, from the left
        light(2, 0.0f, -0.4f, 1f, 45_000f)     // rim, from behind for edge highlights

        uiHelper.isOpaque = false
        textureView.isOpaque = false
        uiHelper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                swapChain?.let { engine.destroySwapChain(it) }
                swapChain = engine.createSwapChain(surface, uiHelper.swapChainFlags)
                textureView.display?.let { displayHelper.attach(renderer, it) }
            }

            override fun onDetachedFromSurface() {
                displayHelper.detach()
                swapChain?.let {
                    engine.destroySwapChain(it)
                    engine.flushAndWait()
                    swapChain = null
                }
            }

            override fun onResized(width: Int, height: Int) {
                viewportWidth = max(width, 1); viewportHeight = max(height, 1)
                view.viewport = Viewport(0, 0, viewportWidth, viewportHeight)
                camera.setProjection(30.0, viewportWidth.toDouble() / viewportHeight, 0.1, 50.0, Camera.Fov.VERTICAL)
            }
        }
        uiHelper.attachTo(textureView)
        camera.lookAt(0.0, -0.18, 3.4, 0.0, -0.3, 0.0, 0.0, 1.0, 0.0)
    }

    // ------------------------------------------------------------------------------------ public API

    fun setItems(newItems: List<ShelfItem>, focus: Int) {
        val keysChanged = newItems.map { it.key } != items.map { it.key }
        items = newItems
        if (keysChanged) {
            releaseAll()
            current = focus.toFloat().coerceIn(0f, max(newItems.size - 1, 0).toFloat())
            target = current
        } else {
            // same games, but art/labels may have changed: force label refresh
            active.values.forEach { it.labelKey = null }
        }
        lastReportedFocus = -1
    }

    fun step(delta: Int) = jumpTo(focusIndex + delta)

    fun jumpTo(index: Int) {
        if (items.isEmpty() || insertT >= 0f) return
        target = index.coerceIn(0, items.size - 1).toFloat()
        inspectYawTarget = 0f; inspectPitchTarget = 0f
    }

    /** Horizontal drag in pixels (positive = finger moved right). */
    fun drag(dxPx: Float) {
        if (items.isEmpty() || insertT >= 0f) return
        target = (target - dxPx / pxPerItem()).coerceIn(-0.4f, items.size - 0.6f)
        current = target
    }

    fun release(velocityPxPerSec: Float) {
        if (items.isEmpty()) return
        val projected = target - velocityPxPerSec / pxPerItem() * 0.18f
        target = projected.roundToInt().coerceIn(0, items.size - 1).toFloat()
    }

    fun inspect(dxPx: Float, dyPx: Float) {
        inspectYawTarget = (inspectYawTarget + dxPx * 0.4f).coerceIn(-170f, 170f)
        inspectPitchTarget = (inspectPitchTarget + dyPx * 0.3f).coerceIn(-50f, 50f)
    }

    fun resetInspect() { inspectYawTarget = 0f; inspectPitchTarget = 0f }

    /** Plays the "slide the cartridge into the console" animation, then calls [onInsertFinished]. */
    fun insert() {
        if (items.isEmpty() || insertT >= 0f) return
        target = focusIndex.toFloat(); current = target
        insertT = 0f; insertDone = false
    }

    fun resetInsert() { insertT = -1f; insertDone = false }

    fun start() {
        if (running || destroyed) return
        running = true; lastFrameNanos = 0L
        choreographer.postFrameCallback(this)
    }

    fun stop() {
        running = false
        choreographer.removeFrameCallback(this)
    }

    fun destroy() {
        if (destroyed) return
        stop(); destroyed = true
        scope.cancel()
        uiHelper.detach()
        (active.values + pool).forEach { destroySlot(it) }
        active.clear(); pool.clear()
        resourceLoader.destroy()
        assetLoader.destroy()
        materialProvider.destroyMaterials()
        materialProvider.destroy()
        lights.forEach { engine.destroyEntity(it); EntityManager.get().destroy(it) }
        engine.destroyIndirectLight(indirectLight)
        engine.destroyColorGrading(colorGrading)
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(camera.entity)
        EntityManager.get().destroy(camera.entity)
        engine.destroy()
    }

    // ------------------------------------------------------------------------------------ frame loop

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        choreographer.postFrameCallback(this)
        val dt = if (lastFrameNanos == 0L) 1f / 60f else ((frameTimeNanos - lastFrameNanos) / 1e9f).coerceIn(0f, 0.1f)
        lastFrameNanos = frameTimeNanos
        time += dt

        // critically damped-ish easing toward the target
        current += (target - current) * (1f - exp(-dt * 11f))
        if (abs(target - current) < 0.0005f) current = target
        inspectYaw += (inspectYawTarget - inspectYaw) * (1f - exp(-dt * 10f))
        inspectPitch += (inspectPitchTarget - inspectPitch) * (1f - exp(-dt * 10f))

        if (insertT >= 0f && !insertDone) {
            insertT += dt / 0.75f
            if (insertT >= 1f) {
                insertT = 1f
                insertDone = true // hold the final pose until the screen calls resetInsert()
                onInsertFinished?.invoke()
            }
        }

        val f = current.roundToInt().coerceIn(0, max(items.size - 1, 0))
        if (f != lastReportedFocus && items.isNotEmpty()) {
            lastReportedFocus = f
            onFocusChanged?.invoke(f)
        }

        layoutSlots()

        val sc = swapChain ?: return
        if (!uiHelper.isReadyToRender) return
        if (renderer.beginFrame(sc, frameTimeNanos)) {
            renderer.render(view)
            renderer.endFrame()
        }
    }

    private fun pxPerItem(): Float {
        // world units of the first step (0.95) -> pixels at the focus depth
        val visibleHeight = 2f * 3.4f * tan(Math.toRadians(15.0)).toFloat()
        val visibleWidth = visibleHeight * viewportWidth / viewportHeight.toFloat()
        return 0.95f / visibleWidth * viewportWidth
    }

    private fun layoutSlots() {
        if (items.isEmpty()) { releaseAll(); return }
        val center = floor(current + 0.5f).toInt()
        val lo = max(0, center - WINDOW)
        val hi = min(items.size - 1, center + WINDOW)

        // release slots that scrolled out of the window
        val iter = active.entries.iterator()
        while (iter.hasNext()) {
            val (idx, slot) = iter.next()
            if (idx < lo || idx > hi) { hide(slot); iter.remove(); pool += slot }
        }
        for (idx in lo..hi) {
            val item = items[idx]
            val slot = active[idx] ?: acquire(item.model)?.also { s -> active[idx] = s; s.index = idx } ?: continue
            if (!slot.inScene) { scene.addEntities(slot.asset.entities); slot.inScene = true }
            applyLabel(slot, item)
            place(slot, idx)
        }
    }

    private fun place(slot: Slot, idx: Int) {
        val d = idx - current
        val ad = abs(d)
        val focusW = max(0f, 1f - ad)
        val kind = ModelSpecs.get(items[idx].model).kind

        var x = sign(d) * (min(ad, 1f) * 0.95f + max(ad - 1f, 0f) * 0.62f)
        var y = 0f
        var z = -min(ad, 4f) * 0.55f
        var rotY = -d.coerceIn(-1f, 1f) * 38f
        var rotX = 0f
        var rotZ = 0f
        val scale = 0.78f + 0.22f * focusW

        // passive slow spin for every cartridge (each one slightly out of phase), a gentle bob,
        // plus the user's inspect rotation on the focused one
        var spin = (time * SPIN_DEG_PER_SEC + idx * 37f) % 360f
        if (spin > 180f) spin -= 360f
        rotY = rotY * (1f - focusW * 0.6f) + spin + inspectYaw * focusW
        rotX += -4f * focusW + inspectPitch * focusW
        y += sin(time * 1.3f + idx) * (0.008f + 0.010f * focusW)
        if (kind == MediaKind.DISC) rotZ = (time * 12f) % 360f

        if (insertT >= 0f) {
            val p = insertT
            if (ad < 0.5f) {
                // lift, square up, then drop down into the "slot"
                val lift = if (p < 0.3f) easeOut(p / 0.3f) * 0.18f else 0.18f - easeIn((p - 0.3f) / 0.7f) * 2.4f
                y += lift
                // square up to face the camera (shortest way round), then drop in
                var face = rotY % 360f
                if (face > 180f) face -= 360f
                if (face < -180f) face += 360f
                rotY = face * (1f - min(p * 3f, 1f)); rotX *= (1f - min(p * 3f, 1f))
                if (kind == MediaKind.DISC) rotX -= easeIn(p) * 70f
            } else {
                z -= easeIn(p) * 1.5f
                x *= 1f + easeIn(p) * 0.4f
            }
        }

        val m = FloatArray(16)
        GlMatrix.setIdentityM(m, 0)
        GlMatrix.translateM(m, 0, x, y, z)
        GlMatrix.rotateM(m, 0, rotY, 0f, 1f, 0f)
        GlMatrix.rotateM(m, 0, rotX, 1f, 0f, 0f)
        if (rotZ != 0f) GlMatrix.rotateM(m, 0, rotZ, 0f, 0f, 1f)
        GlMatrix.scaleM(m, 0, scale, scale, scale)
        val tm = engine.transformManager
        tm.setTransform(tm.getInstance(slot.asset.root), m)
    }

    private fun easeIn(t: Float) = t.coerceIn(0f, 1f).let { it * it * it }
    private fun easeOut(t: Float) = t.coerceIn(0f, 1f).let { 1f - (1f - it) * (1f - it) }

    // ------------------------------------------------------------------------------------ slots & labels

    private fun acquire(model: String): Slot? {
        pool.indexOfFirst { it.model == model }.takeIf { it >= 0 }?.let { return pool.removeAt(it) }
        // keep the pool from growing without bound when models differ (mixed collections)
        if (pool.size > WINDOW * 2) destroySlot(pool.removeAt(0))
        return createSlot(model)
    }

    private fun bytesFor(model: String): ByteArray? = modelBytes.getOrPut(model) {
        val override = modelOverrideDir()?.let { File(it, "$model.glb") }?.takeIf { it.exists() }
        runCatching { override?.readBytes() ?: context.assets.open("models/$model.glb").use { it.readBytes() } }
            .getOrElse {
                if (model == "big") return null
                return bytesFor("big")
            }
    }

    private fun createSlot(model: String): Slot? {
        val bytes = bytesFor(model) ?: return null
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        buffer.put(bytes); buffer.rewind()
        val asset = assetLoader.createAsset(buffer) ?: return null
        resourceLoader.loadResources(asset)
        asset.releaseSourceData()
        val slot = Slot(model, asset)
        val rm = engine.renderableManager
        for (entity in asset.entities) {
            if (!rm.hasComponent(entity)) continue
            val name = asset.getName(entity) ?: continue
            val ri = rm.getInstance(entity)
            for (p in 0 until rm.getPrimitiveCount(ri)) {
                val mi = rm.getMaterialInstanceAt(ri, p)
                when (name) {
                    "Label" -> slot.labelMaterials += mi
                    "Shell" -> slot.shellMaterials += mi
                    "Accent" -> slot.accentMaterials += mi
                }
            }
        }
        return slot
    }

    private fun applyLabel(slot: Slot, item: ShelfItem) {
        val key = labels.cacheKey(item) + "|" + item.shellTint
        if (slot.labelKey == key) return
        slot.labelKey = key
        item.shellTint?.let { tint ->
            val r = ((tint shr 16) and 0xFF) / 255f; val g = ((tint shr 8) and 0xFF) / 255f; val b = (tint and 0xFF) / 255f
            slot.shellMaterials.forEach { it.setParameter("baseColorFactor", Colors.RgbaType.SRGB, r, g, b, 1f) }
            // trim (grip cap, pills, arrow) is a deeper shade of the same colour
            slot.accentMaterials.forEach { it.setParameter("baseColorFactor", Colors.RgbaType.SRGB, r * 0.72f, g * 0.72f, b * 0.72f, 1f) }
        }
        labels.cached(item)?.let { setLabelBitmap(slot, it); return }
        scope.launch {
            val bmp = runCatching { labels.make(item) }.getOrNull() ?: return@launch
            if (destroyed || slot.labelKey != key) return@launch
            setLabelBitmap(slot, bmp)
        }
    }

    private fun setLabelBitmap(slot: Slot, bmp: Bitmap) {
        val tex = Texture.Builder()
            .width(bmp.width).height(bmp.height)
            .sampler(Texture.Sampler.SAMPLER_2D)
            .format(Texture.InternalFormat.SRGB8_A8)
            .levels(0xff)
            .build(engine)
        TextureHelper.setBitmap(engine, tex, 0, bmp)
        tex.generateMipmaps(engine)
        slot.labelMaterials.forEach { it.setParameter("baseColorMap", tex, sampler) }
        slot.texture?.let { engine.destroyTexture(it) }
        slot.texture = tex
    }

    private fun hide(slot: Slot) {
        if (slot.inScene) { scene.removeEntities(slot.asset.entities); slot.inScene = false }
        slot.index = -1
    }

    private fun releaseAll() {
        active.values.forEach { hide(it); it.labelKey = null; pool += it }
        active.clear()
    }

    private fun destroySlot(slot: Slot) {
        hide(slot)
        slot.texture?.let { engine.destroyTexture(it) }
        slot.texture = null
        assetLoader.destroyAsset(slot.asset)
    }
}
