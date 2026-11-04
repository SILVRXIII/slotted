package com.slotted.app.scrape

import android.content.Context
import android.util.Log
import com.slotted.app.data.AppSettings
import com.slotted.app.data.Platforms
import com.slotted.app.data.SettingsStore
import com.slotted.app.data.db.Game
import com.slotted.app.data.db.GameDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class ScrapeState(
    val running: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val current: String = "",
    val matched: Int = 0,
    val message: String = "",
)

/**
 * Multi-source scraper. Order per game:
 *   1. SteamGridDB (if API key) - art first: box grid, hero, logo, icon
 *   2. ScreenScraper (if developer credentials are set) - metadata + any missing art, matched by CRC/name
 *   3. TheGamesDB (if API key and ScreenScraper found nothing) - metadata + art
 *   4. libretro-thumbnails - free box art + screenshot fallback by file name
 * Media is saved under files/media/<platform>/<gameId>/.
 */
class ScrapeManager(
    private val context: Context,
    private val dao: GameDao,
    private val settings: SettingsStore,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(ScrapeState())
    val state: StateFlow<ScrapeState> = _state
    private var job: Job? = null

    fun mediaDir(game: Game) = File(context.filesDir, "media/${game.platformId}/${game.id}")

    fun scrapeAll(force: Boolean = false, platformId: String? = null) {
        if (job?.isActive == true) return
        job = scope.launch {
            val s = settings.current()
            val games = if (platformId != null) dao.toScrapeFor(platformId, force) else dao.toScrape(force)
            _state.value = ScrapeState(true, 0, games.size, message = "Starting…")
            var matched = 0
            for ((i, g) in games.withIndex()) {
                if (!isActive) break
                _state.value = _state.value.copy(done = i, current = g.title)
                try {
                    if (scrapeOne(g, s)) matched++
                } catch (e: ScrapeAuthException) {
                    _state.value = _state.value.copy(running = false, message = e.message ?: "Auth error")
                    return@launch
                } catch (e: Exception) {
                    Log.w(TAG, "scrape failed for ${g.title}", e)
                }
                _state.value = _state.value.copy(matched = matched)
                if (s.hasScreenScraper) delay(1200) // stay inside ScreenScraper's free-tier thread limit
            }
            _state.value = ScrapeState(false, games.size, games.size, matched = matched,
                message = "Scraped ${games.size} games, matched $matched")
        }
    }

    fun cancel() { job?.cancel(); _state.value = _state.value.copy(running = false, message = "Cancelled") }

    /** Scrapes one game. Returns true if any source matched. */
    suspend fun scrapeOne(game: Game, s: AppSettings? = null, titleOverride: String? = null): Boolean {
        val st = s ?: settings.current()
        val platform = Platforms.get(game.platformId) ?: return false
        val results = ArrayList<ScrapeResult>()

        // 1. SteamGridDB first: its art (grid/box, hero, logo, icon) wins whenever it has something
        if (st.sgdbKey.isNotBlank()) {
            runCatching { SteamGridDbSource(st.sgdbKey).lookup(game, titleOverride) }.getOrNull()?.let { results += it }
        }
        // 2. then ScreenScraper, else TheGamesDB, for metadata and any art SteamGridDB didn't have
        val before = results.size
        if (st.hasScreenScraper) ScreenScraperSource(st).lookup(game, platform, titleOverride)?.let { results += it }
        if (results.size == before && st.tgdbKey.isNotBlank()) {
            TheGamesDbSource(st.tgdbKey).lookup(game, platform, titleOverride)?.let { results += it }
        }

        fun <T : Any> pick(f: (ScrapeResult) -> T?): T? = results.firstNotNullOfOrNull(f)

        val dir = mediaDir(game)
        suspend fun fetch(kind: String, url: String?, fallback: String? = null): String? {
            val existing = when (kind) {
                "box" -> game.boxArt; "screenshot" -> game.screenshot; "logo" -> game.logo; "hero" -> game.hero; "icon" -> game.icon; else -> null
            }
            for (u in listOfNotNull(url, fallback)) {
                val dest = File(dir, "$kind.${extOf(u)}")
                if (runCatching { Http.download(u, dest) }.getOrDefault(false)) return dest.absolutePath
            }
            return existing
        }

        val thumbs = LibretroThumbs.urls(platform, game)
        val box = fetch("box", pick { it.box }, thumbs["box"])
        val shot = fetch("screenshot", pick { it.screenshot }, thumbs["screenshot"])
        val logo = fetch("logo", pick { it.logo })
        val hero = fetch("hero", pick { it.hero })
        val icon = fetch("icon", pick { it.icon })

        val base = dao.get(game.id) ?: game // re-read so edits made while scraping (favorites etc.) survive
        val updated = base.copy(
            title = pick { it.title }?.takeIf { titleOverride != null || base.title.isBlank() || !base.scraped } ?: base.title,
            description = pick { it.description } ?: base.description,
            developer = pick { it.developer } ?: base.developer,
            publisher = pick { it.publisher } ?: base.publisher,
            genre = pick { it.genre } ?: base.genre,
            releaseYear = pick { it.year } ?: base.releaseYear,
            players = pick { it.players } ?: base.players,
            rating = pick { it.rating } ?: base.rating,
            boxArt = box, screenshot = shot, logo = logo, hero = hero, icon = icon,
            scraped = true,
            scrapeSource = results.joinToString { it.source }.ifBlank { if (box != null) "libretro" else null },
        )
        dao.update(updated)
        return results.isNotEmpty() || box != null
    }

    /** Manual art search across every configured source. */
    suspend fun searchArt(game: Game, query: String): List<ArtCandidate> {
        val st = settings.current()
        val platform = Platforms.get(game.platformId)
        val out = ArrayList<ArtCandidate>()
        if (platform != null) {
            val t = LibretroThumbs.urls(platform, game, query.takeIf { it != game.title })
            t["box"]?.let { out += ArtCandidate(it, it, "libretro", "box") }
        }
        if (st.sgdbKey.isNotBlank()) runCatching { out += SteamGridDbSource(st.sgdbKey).art(query) }
        if (st.tgdbKey.isNotBlank()) runCatching { out += TheGamesDbSource(st.tgdbKey).art(query, platform) }
        return out
    }

    /** Applies a picked image. target: "box", "icon", "hero", "logo". */
    suspend fun applyArt(game: Game, candidate: ArtCandidate, target: String): Boolean {
        val dest = File(mediaDir(game), "$target-${System.currentTimeMillis()}.${extOf(candidate.url)}")
        if (!Http.download(candidate.url, dest)) return false
        val fresh = dao.get(game.id) ?: return false
        dao.update(
            when (target) {
                "icon" -> fresh.copy(icon = dest.absolutePath)
                "hero" -> fresh.copy(hero = dest.absolutePath)
                "logo" -> fresh.copy(logo = dest.absolutePath)
                else -> fresh.copy(boxArt = dest.absolutePath)
            }
        )
        return true
    }

    private fun extOf(url: String): String {
        val e = url.substringBefore('?').substringAfterLast('.', "png").lowercase()
        return if (e in setOf("png", "jpg", "jpeg", "webp", "gif")) e else "png"
    }

    companion object { private const val TAG = "ScrapeManager" }
}
