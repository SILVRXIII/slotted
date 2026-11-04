package com.slotted.app.ui.shelf

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.slotted.app.data.Platforms
import com.slotted.app.data.db.Game
import com.slotted.app.ui.AppViewModel
import com.slotted.app.ui.Screen
import com.slotted.app.ui.common.AnimatedBackground
import com.slotted.app.ui.common.Glass
import com.slotted.app.ui.common.HintBar
import com.slotted.app.ui.common.Pad
import com.slotted.app.ui.common.Pill
import com.slotted.app.ui.common.Sfx
import com.slotted.app.ui.common.StatusCluster
import com.slotted.app.ui.common.padInput
import com.slotted.app.shelf3d.CartridgeShelf
import com.slotted.app.shelf3d.ShelfController
import com.slotted.app.shelf3d.ShelfItem
import com.slotted.app.ui.theme.Ui
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ShelfScreen(vm: AppViewModel, collection: String) {
    val games by remember(collection) { vm.gamesFor(collection) }.collectAsStateWithLifecycle(initialValue = null)
    val settings by vm.settings.collectAsStateWithLifecycle()
    val accent = Color(vm.collectionAccent(collection))
    var focus by remember { mutableIntStateOf(vm.shelfFocus[collection] ?: 0) }
    val controller = remember { ShelfController() }
    val scope = rememberCoroutineScope()
    val list = games ?: emptyList()
    val focused = list.getOrNull(focus)

    val items = remember(list) {
        list.map { g ->
            val p = Platforms.get(g.platformId)
            ShelfItem(
                key = g.id,
                title = g.title,
                model = p?.model ?: "big",
                labelArt = g.labelArt ?: g.boxArt,
                accent = Color(p?.accent ?: 0xFF7C8CFF).toArgb(),
                // each console gets a bright shell colour unless the user picked one
                shellTint = (g.shellTint ?: p?.accent?.let { shellColorFor(it) })?.toInt(),
            )
        }
    }

    fun play(g: Game?) {
        g ?: return
        vm.sounds.play(Sfx.Insert)
        controller.insert {
            vm.launch(g)
            scope.launch { delay(600); controller.resetInsert() }
        }
    }

    fun jumpLetter(dir: Int) {
        if (list.isEmpty()) return
        val letter = { i: Int -> list[i].title.firstOrNull()?.uppercaseChar() ?: '#' }
        val cur = letter(focus)
        var i = focus
        while (i + dir in list.indices && letter(i + dir) == cur) i += dir
        i = (i + dir).coerceIn(list.indices)
        if (dir < 0) { val l = letter(i); while (i - 1 >= 0 && letter(i - 1) == l) i-- }
        controller.jumpTo(i); vm.sounds.play(Sfx.Move)
    }

    Box(
        Modifier
            .fillMaxSize()
            .padInput(settings.swapAB) { p ->
                when (p) {
                    Pad.Left -> { controller.step(-1); true }
                    Pad.Right -> { controller.step(1); true }
                    Pad.Up -> { controller.inspect(0f, -60f); true }
                    Pad.Down -> { controller.resetInspect(); true }
                    Pad.L1 -> { jumpLetter(-1); true }
                    Pad.R1 -> { jumpLetter(1); true }
                    Pad.Confirm -> { play(focused); true }
                    Pad.X -> { focused?.let { vm.navigate(Screen.Detail(it.id)) }; true }
                    Pad.Y -> { focused?.let { vm.toggleFavorite(it) }; true }
                    Pad.Back -> vm.back()
                    Pad.Select -> { vm.navigate(Screen.Search); true }
                    else -> false
                }
            },
    ) {
        AnimatedBackground(accent)

        // blurred screenshot / fanart of the focused game behind the shelf
        Crossfade(targetState = focused?.hero ?: focused?.screenshot, animationSpec = tween(500), label = "bgart") { art ->
            if (art != null) {
                AsyncImage(
                    model = File(art), contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().alpha(0.22f)
                        .then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(18.dp) else Modifier),
                )
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x66FFFFFF), Color.Transparent, Color(0x99F3F6FF)))))

        if (games != null && list.isEmpty()) {
            Text(
                "Nothing here yet", style = MaterialTheme.typography.headlineMedium, color = Ui.TextDim,
                modifier = Modifier.align(Alignment.Center),
            )
        } else if (list.isNotEmpty()) {
            CartridgeShelf(
                items = items,
                initialFocus = focus.coerceIn(0, list.lastIndex),
                controller = controller,
                modelOverrideDir = vm.modelOverrideDir(),
                onFocusChanged = { i ->
                    if (i != focus) vm.sounds.play(Sfx.Move)
                    focus = i; vm.shelfFocus[collection] = i
                },
                onActivate = { play(focused) },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // ---- top bar
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glass(Modifier.size(40.dp).clickable { vm.back() }, shape = CircleShape) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Ui.Text, modifier = Modifier.align(Alignment.Center))
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(vm.collectionTitle(collection), style = MaterialTheme.typography.headlineSmall, color = Ui.Text)
                if (list.isNotEmpty()) Text("${focus + 1} / ${list.size}", style = MaterialTheme.typography.labelMedium, color = Ui.TextDim)
            }
            Spacer(Modifier.weight(1f))
            StatusCluster()
        }

        // ---- info panel
        if (focused != null) {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 28.dp, vertical = 14.dp)) {
                AnimatedContent(
                    targetState = focused,
                    transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
                    contentKey = { it.id },
                    label = "info",
                ) { g -> GameInfo(g, collection) { vm.toggleFavorite(g) } }
                Spacer(Modifier.height(10.dp))
                HintBar("A" to "Play", "X" to "Details", "Y" to "Favorite", "L/R" to "A–Z", "B" to "Back")
            }
        }
    }
}

@Composable
private fun GameInfo(g: Game, collection: String, onFav: () -> Unit) {
    Glass(Modifier.fillMaxWidth(), strong = true) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(g.title, style = MaterialTheme.typography.headlineMedium, color = Ui.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (collection.startsWith("__")) { // mixed collections: show which console
                        Platforms.get(g.platformId)?.let { Pill(it.name, color = Color(it.accent).copy(alpha = 0.45f)) }
                    }
                    g.releaseYear?.let { Pill("$it") }
                    g.genre?.let { Pill(it) }
                    g.players?.let { Pill("$it players") }
                    g.rating?.let {
                        Icon(Icons.Rounded.Star, null, tint = Color(0xFFFFD54F), modifier = Modifier.size(16.dp))
                        Text("%.1f".format(it * 5), style = MaterialTheme.typography.labelLarge, color = Ui.Text)
                    }
                }
                g.description?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = Ui.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(12.dp))
            Icon(
                if (g.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null,
                tint = if (g.favorite) Ui.Heart else Ui.TextDim,
                modifier = Modifier.size(30.dp).clickable(onClick = onFav),
            )
        }
    }
}

/** Brightens a console accent into a candy-coloured shell (mix toward white, keep it saturated). */
fun shellColorFor(accent: Long): Long {
    val c = Color(accent)
    val mix = 0.18f
    return Color(c.red + (1 - c.red) * mix, c.green + (1 - c.green) * mix, c.blue + (1 - c.blue) * mix, 1f)
        .toArgb().toLong() and 0xFFFFFFFFL
}
