package com.slotted.app.shelf3d

import android.view.TextureView
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.io.File
import kotlin.math.abs

/** Lets a screen drive the 3D shelf (d-pad, buttons) without touching Filament directly. */
class ShelfController {
    internal var renderer: CartridgeRenderer? = null
    private var pendingInsertDone: (() -> Unit)? = null

    fun step(delta: Int) = renderer?.step(delta)
    fun jumpTo(index: Int) = renderer?.jumpTo(index)
    fun inspect(dx: Float, dy: Float) = renderer?.inspect(dx, dy)
    fun resetInspect() = renderer?.resetInspect()
    val focusIndex: Int get() = renderer?.focusIndex ?: 0

    fun insert(onDone: () -> Unit) {
        val r = renderer ?: return onDone()
        pendingInsertDone = onDone
        r.onInsertFinished = { pendingInsertDone?.invoke(); pendingInsertDone = null }
        r.insert()
    }

    fun resetInsert() = renderer?.resetInsert()
}

@Composable
fun CartridgeShelf(
    items: List<ShelfItem>,
    initialFocus: Int,
    controller: ShelfController,
    modelOverrideDir: File?,
    onFocusChanged: (Int) -> Unit,
    onActivate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusCb = rememberUpdatedState(onFocusChanged)
    val activateCb = rememberUpdatedState(onActivate)
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    Box(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).also { tv ->
                    val r = CartridgeRenderer(ctx, tv) { modelOverrideDir }
                    r.onFocusChanged = { focusCb.value(it) }
                    controller.renderer = r
                    r.setItems(items, initialFocus)
                    r.start()
                }
            },
        )

        // Gestures: horizontal drag scrolls, vertical drag tilts the focused cartridge, taps pick.
        val velocity = remember { VelocityTracker() }
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        val third = size.width / 3f
                        when {
                            pos.x < third -> controller.step(-1)
                            pos.x > third * 2 -> controller.step(1)
                            else -> activateCb.value()
                        }
                    }
                }
                .pointerInput(Unit) {
                    var mode = 0 // 0 undecided, 1 scroll, 2 inspect
                    detectDragGestures(
                        onDragStart = { mode = 0; velocity.resetTracking() },
                        onDragEnd = {
                            if (mode == 1) controller.renderer?.release(velocity.calculateVelocity().x)
                            else controller.resetInspect()
                        },
                        onDragCancel = { controller.renderer?.release(0f) },
                    ) { change, drag ->
                        change.consume()
                        velocity.addPosition(change.uptimeMillis, change.position)
                        if (mode == 0) mode = if (abs(drag.x) >= abs(drag.y)) 1 else 2
                        if (mode == 1) controller.renderer?.drag(drag.x)
                        else controller.inspect(drag.x, drag.y)
                    }
                },
        )
    }

    LaunchedEffect(items) {
        controller.renderer?.setItems(items, controller.renderer?.focusIndex?.takeIf { it > 0 } ?: initialFocus)
    }

    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> controller.renderer?.start()
                Lifecycle.Event.ON_PAUSE -> controller.renderer?.stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            controller.renderer?.destroy()
            controller.renderer = null
        }
    }
}
