package com.slotted.app.ui

import android.app.Application
import android.os.Build
import android.os.Environment
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.slotted.app.container
import com.slotted.app.data.AppSettings
import com.slotted.app.data.Platform
import com.slotted.app.data.Platforms
import com.slotted.app.data.db.Game
import com.slotted.app.data.db.PlatformConfig
import com.slotted.app.launch.EmulatorProfile
import com.slotted.app.launch.Emulators
import com.slotted.app.launch.GameLauncher
import com.slotted.app.ui.common.Sfx
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

sealed interface Screen {
    data object Home : Screen
    data class Shelf(val collection: String) : Screen // a platform id, or FAVORITES / RECENT
    data class Detail(val gameId: Long) : Screen
    data object Settings : Screen
    data object Search : Screen
}

const val FAVORITES = "__favorites"
const val RECENT = "__recent"

/** A tile on the home carousel. */
data class HomeTile(
    val id: String,
    val title: String,
    val subtitle: String,
    val count: Int,
    val accent: Long,
    val covers: List<String>,
    val platform: Platform?,
)

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val c = app.container
    val dao = c.db.games()
    val configDao = c.db.platformConfig()
    val scanner = c.scanner
    val scraper = c.scraper
    val sounds = c.sounds

    // ---------------------------------------------------------------- navigation
    val backStack = mutableStateListOf<Screen>(Screen.Home)
    val screen get() = backStack.last()
    val toast = mutableStateOf<String?>(null)

    /** Remembers where the shelf was so coming back from a game lands on the same cartridge. */
    val shelfFocus = HashMap<String, Int>()
    var homeFocus = 0

    fun navigate(s: Screen) { sounds.play(Sfx.Open); backStack.add(s) }
    fun back(): Boolean {
        if (backStack.size <= 1) return false
        sounds.play(Sfx.Back); backStack.removeAt(backStack.lastIndex); return true
    }

    // ---------------------------------------------------------------- data
    val settings: StateFlow<AppSettings> = c.settings.flow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val configs: StateFlow<Map<String, PlatformConfig>> = configDao.all()
        .mapLatest { l -> l.associateBy { it.platformId } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val recent: StateFlow<List<Game>> = dao.recent(20).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val homeTiles: StateFlow<List<HomeTile>> = combine(dao.platformCounts(), settings, dao.favorites(), recent) { counts, s, favs, rec ->
        Triple(counts.associate { it.platformId to it.count }, s, favs to rec)
    }.mapLatest { (counts, s, fr) ->
        val (favs, rec) = fr
        val tiles = ArrayList<HomeTile>()
        if (rec.isNotEmpty()) tiles += HomeTile(RECENT, "Recently Played", "Jump back in", rec.size, 0xFF7C8CFF,
            rec.mapNotNull { it.boxArt }.take(3), null)
        if (favs.isNotEmpty()) tiles += HomeTile(FAVORITES, "Favorites", "Your top shelf", favs.size, 0xFFFF5D8F,
            favs.mapNotNull { it.boxArt }.take(3), null)
        for (p in Platforms.all) {
            val n = counts[p.id] ?: 0
            if (n == 0 && !s.showEmptyPlatforms) continue
            val covers = if (n > 0) dao.coverSample(p.id).mapNotNull { it.boxArt } else emptyList()
            tiles += HomeTile(p.id, p.name, "${p.maker} · ${p.year}", n, p.accent, covers, p)
        }
        tiles
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun gamesFor(collection: String): Flow<List<Game>> = when (collection) {
        FAVORITES -> dao.favorites()
        RECENT -> dao.recent(50)
        else -> dao.gamesFor(collection)
    }

    fun search(q: String): Flow<List<Game>> = if (q.isBlank()) flowOf(emptyList()) else dao.search(q.trim())

    fun collectionTitle(collection: String) = when (collection) {
        FAVORITES -> "Favorites"
        RECENT -> "Recently Played"
        else -> Platforms.get(collection)?.name ?: collection
    }

    fun collectionAccent(collection: String): Long = when (collection) {
        FAVORITES -> 0xFFFF5D8F
        RECENT -> 0xFF7C8CFF
        else -> Platforms.get(collection)?.accent ?: 0xFF7C8CFF
    }

    /** <first ROM root>/_models - drop custom .glb models here to replace the built-in ones. */
    fun modelOverrideDir(): File? = settings.value.romRoots.firstOrNull()?.let { File(it, "_models") }?.takeIf { it.isDirectory }

    // ---------------------------------------------------------------- actions
    fun toggleFavorite(game: Game) = viewModelScope.launch { sounds.play(Sfx.Select); dao.toggleFavorite(game.id) }

    fun emulatorFor(game: Game): EmulatorProfile {
        val ctx = getApplication<Application>()
        Emulators.get(game.emulatorOverride)?.let { return it }
        Emulators.get(configs.value[game.platformId]?.emulatorId)?.let { return it }
        return Emulators.defaultFor(ctx, game.platformId)
    }

    fun launch(game: Game) {
        val profile = emulatorFor(game)
        val core = configs.value[game.platformId]?.retroarchCore
        when (val r = GameLauncher(getApplication()).launch(game, profile, core)) {
            GameLauncher.Result.Ok -> viewModelScope.launch { dao.markPlayed(game.id) }
            is GameLauncher.Result.Failed -> toast.value = r.reason
        }
    }

    fun setPlatformEmulator(platformId: String, emulatorId: String?, core: String?) = viewModelScope.launch {
        val cur = configDao.get(platformId) ?: PlatformConfig(platformId)
        configDao.upsert(cur.copy(emulatorId = emulatorId, retroarchCore = core?.takeIf { it.isNotBlank() }))
    }

    fun setGameEmulator(game: Game, emulatorId: String?) = viewModelScope.launch {
        dao.get(game.id)?.let { dao.update(it.copy(emulatorOverride = emulatorId)) }
    }

    fun updateGame(game: Game) = viewModelScope.launch { dao.update(game) }

    fun updateSettings(f: (AppSettings) -> AppSettings) = viewModelScope.launch { c.settings.update(f) }

    fun rescan(thenScrape: Boolean = true) = viewModelScope.launch {
        scanner.scan(settings.value.romRoots)
        if (thenScrape) scraper.scrapeAll(force = false)
    }

    fun hasStorageAccess(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        androidx.core.content.ContextCompat.checkSelfPermission(
            getApplication(), android.Manifest.permission.READ_EXTERNAL_STORAGE,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    init {
        viewModelScope.launch { settings.collect { sounds.enabled = it.sounds } }
    }
}
