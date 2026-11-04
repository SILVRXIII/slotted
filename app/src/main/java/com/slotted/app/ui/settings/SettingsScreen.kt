package com.slotted.app.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slotted.app.data.Platform
import com.slotted.app.data.Platforms
import com.slotted.app.launch.Emulators
import com.slotted.app.ui.AppViewModel
import com.slotted.app.ui.common.AnimatedBackground
import com.slotted.app.ui.common.Glass
import com.slotted.app.ui.common.Pad
import com.slotted.app.ui.common.padKeys
import com.slotted.app.ui.theme.Ui

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle()
    val scan by vm.scanner.state.collectAsStateWithLifecycle()
    val scrape by vm.scraper.state.collectAsStateWithLifecycle()
    val counts by remember { vm.dao.platformCounts() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val configs by vm.configs.collectAsStateWithLifecycle()

    // re-check storage permission when coming back from system settings
    var resumeTick by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) resumeTick++ }
        lifecycle.addObserver(o); onDispose { lifecycle.removeObserver(o) }
    }
    val hasAccess = remember(resumeTick) { vm.hasStorageAccess() }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { resumeTick++ }
    val treeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { treeUriToPath(it) }?.let { path -> vm.updateSettings { it.copy(romRoots = it.romRoots + path) } }
            ?: uri?.let { vm.toast.value = "Couldn't resolve that folder to a path. Type it in instead." }
    }
    var manualPath by remember { mutableStateOf("") }
    var emulatorFor by remember { mutableStateOf<Platform?>(null) }

    Box(Modifier.fillMaxSize().padKeys(s.swapAB) { p -> if (p == Pad.Back) vm.back() else false }) {
        AnimatedBackground(Ui.Accent)
        Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glass(Modifier.size(40.dp).clickable { vm.back() }, shape = CircleShape) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Ui.Text, modifier = Modifier.align(Alignment.Center))
                }
                Spacer(Modifier.width(14.dp))
                Text("Settings", style = MaterialTheme.typography.headlineLarge, color = Ui.Text)
            }
            Spacer(Modifier.height(14.dp))

            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // ------------------------------------------------------------ library
                Section("Library") {
                    if (!hasAccess) {
                        Text("Slotted needs file access to read your ROM folders and hand files to emulators.", color = Ui.TextDim)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                context.startActivity(
                                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
                                )
                            } else permLauncher.launch(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                        }) { Text("Grant file access") }
                        Spacer(Modifier.height(12.dp))
                    }
                    Text("ROM folders", style = MaterialTheme.typography.titleMedium, color = Ui.Text)
                    Text("Each folder should contain one sub-folder per console (snes, gba, psx, n64…).", style = MaterialTheme.typography.bodySmall, color = Ui.TextDim)
                    Spacer(Modifier.height(6.dp))
                    s.romRoots.forEach { root ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Folder, null, tint = Ui.TextDim)
                            Spacer(Modifier.width(8.dp))
                            Text(root, color = Ui.Text, modifier = Modifier.weight(1f))
                            IconButton(onClick = { vm.updateSettings { it.copy(romRoots = it.romRoots - root) } }) {
                                Icon(Icons.Rounded.Close, "Remove", tint = Ui.TextDim)
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { treeLauncher.launch(null) }) {
                            Icon(Icons.Rounded.CreateNewFolder, null); Spacer(Modifier.width(6.dp)); Text("Pick folder")
                        }
                        OutlinedTextField(manualPath, { manualPath = it }, singleLine = true, label = { Text("…or type a path, e.g. /storage/emulated/0/ROMs") }, modifier = Modifier.weight(1f))
                        OutlinedButton(enabled = manualPath.isNotBlank(), onClick = {
                            val p = manualPath.trim().trimEnd('/')
                            vm.updateSettings { it.copy(romRoots = it.romRoots + p) }; manualPath = ""
                        }) { Text("Add") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(enabled = !scan.running && s.romRoots.isNotEmpty() && hasAccess, onClick = { vm.rescan() }) { Text("Scan library") }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            if (scan.running) "${scan.message}  (${scan.found} new)" else scan.message,
                            color = Ui.TextDim, style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (scan.running) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
                }

                // ------------------------------------------------------------ scraping
                Section("Scraping") {
                    Text(
                        "Box art and screenshots come from libretro-thumbnails for free. Add any of these for metadata, fanart and logos.",
                        style = MaterialTheme.typography.bodySmall, color = Ui.TextDim,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("ScreenScraper", style = MaterialTheme.typography.titleMedium, color = Ui.Text)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Username", s.ssUser, Modifier.weight(1f)) { v -> vm.updateSettings { it.copy(ssUser = v) } }
                        Field("Password", s.ssPassword, Modifier.weight(1f), secret = true) { v -> vm.updateSettings { it.copy(ssPassword = v) } }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Developer ID", s.ssDevId, Modifier.weight(1f)) { v -> vm.updateSettings { it.copy(ssDevId = v) } }
                        Field("Developer password", s.ssDevPassword, Modifier.weight(1f), secret = true) { v -> vm.updateSettings { it.copy(ssDevPassword = v) } }
                    }
                    Text("The API needs developer credentials (free, requested on the ScreenScraper forum).", style = MaterialTheme.typography.bodySmall, color = Ui.TextFaint)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("TheGamesDB API key", s.tgdbKey, Modifier.weight(1f), secret = true) { v -> vm.updateSettings { it.copy(tgdbKey = v) } }
                        Field("SteamGridDB API key", s.sgdbKey, Modifier.weight(1f), secret = true) { v -> vm.updateSettings { it.copy(sgdbKey = v) } }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Preferred region", style = MaterialTheme.typography.titleSmall, color = Ui.Text)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("us" to "USA", "eu" to "Europe", "jp" to "Japan", "wor" to "World").forEach { (k, l) ->
                            FilterChip(selected = s.region == k, onClick = { vm.updateSettings { it.copy(region = k) } }, label = { Text(l) })
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(enabled = !scrape.running, onClick = { vm.scraper.scrapeAll(force = false) }) { Text("Scrape new games") }
                        OutlinedButton(enabled = !scrape.running, onClick = { vm.scraper.scrapeAll(force = true) }) { Text("Rescrape everything") }
                        if (scrape.running) TextButton(onClick = { vm.scraper.cancel() }) { Text("Cancel") }
                    }
                    if (scrape.running) {
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { if (scrape.total == 0) 0f else scrape.done / scrape.total.toFloat() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text("${scrape.done}/${scrape.total} · ${scrape.current}", style = MaterialTheme.typography.bodySmall, color = Ui.TextDim)
                    } else if (scrape.message.isNotBlank()) {
                        Text(scrape.message, style = MaterialTheme.typography.bodySmall, color = Ui.TextDim)
                    }
                }

                // ------------------------------------------------------------ emulators
                Section("Emulators") {
                    Text("Choose which app launches each console. Not installed apps are shown greyed out.", style = MaterialTheme.typography.bodySmall, color = Ui.TextDim)
                    Spacer(Modifier.height(6.dp))
                    val withGames = counts.mapNotNull { Platforms.get(it.platformId) }.sortedBy { Platforms.all.indexOf(it) }
                    if (withGames.isEmpty()) Text("Scan your library first.", color = Ui.TextFaint)
                    withGames.forEach { p ->
                        val cfg = configs[p.id]
                        val chosen = Emulators.get(cfg?.emulatorId) ?: Emulators.defaultFor(context, p.id)
                        Row(Modifier.fillMaxWidth().clickable { emulatorFor = p }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(p.name, color = Ui.Text, modifier = Modifier.weight(1f))
                            Text(
                                buildString {
                                    append(chosen.name)
                                    if (chosen.usesCore) append(" · ").append(cfg?.retroarchCore ?: p.core)
                                    if (cfg?.emulatorId == null) append("  (auto)")
                                },
                                color = Ui.TextDim, style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        HorizontalDivider(color = Ui.GlassBorder)
                    }
                }

                // ------------------------------------------------------------ interface
                Section("Interface") {
                    Toggle("UI sounds", s.sounds) { v -> vm.updateSettings { it.copy(sounds = v) } }
                    Toggle("Background music", s.music) { v -> vm.updateSettings { it.copy(music = v) } }
                    if (s.music) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Music volume", color = Ui.Text, modifier = Modifier.width(140.dp))
                            var vol by remember(s.musicVolume) { mutableStateOf(s.musicVolume) }
                            Slider(
                                value = vol, onValueChange = { vol = it; vm.updateSettings { st -> st.copy(musicVolume = it) } },
                                valueRange = 0f..0.6f, modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Toggle("Swap A/B (confirm on the right button)", s.swapAB) { v -> vm.updateSettings { it.copy(swapAB = v) } }
                    Toggle("Show consoles with no games", s.showEmptyPlatforms) { v -> vm.updateSettings { it.copy(showEmptyPlatforms = v) } }
                }

                Section("About") {
                    Text(
                        "Metadata and art: ScreenScraper, TheGamesDB, SteamGridDB, libretro-thumbnails. " +
                            "Fonts: Cal Sans and Outfit (SIL Open Font License). ",
                        style = MaterialTheme.typography.bodySmall, color = Ui.TextDim,
                    )
                }
                Spacer(Modifier.height(30.dp))
            }
        }
    }

    emulatorFor?.let { p -> PlatformEmulatorDialog(vm, p, configs[p.id]?.emulatorId, configs[p.id]?.retroarchCore) { emulatorFor = null } }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Glass(Modifier.fillMaxWidth().widthIn(max = 900.dp), strong = true) {
        Column(Modifier.padding(18.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Ui.Text)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun Field(label: String, value: String, modifier: Modifier = Modifier, secret: Boolean = false, onChange: (String) -> Unit) {
    // local copy so typing isn't laggy while DataStore round-trips
    var text by remember(value) { mutableStateOf(value) }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it; onChange(it.trim()) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = if (secret) KeyboardOptions(keyboardType = KeyboardType.Password) else KeyboardOptions.Default,
        modifier = modifier,
    )
}

@Composable
private fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Ui.Text, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange)
    }
}

@Composable
private fun PlatformEmulatorDialog(vm: AppViewModel, p: Platform, current: String?, currentCore: String?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val options = remember(p.id) { Emulators.forPlatform(context, p.id) }
    var selected by remember { mutableStateOf(current) }
    var core by remember { mutableStateOf(currentCore ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(p.name) },
        text = {
            Column {
                LazyColumn(Modifier.heightIn(max = 260.dp)) {
                    item {
                        Row(Modifier.fillMaxWidth().clickable { selected = null }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = selected == null, onClick = { selected = null })
                            Text("Automatic (${Emulators.defaultFor(context, p.id).name})")
                        }
                    }
                    items(options) { (e, installed) ->
                        Row(Modifier.fillMaxWidth().clickable { selected = e.id }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = selected == e.id, onClick = { selected = e.id })
                            Text(e.name + if (installed) "" else "  (not installed)", color = if (installed) Ui.Text else Ui.TextFaint)
                        }
                    }
                }
                val usesCore = (Emulators.get(selected) ?: Emulators.defaultFor(context, p.id)).usesCore
                if (usesCore) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(core, { core = it }, singleLine = true,
                        label = { Text("RetroArch core (default: ${p.core ?: "none"})") })
                }
            }
        },
        confirmButton = { Button(onClick = { vm.setPlatformEmulator(p.id, selected, core); onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** content://…/tree/primary:ROMs -> /storage/emulated/0/ROMs ; XXXX-XXXX:ROMs -> /storage/XXXX-XXXX/ROMs */
private fun treeUriToPath(uri: Uri): String? = runCatching {
    val id = DocumentsContract.getTreeDocumentId(uri)
    val volume = id.substringBefore(':')
    val rel = id.substringAfter(':', "")
    val base = if (volume.equals("primary", true)) "/storage/emulated/0" else "/storage/$volume"
    if (rel.isEmpty()) base else "$base/$rel"
}.getOrNull()
