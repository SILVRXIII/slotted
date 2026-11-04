package com.slotted.app.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slotted.app.data.Platforms
import com.slotted.app.ui.AppViewModel
import com.slotted.app.ui.Screen
import com.slotted.app.ui.common.AnimatedBackground
import com.slotted.app.ui.common.CoverImage
import com.slotted.app.ui.common.Glass
import com.slotted.app.ui.common.Pad
import com.slotted.app.ui.common.PopText
import com.slotted.app.ui.common.rememberArtColor
import com.slotted.app.ui.common.SpinningCube
import com.slotted.app.ui.common.padKeys
import com.slotted.app.ui.theme.Ui

@Composable
fun SearchScreen(vm: AppViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    val results by remember(query) { vm.search(query) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fieldFocus.requestFocus() } }

    Box(Modifier.fillMaxSize().padKeys(settings.swapAB) { p -> if (p == Pad.Back) vm.back() else false }) {
        AnimatedBackground(Ui.Accent)
        Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glass(Modifier.size(40.dp).clickable { vm.back() }, shape = CircleShape) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Ui.Text, modifier = Modifier.align(Alignment.Center))
                }
                Spacer(Modifier.width(14.dp))
                OutlinedTextField(
                    query, { query = it }, singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    placeholder = { Text("Search every console…") },
                    modifier = Modifier.weight(1f).focusRequester(fieldFocus),
                )
            }
            Spacer(Modifier.height(16.dp))
            LazyVerticalGrid(
                GridCells.Adaptive(120.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(results, key = { it.id }) { g ->
                    Column(Modifier.clickable { vm.navigate(Screen.Detail(g.id)) }) {
                        SpinningCube(
                            sides = listOf(g.icon ?: g.boxArt, g.screenshot, g.boxArt, g.hero),
                            title = g.title,
                            accent = Color(Platforms.get(g.platformId)?.accent ?: 0xFF7C8CFF),
                            phase = (g.id % 360).toFloat() * 7f,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                        )
                        Spacer(Modifier.height(4.dp))
                        PopText(
                            g.title, color = rememberArtColor(g.icon ?: g.boxArt, Ui.Accent),
                            style = MaterialTheme.typography.titleMedium, outline = 3.dp,
                        )
                        Text(
                            Platforms.get(g.platformId)?.name ?: g.platformId,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(Platforms.get(g.platformId)?.accent ?: 0xFF7C8CFF),
                        )
                    }
                }
            }
        }
    }
}
