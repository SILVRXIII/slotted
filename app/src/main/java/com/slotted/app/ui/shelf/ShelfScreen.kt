package com.slotted.app.ui.shelf

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.slotted.app.ui.common.PopText
import com.slotted.app.ui.common.rememberArtColor
import com.slotted.app.ui.common.Sfx
import com.slotted.app.ui.common.SpinningCube
import com.slotted.app.ui.common.StatusCluster
import com.slotted.app.ui.common.padInput
import com.slotted.app.ui.theme.CalSans
import com.slotted.app.ui.theme.Ui
import java.io.File

private val IconSize = 104.dp
private val IconGap = 26.dp

/**
 * A console's games: the focused game's hero art fills the screen (slow pan + zoom), its logo sits on top,
 * and a carousel of slowly spinning art cubes (icon, screenshot, box art, hero) runs along the bottom.
 */
@Composable
fun ShelfScreen(vm: AppViewModel, collection: String) {
    val games by remember(collection) { vm.gamesFor(collection) }.collectAsStateWithLifecycle(initialValue = null)
    val settings by vm.settings.collectAsStateWithLifecycle()
    val accent = Color(vm.collectionAccent(collection))
    val list = games ?: emptyList()
    var focus by remember { mutableIntStateOf(vm.shelfFocus[collection] ?: 0) }
    if (list.isNotEmpty() && focus > list.lastIndex) focus = list.lastIndex
    val focused = list.getOrNull(focus)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = focus)
    val density = LocalDensity.current

    LaunchedEffect(focus, list.size) {
        vm.shelfFocus[collection] = focus
        if (list.isEmpty()) return@LaunchedEffect
        val viewport = listState.layoutInfo.viewportSize.width
        val itemPx = with(density) { IconSize.toPx() }
        listState.animateScrollToItem(focus, -((viewport - itemPx) / 2).toInt().coerceAtLeast(0))
    }

    fun move(d: Int) {
        val n = (focus + d).coerceIn(0, (list.size - 1).coerceAtLeast(0))
        if (n != focus) { focus = n; vm.sounds.play(Sfx.Move) }
    }

    fun play(g: Game?) {
        g ?: return
        vm.sounds.play(Sfx.Select)
        vm.launch(g)
    }

    fun jumpLetter(dir: Int) {
        if (list.isEmpty()) return
        val letter = { i: Int -> list[i].title.firstOrNull()?.uppercaseChar() ?: '#' }
        val cur = letter(focus)
        var i = focus
        while (i + dir in list.indices && letter(i + dir) == cur) i += dir
        i = (i + dir).coerceIn(list.indices)
        if (dir < 0) { val l = letter(i); while (i - 1 >= 0 && letter(i - 1) == l) i-- }
        if (i != focus) { focus = i; vm.sounds.play(Sfx.Move) }
    }

    Box(
        Modifier
            .fillMaxSize()
            .padInput(settings.swapAB) { p ->
                when (p) {
                    Pad.Left -> { move(-1); true }
                    Pad.Right -> { move(1); true }
                    Pad.L1 -> { jumpLetter(-1); true }
                    Pad.R1 -> { jumpLetter(1); true }
                    Pad.Confirm -> { play(focused); true }
                    Pad.X, Pad.Up -> { focused?.let { vm.navigate(Screen.Detail(it.id)) }; true }
                    Pad.Y -> { focused?.let { vm.toggleFavorite(it) }; true }
                    Pad.Back -> vm.back()
                    Pad.Select -> { vm.navigate(Screen.Search); true }
                    else -> false
                }
            },
    ) {
        AnimatedBackground(accent)

        // ---- hero backdrop: crossfades between games and slowly drifts
        HeroBackdrop(focused?.hero ?: focused?.screenshot ?: focused?.boxArt, accent)

        // ---- top bar
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glass(Modifier.size(40.dp).clickable { vm.back() }, shape = CircleShape) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Ui.Text, modifier = Modifier.align(Alignment.Center))
            }
            Spacer(Modifier.width(12.dp))
            Glass(shape = RoundedCornerShape(50)) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(vm.collectionTitle(collection), style = MaterialTheme.typography.headlineSmall, color = Ui.Text)
                    if (list.isNotEmpty()) {
                        Spacer(Modifier.width(10.dp))
                        Text("${focus + 1} / ${list.size}", style = MaterialTheme.typography.labelLarge, color = Ui.TextDim)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Glass(shape = RoundedCornerShape(50)) { StatusCluster(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) }
        }

        if (games != null && list.isEmpty()) {
            Glass(Modifier.align(Alignment.Center), strong = true) {
                Text(
                    "Nothing here yet", style = MaterialTheme.typography.headlineMedium, color = Ui.TextDim,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 18.dp),
                )
            }
            return@Box
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 12.dp)) {
            // ---- logo + info for the focused game
            if (focused != null) {
                AnimatedContent(
                    targetState = focused,
                    transitionSpec = {
                        (fadeIn(tween(240)) + slideInHorizontally(tween(300)) { it / 12 }) togetherWith fadeOut(tween(120))
                    },
                    contentKey = { it.id },
                    label = "info",
                    modifier = Modifier.padding(horizontal = 28.dp),
                ) { g -> GameInfo(g, collection) { vm.toggleFavorite(g) } }
            }
            Spacer(Modifier.height(12.dp))

            // ---- icon carousel
            LazyRow(
                state = listState,
                horizontalArrangement = Arrangement.spacedBy(IconGap),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 18.dp),
                modifier = Modifier.fillMaxWidth().height(IconSize + 48.dp),
            ) {
                itemsIndexed(list, key = { _, g -> g.id }) { i, g ->
                    GameIcon(g, i, i == focus, accent) {
                        if (i == focus) play(g) else { focus = i; vm.sounds.play(Sfx.Move) }
                    }
                }
            }
            HintBar(
                "A" to "Play", "X" to "Details", "Y" to "Favorite", "L2/R2" to "Turn", "B" to "Back",
                modifier = Modifier.padding(horizontal = 28.dp),
            )
        }
    }
}

@Composable
private fun HeroBackdrop(art: String?, accent: Color) {
    val drift = rememberInfiniteTransition(label = "drift")
    val pan by drift.animateFloat(-1f, 1f, infiniteRepeatable(tween(18_000, easing = LinearEasing), RepeatMode.Reverse), label = "pan")
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Crossfade(targetState = art, animationSpec = tween(600), label = "hero") { path ->
            if (path != null) {
                AsyncImage(
                    model = File(path), contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.78f)
                        .graphicsLayer {
                            scaleX = 1.12f; scaleY = 1.12f
                            translationX = pan * size.width * 0.04f
                        },
                )
            }
        }
        // fade the hero into the bright backdrop so icons and text stay readable
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color(0x33F3F6FF),
                    0.45f to Color.Transparent,
                    0.72f to Ui.Bg.copy(alpha = 0.85f),
                    1f to Ui.Bg,
                )
            )
        )
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.18f), Color.Transparent))))
    }
}

@Composable
private fun GameIcon(g: Game, index: Int, focused: Boolean, accent: Color, onClick: () -> Unit) {
    val scale by animateFloatAsState(if (focused) 1.3f else 0.9f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "s")
    val pulse = rememberInfiniteTransition(label = "pulse")
    val bob by pulse.animateFloat(-3f, 3f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob")
    Box(
        Modifier
            .size(IconSize)
            .graphicsLayer { scaleX = scale; scaleY = scale; translationY = (if (focused) bob - 8f else 0f) * density }
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick),
    ) {
        SpinningCube(
            sides = listOf(g.icon ?: g.boxArt, g.screenshot ?: g.hero, g.boxArt ?: g.icon, g.hero ?: g.screenshot),
            title = g.title,
            accent = accent,
            phase = index * 37f,
            speed = if (focused) 5f else 3f,
            modifier = Modifier.fillMaxSize(),
        )
        if (g.favorite) {
            Icon(
                Icons.Rounded.Favorite, null, tint = Ui.Heart,
                modifier = Modifier.align(Alignment.TopEnd).size(18.dp)
                    .background(Color.White, CircleShape).padding(2.dp),
            )
        }
    }
}

@Composable
private fun GameInfo(g: Game, collection: String, onFav: () -> Unit) {
    Row(verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            if (g.logo != null) {
                AsyncImage(
                    File(g.logo), null, contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
                    modifier = Modifier.height(64.dp).fillMaxWidth(0.4f),
                )
                Spacer(Modifier.height(4.dp))
            }
            // the name, outlined and coloured from the game's own art
            PopText(
                g.title,
                color = rememberArtColor(g.icon ?: g.boxArt ?: g.hero, Ui.Accent),
                style = MaterialTheme.typography.displayMedium,
                outline = 5.dp,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (collection.startsWith("__")) { // mixed collections: show which console
                    Platforms.get(g.platformId)?.let { Pill(it.name, color = Color(it.accent).copy(alpha = 0.35f)) }
                }
                g.releaseYear?.let { Pill("$it") }
                g.genre?.let { Pill(it) }
                g.players?.let { Pill("$it players") }
                g.rating?.let {
                    Icon(Icons.Rounded.Star, null, tint = Color(0xFFFFB627), modifier = Modifier.size(18.dp))
                    Text("%.1f".format(it * 5), style = MaterialTheme.typography.labelLarge, color = Ui.Text)
                }
            }
            g.description?.let {
                Spacer(Modifier.height(6.dp))
                Text(
                    it, style = MaterialTheme.typography.bodySmall, color = Ui.TextDim, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(0.65f),
                )
            }
        }
        Glass(Modifier.size(48.dp).clickable(onClick = onFav), shape = CircleShape) {
            Icon(
                if (g.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null,
                tint = if (g.favorite) Ui.Heart else Ui.TextDim,
                modifier = Modifier.align(Alignment.Center).size(26.dp),
            )
        }
    }
}
