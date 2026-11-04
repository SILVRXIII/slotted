package com.slotted.app.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.slotted.app.data.Platforms
import com.slotted.app.data.db.Game
import com.slotted.app.launch.Emulators
import com.slotted.app.scrape.ArtCandidate
import com.slotted.app.ui.AppViewModel
import com.slotted.app.ui.common.CoverImage
import com.slotted.app.ui.common.Glass
import com.slotted.app.ui.common.HintBar
import com.slotted.app.ui.common.Pad
import com.slotted.app.ui.common.Pill
import com.slotted.app.ui.common.padKeys
import com.slotted.app.ui.theme.Ui
import kotlinx.coroutines.launch
import java.io.File

private enum class DetailDialog { None, Emulator, Art, Rescrape, Edit }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameDetailScreen(vm: AppViewModel, gameId: Long) {
    val game by remember(gameId) { vm.dao.observe(gameId) }.collectAsStateWithLifecycle(initialValue = null)
    val settings by vm.settings.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf(DetailDialog.None) }
    val playFocus = remember { FocusRequester() }
    val g = game ?: return
    val platform = Platforms.get(g.platformId)
    val accent = Color(platform?.accent ?: 0xFF7C8CFF)

    LaunchedEffect(Unit) { runCatching { playFocus.requestFocus() } }

    Box(
        Modifier.fillMaxSize().background(Ui.BgDeep).padKeys(settings.swapAB) { p ->
            when (p) {
                Pad.Back -> if (dialog != DetailDialog.None) { dialog = DetailDialog.None; true } else vm.back()
                Pad.Y -> { vm.toggleFavorite(g); true }
                else -> false
            }
        },
    ) {
        (g.hero ?: g.screenshot)?.let {
            AsyncImage(File(it), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().alpha(0.42f))
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(listOf(Color(0xF2070914), Color(0xB3070914), Color(0x33070914)))
            )
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, accent.copy(alpha = 0.18f)))))

        Row(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 20.dp)) {
            // ---- box art column
            Column(Modifier.width(210.dp).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                Glass(Modifier.size(40.dp).clickable { vm.back() }, shape = CircleShape) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Ui.Text, modifier = Modifier.align(Alignment.Center))
                }
                Spacer(Modifier.height(16.dp))
                CoverImage(
                    g.boxArt, Modifier.fillMaxWidth().aspectRatio(0.72f).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(14.dp)),
                    contentScale = ContentScale.Fit, corner = 14.dp,
                )
                Spacer(Modifier.height(10.dp))
                g.screenshot?.let { CoverImage(it, Modifier.fillMaxWidth().aspectRatio(4f / 3f), corner = 10.dp) }
            }

            Spacer(Modifier.width(30.dp))

            // ---- info column
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Spacer(Modifier.height(12.dp))
                if (g.logo != null) {
                    AsyncImage(
                        File(g.logo), g.title, contentScale = ContentScale.Fit, alignment = Alignment.CenterStart,
                        modifier = Modifier.height(90.dp).fillMaxWidth(0.7f),
                    )
                } else {
                    Text(g.title, style = MaterialTheme.typography.displayMedium, color = Ui.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    platform?.let { Pill(it.name, color = accent.copy(alpha = 0.5f)) }
                    g.releaseYear?.let { Pill("$it") }
                    g.genre?.let { Pill(it) }
                    g.players?.let { Pill("$it players") }
                    g.developer?.let { Pill(it) }
                    g.publisher?.takeIf { it != g.developer }?.let { Pill(it) }
                    g.rating?.let { Pill("★ %.1f".format(it * 5)) }
                    if (g.playCount > 0) Pill("Played ${g.playCount}×")
                }
                Spacer(Modifier.height(12.dp))
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Text(
                        g.description ?: if (g.scraped) "No description found." else "Not scraped yet — use Rescrape to fetch details and art.",
                        style = MaterialTheme.typography.bodyMedium, color = Ui.TextDim,
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = { vm.launch(g) },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        modifier = Modifier.focusRequester(playFocus),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Play")
                    }
                    Action(if (g.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (g.favorite) "Favorited" else "Favorite") { vm.toggleFavorite(g) }
                    Action(Icons.Rounded.SportsEsports, vm.emulatorFor(g).name) { dialog = DetailDialog.Emulator }
                    Action(Icons.Rounded.Image, "Art") { dialog = DetailDialog.Art }
                    Action(Icons.Rounded.AutoFixHigh, "Rescrape") { dialog = DetailDialog.Rescrape }
                    Action(Icons.Rounded.Edit, "Edit") { dialog = DetailDialog.Edit }
                }
                Spacer(Modifier.height(10.dp))
                Text(g.path, style = MaterialTheme.typography.bodySmall, color = Ui.TextFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                HintBar("A" to "Select", "Y" to "Favorite", "B" to "Back")
            }
        }
    }

    when (dialog) {
        DetailDialog.Emulator -> EmulatorDialog(vm, g) { dialog = DetailDialog.None }
        DetailDialog.Art -> ArtDialog(vm, g) { dialog = DetailDialog.None }
        DetailDialog.Rescrape -> RescrapeDialog(vm, g) { dialog = DetailDialog.None }
        DetailDialog.Edit -> EditDialog(vm, g) { dialog = DetailDialog.None }
        DetailDialog.None -> Unit
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick) {
        Icon(icon, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun EmulatorDialog(vm: AppViewModel, g: Game, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val options = remember(g.platformId) { Emulators.forPlatform(context, g.platformId) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Play ${g.title} with") },
        text = {
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                item {
                    Row(Modifier.fillMaxWidth().clickable { vm.setGameEmulator(g, null); onDismiss() }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = g.emulatorOverride == null, onClick = { vm.setGameEmulator(g, null); onDismiss() })
                        Text("System default")
                    }
                }
                items(options) { (p, installed) ->
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = installed) { vm.setGameEmulator(g, p.id); onDismiss() },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = g.emulatorOverride == p.id, enabled = installed, onClick = { vm.setGameEmulator(g, p.id); onDismiss() })
                        Text(p.name + if (installed) "" else "  (not installed)", color = if (installed) Ui.Text else Ui.TextFaint)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun ArtDialog(vm: AppViewModel, g: Game, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(g.title) }
    var target by remember { mutableStateOf("box") }
    var results by remember { mutableStateOf<List<ArtCandidate>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }

    fun search() {
        loading = true
        scope.launch {
            results = runCatching { vm.scraper.searchArt(g, query) }.getOrDefault(emptyList())
            loading = false; searched = true
        }
    }
    LaunchedEffect(Unit) { search() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Find art") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(query, { query = it }, singleLine = true, modifier = Modifier.weight(1f), label = { Text("Search") })
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { search() }) { Text("Go") }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("box" to "Box art", "label" to "Cart label", "hero" to "Background", "logo" to "Logo").forEach { (k, l) ->
                        FilterChip(selected = target == k, onClick = { target = k }, label = { Text(l) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(260.dp)) {
                    when {
                        loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                        searched && results.isEmpty() -> Text(
                            "No art found. Add a SteamGridDB or TheGamesDB key in Settings for more sources.",
                            color = Ui.TextDim, modifier = Modifier.align(Alignment.Center),
                        )
                        else -> LazyVerticalGrid(GridCells.Adaptive(96.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(results.filter { target == "box" || target == "label" || it.kind == target || it.kind == "box" }) { a ->
                                Column(Modifier.clickable {
                                    scope.launch {
                                        val ok = runCatching { vm.scraper.applyArt(g, a, target) }.getOrDefault(false)
                                        if (!ok) vm.toast.value = "Couldn't download that image"
                                        onDismiss()
                                    }
                                }) {
                                    AsyncImage(a.thumb, null, contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().aspectRatio(if (a.kind == "hero") 2f else 0.72f).clip(RoundedCornerShape(8.dp)))
                                    Text(a.source, style = MaterialTheme.typography.labelSmall, color = Ui.TextFaint)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun RescrapeDialog(vm: AppViewModel, g: Game, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(g.title) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Rescrape") },
        text = {
            Column {
                Text("Search by a different name if the match was wrong.", color = Ui.TextDim)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(title, { title = it }, singleLine = true, label = { Text("Game name") })
                if (busy) { Spacer(Modifier.height(10.dp)); CircularProgressIndicator() }
            }
        },
        confirmButton = {
            Button(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    val override = title.takeIf { it != g.title }
                    val ok = runCatching { vm.scraper.scrapeOne(g, titleOverride = override) }.getOrElse {
                        vm.toast.value = it.message; false
                    }
                    if (!ok) vm.toast.value = vm.toast.value ?: "No match found"
                    busy = false; onDismiss()
                }
            }) { Text("Scrape") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

private val shellColors: List<Long?> = listOf(
    null, 0xFF1E1E22, 0xFFE8E8E4, 0xFF8E8E8E, 0xFFC62828, 0xFF1565C0, 0xFF2E7D32, 0xFF6A1B9A, 0xFFF9A825, 0xFF00838F,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditDialog(vm: AppViewModel, g: Game, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf(g.title) }
    var label by remember {
        mutableStateOf(when (g.labelArt) { null -> "box"; g.screenshot -> "screenshot"; NO_ART -> "title"; else -> "custom" })
    }
    var tint by remember { mutableStateOf(g.shellTint) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(title, { title = it }, singleLine = true, label = { Text("Title") })
                Spacer(Modifier.height(12.dp))
                Text("Cartridge label", style = MaterialTheme.typography.titleSmall)
                listOf("box" to "Box art", "screenshot" to "Screenshot", "title" to "Plain title sticker", "custom" to "Custom (picked in Art)")
                    .forEach { (k, l) ->
                        Row(Modifier.fillMaxWidth().clickable { label = k }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = label == k, onClick = { label = k }); Text(l)
                        }
                    }
                Spacer(Modifier.height(8.dp))
                Text("Shell colour", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    shellColors.forEach { c ->
                        Box(
                            Modifier.size(30.dp).clip(CircleShape)
                                .background(if (c == null) Brush.sweepGradient(listOf(Color.Gray, Color.White, Color.Gray)) else Brush.linearGradient(listOf(Color(c), Color(c))))
                                .border(if (tint == c) 3.dp else 1.dp, if (tint == c) Color.White else Color(0x55FFFFFF), CircleShape)
                                .clickable { tint = c },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val labelArt = when (label) {
                    "box" -> null
                    "screenshot" -> g.screenshot
                    "title" -> NO_ART
                    else -> g.labelArt?.takeIf { it != NO_ART && it != g.screenshot }
                }
                vm.updateGame(g.copy(title = title.ifBlank { g.title }, labelArt = labelArt, shellTint = tint))
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Sentinel label path: no file exists, so the shelf prints a title sticker instead of art. */
const val NO_ART = "none"
