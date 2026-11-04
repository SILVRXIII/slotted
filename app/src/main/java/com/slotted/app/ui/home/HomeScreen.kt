package com.slotted.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slotted.app.ui.AppViewModel
import com.slotted.app.ui.FAVORITES
import com.slotted.app.ui.HomeTile
import com.slotted.app.ui.RECENT
import com.slotted.app.ui.Screen
import com.slotted.app.ui.common.AnimatedBackground
import com.slotted.app.ui.common.CoverImage
import com.slotted.app.ui.common.Glass
import com.slotted.app.ui.common.HintBar
import com.slotted.app.ui.common.Pad
import com.slotted.app.ui.common.Sfx
import com.slotted.app.ui.common.SpinningCube
import com.slotted.app.ui.common.StatusCluster
import com.slotted.app.ui.common.padInput
import com.slotted.app.ui.theme.CalSans
import com.slotted.app.ui.theme.Ui

private val TileW = 176.dp
private val TileH = 212.dp
private val TileGap = 22.dp

@Composable
fun HomeScreen(vm: AppViewModel) {
    val tiles by vm.homeTiles.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var focus by remember { mutableIntStateOf(vm.homeFocus) }
    if (tiles.isNotEmpty() && focus > tiles.lastIndex) focus = tiles.lastIndex
    val focused = tiles.getOrNull(focus)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = focus)
    val density = LocalDensity.current

    // keep the focused tile centred
    LaunchedEffect(focus, tiles.size) {
        vm.homeFocus = focus
        if (tiles.isEmpty()) return@LaunchedEffect
        val viewport = listState.layoutInfo.viewportSize.width
        val tilePx = with(density) { TileW.toPx() }
        listState.animateScrollToItem(focus, -((viewport - tilePx) / 2).toInt().coerceAtLeast(0))
    }

    fun move(d: Int) {
        val n = (focus + d).coerceIn(0, (tiles.size - 1).coerceAtLeast(0))
        if (n != focus) { focus = n; vm.sounds.play(Sfx.Move) }
    }
    fun open(t: HomeTile?) { t?.let { vm.navigate(Screen.Shelf(it.id)) } }

    Box(
        Modifier
            .fillMaxSize()
            .padInput(settings.swapAB) { p ->
                when (p) {
                    Pad.Left -> { move(-1); true }
                    Pad.Right -> { move(1); true }
                    Pad.L1 -> { move(-5); true }
                    Pad.R1 -> { move(5); true }
                    Pad.Confirm -> { open(focused); true }
                    Pad.Start, Pad.X -> { vm.navigate(Screen.Settings); true }
                    Pad.Select, Pad.Y -> { vm.navigate(Screen.Search); true }
                    else -> false
                }
            },
    ) {
        AnimatedBackground(Color(focused?.accent ?: 0xFF7C8CFF))

        Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 18.dp)) {
            // ---- top bar
            Row(verticalAlignment = Alignment.CenterVertically) {
                BouncyLogo()
                Spacer(Modifier.weight(1f))
                RoundIcon(Icons.Rounded.Search) { vm.navigate(Screen.Search) }
                Spacer(Modifier.width(10.dp))
                RoundIcon(Icons.Rounded.Settings) { vm.navigate(Screen.Settings) }
                Spacer(Modifier.width(18.dp))
                StatusCluster()
            }

            if (tiles.isEmpty()) {
                EmptyLibrary(Modifier.weight(1f).fillMaxWidth()) { vm.navigate(Screen.Settings) }
                return@Column
            }

            Spacer(Modifier.weight(0.6f))

            // ---- focused title
            AnimatedContent(
                targetState = focused,
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 3 }) togetherWith fadeOut(tween(120))
                },
                label = "title",
            ) { t ->
                Column {
                    Text(
                        t?.title ?: "", style = MaterialTheme.typography.displayMedium, color = Ui.Text,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        t?.let { "${it.count} ${if (it.count == 1) "game" else "games"}  ·  ${it.subtitle}" } ?: "",
                        style = MaterialTheme.typography.titleMedium, color = Ui.TextDim,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // ---- console carousel
            LazyRow(
                state = listState,
                horizontalArrangement = Arrangement.spacedBy(TileGap),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 22.dp),
                modifier = Modifier.fillMaxWidth().height(TileH + 44.dp),
            ) {
                itemsIndexed(tiles, key = { _, t -> t.id }) { i, t ->
                    PlatformTile(t, i, i == focus) {
                        if (i == focus) open(t) else { focus = i; vm.sounds.play(Sfx.Move) }
                    }
                }
            }

            Spacer(Modifier.weight(1f))
            HintBar("A" to "Open", "Y" to "Search", "+" to "Settings", "L/R" to "Skip")
        }
    }
}

@Composable
private fun PlatformTile(t: HomeTile, index: Int, focused: Boolean, onClick: () -> Unit) {
    val scale by animateFloatAsState(if (focused) 1.12f else 0.9f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), label = "s")
    val bobT = rememberInfiniteTransition(label = "bob")
    val bob by bobT.animateFloat(-5f, 5f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bobv")
    val accent = Color(t.accent)
    Column(
        Modifier
            .size(TileW, TileH)
            .graphicsLayer { scaleX = scale; scaleY = scale; translationY = (if (focused) bob - 8f else 0f) * density }
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(TileW), contentAlignment = Alignment.Center) {
            // soft coloured glow under the cube
            Box(
                Modifier.size(TileW * 0.8f).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(accent.copy(alpha = if (focused) 0.45f else 0.22f), Color.Transparent)))
            )
            // console cube: name on the front, box art from its games on the other sides
            SpinningCube(
                sides = listOf(null) + t.covers.take(3),
                title = t.platform?.name ?: t.title,
                accent = accent,
                phase = index * 53f,
                speed = if (focused) 20f else 10f,
                modifier = Modifier.fillMaxSize(),
            )
            if (t.id == FAVORITES || t.id == RECENT) {
                Icon(
                    if (t.id == FAVORITES) Icons.Rounded.Favorite else Icons.Rounded.History, null,
                    tint = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(28.dp)
                        .background(accent, CircleShape).padding(5.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.clip(RoundedCornerShape(50))
                .background(if (focused) accent else Color.White.copy(alpha = 0.85f))
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Text(
                "${t.title} · ${t.count}", style = MaterialTheme.typography.labelLarge,
                color = if (focused) Color.White else Ui.Text, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun lerpDark(c: Color) = Color(c.red * 0.62f, c.green * 0.62f, c.blue * 0.72f, 1f)

/** The wordmark: each letter a different candy colour, hopping in a little wave. */
@Composable
private fun BouncyLogo() {
    val t = rememberInfiniteTransition(label = "logo")
    val phase by t.animateFloat(0f, 6.2832f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "ph")
    Row {
        "slotted".forEachIndexed { i, ch ->
            Text(
                ch.toString(), fontFamily = CalSans, fontSize = 30.sp,
                color = Ui.Candy[i % Ui.Candy.size],
                modifier = Modifier.graphicsLayer {
                    translationY = (kotlin.math.sin(phase - i * 0.7f) * 4f).coerceAtMost(0f) * density
                },
            )
        }
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, onClick: () -> Unit) {
    Glass(Modifier.size(40.dp).clickable(onClick = onClick), shape = CircleShape) {
        Icon(icon, null, tint = Ui.Text, modifier = Modifier.align(Alignment.Center).size(22.dp))
    }
}

@Composable
private fun EmptyLibrary(modifier: Modifier, onSetup: () -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Glass(Modifier.width(460.dp), strong = true) {
            Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.FolderOpen, null, tint = Ui.Text, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(10.dp))
                Text("Your shelf is empty", style = MaterialTheme.typography.headlineMedium, color = Ui.Text)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Point Slotted at your ROM folder. Sub-folders named like snes, gba, psx… become consoles here.",
                    style = MaterialTheme.typography.bodyMedium, color = Ui.TextDim,
                )
                Spacer(Modifier.height(18.dp))
                Button(onClick = onSetup, colors = ButtonDefaults.buttonColors(containerColor = Ui.Accent)) {
                    Text("Add ROM folder")
                }
            }
        }
    }
}
