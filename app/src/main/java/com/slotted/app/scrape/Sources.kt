package com.slotted.app.scrape

import android.net.Uri
import com.slotted.app.data.AppSettings
import com.slotted.app.data.Platform
import com.slotted.app.data.db.Game
import kotlinx.serialization.json.JsonElement
import java.net.URLEncoder

/** What a source found for a game. Media fields are remote URLs; the manager downloads them. */
data class ScrapeResult(
    val source: String,
    val title: String? = null,
    val description: String? = null,
    val developer: String? = null,
    val publisher: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val players: String? = null,
    val rating: Float? = null,
    val box: String? = null,
    val screenshot: String? = null,
    val logo: String? = null,
    val hero: String? = null,
    val icon: String? = null,
    val headers: Map<String, String> = emptyMap(),
)

/** A piece of art offered in the manual art picker. */
data class ArtCandidate(val url: String, val thumb: String, val source: String, val kind: String)

class ScrapeAuthException(message: String) : Exception(message)

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
private fun yearOf(s: String?) = s?.let { Regex("(19|20)\\d\\d").find(it)?.value?.toIntOrNull() }

// ------------------------------------------------------------------------------------------ ScreenScraper

/**
 * ScreenScraper API v2 (https://www.screenscraper.fr/webapi2.php).
 * Requires developer credentials (devid / devpassword, free on request from the ScreenScraper forum)
 * plus, optionally, the user's own account for higher quotas.
 */
class ScreenScraperSource(private val s: AppSettings) {
    private val regions get() = listOf(s.region, "wor", "us", "eu", "ss", "jp").distinct()

    suspend fun lookup(game: Game, platform: Platform, titleOverride: String? = null): ScrapeResult? {
        val sys = platform.ssId ?: return null
        val url = buildString {
            append("https://api.screenscraper.fr/api2/jeuInfos.php?output=json&softname=Slotted")
            append("&devid=").append(enc(s.ssDevId)).append("&devpassword=").append(enc(s.ssDevPassword))
            if (s.ssUser.isNotBlank()) append("&ssid=").append(enc(s.ssUser)).append("&sspassword=").append(enc(s.ssPassword))
            append("&systemeid=").append(sys).append("&romtype=rom")
            append("&romnom=").append(enc(titleOverride ?: game.fileName))
            if (titleOverride == null) {
                if (game.sizeBytes > 0) append("&romtaille=").append(game.sizeBytes)
                game.crc32?.let { append("&crc=").append(it) }
            }
        }
        val root = try {
            Http.getJson(url)
        } catch (e: HttpException) {
            when (e.code) {
                404 -> return null
                401, 403 -> throw ScrapeAuthException("ScreenScraper rejected the credentials")
                429, 430, 431 -> throw ScrapeAuthException("ScreenScraper quota reached, try again later")
                else -> throw e
            }
        }
        val jeu = root["response"]["jeu"] ?: return null
        val medias = jeu["medias"].arr

        fun byRegion(list: List<JsonElement>, key: String = "region"): JsonElement? =
            regions.firstNotNullOfOrNull { r -> list.firstOrNull { it[key].str == r } } ?: list.firstOrNull()

        fun media(vararg types: String): String? = types.firstNotNullOfOrNull { t ->
            byRegion(medias.filter { it["type"].str == t })?.get("url").str
        }

        val synopsis = jeu["synopsis"].arr.let { l ->
            l.firstOrNull { it["langue"].str == s.language } ?: l.firstOrNull { it["langue"].str == "en" } ?: l.firstOrNull()
        }
        val genre = jeu["genres"].arr.firstOrNull()?.get("noms").arr.let { l ->
            l.firstOrNull { it["langue"].str == s.language } ?: l.firstOrNull { it["langue"].str == "en" }
        }
        return ScrapeResult(
            source = "ScreenScraper",
            title = byRegion(jeu["noms"].arr)?.get("text").str,
            description = synopsis?.get("text").str,
            developer = jeu["developpeur"]["text"].str,
            publisher = jeu["editeur"]["text"].str,
            genre = genre?.get("text").str,
            year = yearOf(byRegion(jeu["dates"].arr)?.get("text").str),
            players = jeu["joueurs"]["text"].str,
            rating = jeu["note"]["text"].str?.toFloatOrNull()?.div(20f),
            box = media("box-2D", "box-2D-side"),
            screenshot = media("ss", "sstitle"),
            logo = media("wheel-hd", "wheel", "screenmarquee"),
            hero = media("fanart", "screenmarquee"),
        )
    }
}

// ------------------------------------------------------------------------------------------ TheGamesDB

/** TheGamesDB v1 API (https://api.thegamesdb.net) - needs a free API key. */
class TheGamesDbSource(private val key: String) {
    private val base = "https://api.thegamesdb.net/v1"
    private var genres: Map<String, String>? = null

    private suspend fun genreNames(): Map<String, String> = genres ?: runCatching {
        val r = Http.getJson("$base/Genres?apikey=${enc(key)}")
        r["data"]["genres"].obj?.mapValues { it.value["name"].str ?: "" } ?: emptyMap()
    }.getOrDefault(emptyMap()).also { genres = it }

    private suspend fun search(name: String, platform: Platform?): JsonElement {
        val url = "$base/Games/ByGameName?apikey=${enc(key)}&name=${enc(name)}" +
            "&fields=players,publishers,genres,overview,rating,developers&include=boxart" +
            (platform?.tgdbId?.let { "&filter%5Bplatform%5D=$it" } ?: "")
        return try {
            Http.getJson(url)
        } catch (e: HttpException) {
            if (e.code == 401 || e.code == 403) throw ScrapeAuthException("TheGamesDB rejected the API key")
            throw e
        }
    }

    suspend fun lookup(game: Game, platform: Platform, titleOverride: String? = null): ScrapeResult? {
        val title = titleOverride ?: game.title
        val r = search(title, platform)
        val games = r["data"]["games"].arr
        val best = games.maxByOrNull { similarity(it["game_title"].str ?: "", title) } ?: return null
        if (similarity(best["game_title"].str ?: "", title) < 0.6) return null
        val id = best["id"].str ?: return null

        val boxBase = r["include"]["boxart"]["base_url"]["large"].str
        val box = r["include"]["boxart"]["data"][id].arr
            .firstOrNull { it["side"].str == "front" }?.get("filename").str
            ?.let { boxBase + it }

        // Extra images: fanart, clear logo, screenshot
        var hero: String? = null; var logo: String? = null; var shot: String? = null
        runCatching {
            val img = Http.getJson("$base/Games/Images?apikey=${enc(key)}&games_id=$id")
            val imgBase = img["data"]["base_url"]["original"].str ?: ""
            val list = img["data"]["images"][id].arr
            fun first(type: String) = list.firstOrNull { it["type"].str == type }?.get("filename").str?.let { imgBase + it }
            hero = first("fanart"); logo = first("clearlogo"); shot = first("screenshot")
        }
        val gNames = genreNames()
        val genre = best["genres"].arr.mapNotNull { g -> g.str?.let { gNames[it] } }.firstOrNull()
        val players = best["players"].str?.let { if (it == "1") "1" else "1-$it" }
        return ScrapeResult(
            source = "TheGamesDB",
            title = best["game_title"].str,
            description = best["overview"].str,
            genre = genre,
            year = yearOf(best["release_date"].str),
            players = players,
            box = box, screenshot = shot, logo = logo, hero = hero,
        )
    }

    suspend fun art(query: String, platform: Platform?): List<ArtCandidate> {
        val r = search(query, platform)
        val baseLarge = r["include"]["boxart"]["base_url"]["large"].str ?: return emptyList()
        val baseThumb = r["include"]["boxart"]["base_url"]["thumb"].str ?: baseLarge
        val data = r["include"]["boxart"]["data"].obj ?: return emptyList()
        return data.values.flatMap { it.arr }.filter { it["side"].str == "front" }.mapNotNull { a ->
            val f = a["filename"].str ?: return@mapNotNull null
            ArtCandidate(baseLarge + f, baseThumb + f, "TheGamesDB", "box")
        }.take(24)
    }
}

// ------------------------------------------------------------------------------------------ SteamGridDB

/** SteamGridDB (https://www.steamgriddb.com/api/v2) - grids, heroes and logos. Needs a free API key. */
class SteamGridDbSource(private val key: String) {
    private val base = "https://www.steamgriddb.com/api/v2"
    private val auth get() = mapOf("Authorization" to "Bearer $key")

    private suspend fun findId(title: String): String? {
        val r = try {
            Http.getJson("$base/search/autocomplete/${Uri.encode(title)}", auth)
        } catch (e: HttpException) {
            if (e.code == 401) throw ScrapeAuthException("SteamGridDB rejected the API key")
            if (e.code == 404) return null
            throw e
        }
        val best = r["data"].arr.maxByOrNull { similarity(it["name"].str ?: "", title) } ?: return null
        if (similarity(best["name"].str ?: "", title) < 0.6) return null
        return best["id"].str
    }

    private suspend fun first(path: String): String? = runCatching {
        Http.getJson("$base/$path", auth)["data"][0]["url"].str
    }.getOrNull()

    suspend fun lookup(game: Game, titleOverride: String? = null): ScrapeResult? {
        val id = findId(titleOverride ?: game.title) ?: return null
        return ScrapeResult(
            source = "SteamGridDB",
            box = first("grids/game/$id?dimensions=600x900"),
            hero = first("heroes/game/$id"),
            logo = first("logos/game/$id"),
            icon = first("icons/game/$id"),
        )
    }

    suspend fun art(query: String): List<ArtCandidate> {
        val id = findId(query) ?: return emptyList()
        val out = ArrayList<ArtCandidate>()
        for ((path, kind) in listOf("grids/game/$id?dimensions=600x900" to "box", "grids/game/$id" to "box", "heroes/game/$id" to "hero", "logos/game/$id" to "logo", "icons/game/$id" to "icon")) {
            runCatching {
                Http.getJson("$base/$path", auth)["data"].arr.take(12).forEach { g ->
                    val url = g["url"].str ?: return@forEach
                    out += ArtCandidate(url, g["thumb"].str ?: url, "SteamGridDB", kind)
                }
            }
        }
        return out.distinctBy { it.url }
    }
}

// ------------------------------------------------------------------------------------------ libretro

/**
 * libretro-thumbnails (https://thumbnails.libretro.com) - free, keyless, matched by No-Intro / Redump file name.
 * Works great for well-named sets, and is always used as a fallback for box art and screenshots.
 */
object LibretroThumbs {
    private fun sanitize(name: String) = name.replace(Regex("[&*/:`<>?\\\\|\"]"), "_")

    fun urls(platform: Platform, game: Game, titleOverride: String? = null): Map<String, String> {
        val sys = platform.libretro ?: return emptyMap()
        val name = sanitize(titleOverride ?: game.fileName.substringBeforeLast('.'))
        fun u(kind: String) = "https://thumbnails.libretro.com/${Uri.encode(sys)}/$kind/${Uri.encode(name)}.png"
        return mapOf("box" to u("Named_Boxarts"), "screenshot" to u("Named_Snaps"), "title" to u("Named_Titles"))
    }
}
