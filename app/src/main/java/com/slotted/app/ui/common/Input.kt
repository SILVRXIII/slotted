package com.slotted.app.ui.common

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.foundation.focusable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import com.slotted.app.R
import com.slotted.app.container

/** Controller buttons, normalised across gamepads, keyboards and TV remotes. */
enum class Pad { Up, Down, Left, Right, Confirm, Back, X, Y, L1, R1, L2, R2, Start, Select }

fun KeyEvent.toPad(swapAB: Boolean): Pad? = when (key) {
    Key.DirectionUp -> Pad.Up
    Key.DirectionDown -> Pad.Down
    Key.DirectionLeft -> Pad.Left
    Key.DirectionRight -> Pad.Right
    Key.ButtonA -> if (swapAB) Pad.Back else Pad.Confirm
    Key.ButtonB -> if (swapAB) Pad.Confirm else Pad.Back
    Key.Enter, Key.DirectionCenter, Key.NumPadEnter, Key.Spacebar -> Pad.Confirm
    Key.Back, Key.Escape -> Pad.Back
    Key.ButtonX -> Pad.X
    Key.ButtonY -> Pad.Y
    Key.ButtonL1, Key.PageUp -> Pad.L1
    Key.ButtonR1, Key.PageDown -> Pad.R1
    Key.ButtonL2 -> Pad.L2
    Key.ButtonR2 -> Pad.R2
    Key.ButtonStart, Key.Menu -> Pad.Start
    Key.ButtonSelect -> Pad.Select
    else -> null
}

/**
 * Grabs focus for this screen and routes controller presses to [onPad].
 * Return true from [onPad] to consume the press; unhandled presses fall through to normal Compose focus.
 */
@Composable
fun Modifier.padInput(swapAB: Boolean, onPad: (Pad) -> Boolean): Modifier {
    val fr = remember { FocusRequester() }
    val handledDown = remember { HashSet<Key>() }
    val sounds = LocalContext.current.container.sounds
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    return this
        .focusRequester(fr)
        .onPreviewKeyEvent { e ->
            when (e.type) {
                KeyEventType.KeyDown -> {
                    val p = e.toPad(swapAB) ?: return@onPreviewKeyEvent false
                    val handled = when (p) {
                        // triggers turn every cube on screen a quarter turn
                        Pad.L2 -> { CubeSpin.turn(-1); sounds.play(Sfx.Move); true }
                        Pad.R2 -> { CubeSpin.turn(1); sounds.play(Sfx.Move); true }
                        else -> onPad(p)
                    }
                    handled.also { if (it) handledDown += e.key else handledDown -= e.key }
                }
                // swallow the key-up of anything we handled so e.g. Back doesn't also trigger the system back
                KeyEventType.KeyUp -> handledDown.remove(e.key)
                else -> false
            }
        }
        .focusable()
}

/**
 * Like [padInput] but doesn't take focus itself: use on screens with ordinary focusable widgets
 * (buttons, text fields) so the d-pad keeps moving between them. Only presses you consume are intercepted.
 */
@Composable
fun Modifier.padKeys(swapAB: Boolean, onPad: (Pad) -> Boolean): Modifier {
    val handledDown = remember { HashSet<Key>() }
    val sounds = LocalContext.current.container.sounds
    return onPreviewKeyEvent { e ->
        when (e.type) {
            KeyEventType.KeyDown -> {
                val p = e.toPad(swapAB) ?: return@onPreviewKeyEvent false
                val handled = when (p) {
                    // triggers turn every cube on screen a quarter turn
                    Pad.L2 -> { CubeSpin.turn(-1); sounds.play(Sfx.Move); true }
                    Pad.R2 -> { CubeSpin.turn(1); sounds.play(Sfx.Move); true }
                    else -> onPad(p)
                }
                handled.also { if (it) handledDown += e.key else handledDown -= e.key }
            }
            KeyEventType.KeyUp -> handledDown.remove(e.key)
            else -> false
        }
    }
}

enum class Sfx { Move, Select, Back, Open, Insert }

/** Looping background music. Paused whenever the app isn't in front (e.g. while a game is running). */
class Music(private val context: Context) {
    private var player: android.media.MediaPlayer? = null
    private var enabled = true
    private var volume = 0.25f
    private var foreground = false

    fun configure(enabled: Boolean, volume: Float) {
        this.enabled = enabled; this.volume = volume.coerceIn(0f, 1f)
        player?.setVolume(this.volume, this.volume)
        update()
    }

    fun onForeground(fg: Boolean) { foreground = fg; update() }

    private fun update() {
        if (enabled && foreground) {
            val p = player ?: android.media.MediaPlayer.create(context, R.raw.bgm)?.also {
                it.isLooping = true
                it.setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
                )
                player = it
            } ?: return
            p.setVolume(volume, volume)
            if (!p.isPlaying) p.start()
        } else {
            player?.let { if (it.isPlaying) it.pause() }
            if (!enabled) { player?.release(); player = null }
        }
    }
}

class Sounds(context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        ).build()
    private val ids = mapOf(
        Sfx.Move to pool.load(context, R.raw.ui_move, 1),
        Sfx.Select to pool.load(context, R.raw.ui_select, 1),
        Sfx.Back to pool.load(context, R.raw.ui_back, 1),
        Sfx.Open to pool.load(context, R.raw.ui_open, 1),
        Sfx.Insert to pool.load(context, R.raw.ui_insert, 1),
    )
    var enabled = true

    fun play(s: Sfx) {
        if (!enabled) return
        ids[s]?.let { pool.play(it, 0.6f, 0.6f, 1, 0, 1f) }
    }
}
