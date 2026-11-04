package com.slotted.app.data

import com.slotted.app.data.db.Game
import com.slotted.app.data.db.GameDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipFile

data class ScanState(val running: Boolean = false, val message: String = "", val found: Int = 0)

/**
 * Scans ROM roots laid out like ES-DE / RetroArch playlists:
 *   <root>/snes/Chrono Trigger (USA).sfc
 *   <root>/psx/Final Fantasy VII/Final Fantasy VII (USA).m3u
 * Each sub-folder whose name matches a platform alias becomes that platform's "folder" on the home screen.
 */
class LibraryScanner(private val dao: GameDao) {
    private val _state = MutableStateFlow(ScanState())
    val state: StateFlow<ScanState> = _state

    suspend fun scan(roots: Set<String>) = withContext(Dispatchers.IO) {
        _state.value = ScanState(true, "Looking for ROM folders…")
        val existing = dao.allGames().associateBy { it.path }
        val seen = HashSet<String>()
        val newGames = ArrayList<Game>()

        for (rootPath in roots) {
            val root = File(rootPath)
            val dirs = root.listFiles()?.filter { it.isDirectory } ?: continue
            for (dir in dirs) {
                val platform = Platforms.forFolder(dir.name) ?: continue
                _state.value = _state.value.copy(message = "Scanning ${platform.name}…")
                for (file in collectRoms(dir, platform)) {
                    val path = file.absolutePath
                    seen += path
                    if (path in existing) continue
                    newGames += Game(
                        platformId = platform.id,
                        path = path,
                        fileName = file.name,
                        title = cleanTitle(file),
                        sizeBytes = file.length(),
                        crc32 = crcOf(file),
                    )
                    _state.value = _state.value.copy(found = _state.value.found + 1)
                }
            }
        }
        if (newGames.isNotEmpty()) dao.insertAll(newGames)
        val removed = existing.values.filter { it.path !in seen }.map { it.id }
        if (removed.isNotEmpty()) dao.deleteIds(removed)
        _state.value = ScanState(false, "Added ${newGames.size}, removed ${removed.size}", newGames.size)
    }

    private fun collectRoms(dir: File, platform: Platform): List<File> {
        val files = dir.walkTopDown()
            .maxDepth(3)
            .onEnter { !it.name.startsWith(".") && !it.name.startsWith("_") && it.name !in IGNORED_DIRS }
            .filter { it.isFile && it.extension.lowercase() in platform.extensions }
            .toList()

        // Multi-file disc images: prefer .m3u > .cue/.gdi/.ccd, and hide files they reference.
        val referenced = HashSet<String>()
        for (f in files) {
            when (f.extension.lowercase()) {
                "m3u", "cue", "gdi", "ccd" -> runCatching {
                    f.readLines().forEach { line ->
                        REF_REGEX.findAll(line).forEach { m ->
                            referenced += File(f.parentFile, m.value.trim('"')).absolutePath
                        }
                        val trimmed = line.trim()
                        if (f.extension.equals("m3u", true) && trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                            referenced += File(f.parentFile, trimmed).absolutePath
                        }
                    }
                }
            }
        }
        return files.filter { it.absolutePath !in referenced }
    }

    companion object {
        private val IGNORED_DIRS = setOf("media", "images", "videos", "manuals", "downloaded_media", "saves", "states")
        private val REF_REGEX = Regex("\"[^\"]+\\.(bin|img|iso|raw|wav|cue|gdi)\"", RegexOption.IGNORE_CASE)
        private val TAGS = Regex("\\s*[\\(\\[][^\\)\\]]*[\\)\\]]")

        fun cleanTitle(file: File): String {
            var name = file.nameWithoutExtension
            name = TAGS.replace(name, "").replace('_', ' ').trim()
            // "Legend of Zelda, The - A Link..." -> "The Legend of Zelda - A Link..."
            Regex("^(.*), (The|A|An)( - .*)?$").find(name)?.let { m ->
                name = "${m.groupValues[2]} ${m.groupValues[1]}${m.groupValues[3]}"
            }
            return name.ifBlank { file.nameWithoutExtension }
        }

        /** CRC32 for ScreenScraper matching. Uses the stored entry CRC for single-file zips. */
        fun crcOf(file: File): String? = runCatching {
            when {
                file.extension.equals("zip", true) -> ZipFile(file).use { z ->
                    val entries = z.entries().toList().filter { !it.isDirectory }
                    entries.singleOrNull()?.crc?.takeIf { it >= 0 }?.let { "%08X".format(it) }
                }
                file.length() <= 32L * 1024 * 1024 -> {
                    val crc = CRC32()
                    file.inputStream().buffered(1 shl 16).use { input ->
                        val buf = ByteArray(1 shl 16)
                        while (true) {
                            val n = input.read(buf); if (n < 0) break
                            crc.update(buf, 0, n)
                        }
                    }
                    "%08X".format(crc.value)
                }
                else -> null
            }
        }.getOrNull()
    }
}
