package com.slotted.app.launch

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import com.slotted.app.data.Platforms
import com.slotted.app.data.db.Game
import java.io.File

/** How the ROM is handed to the emulator. */
enum class RomArg { NONE, DATA_PATH, DATA_URI }

/**
 * An external emulator we can launch with an explicit intent.
 * Extras may contain the placeholders {path}, {uri}, {core}, {pkg}.
 * These match what ES-DE / Daijisho use; if an emulator changes its intent API, edit it here.
 */
data class EmulatorProfile(
    val id: String,
    val name: String,
    val pkg: String,
    val activity: String?,
    val action: String = Intent.ACTION_MAIN,
    val rom: RomArg = RomArg.NONE,
    val extras: Map<String, String> = emptyMap(),
    val platforms: Set<String>,
    val usesCore: Boolean = false,
)

object Emulators {
    private const val VIEW = Intent.ACTION_VIEW

    private fun retroarch(id: String, name: String, pkg: String) = EmulatorProfile(
        id, name, pkg, "com.retroarch.browser.retroactivity.RetroActivityFuture",
        extras = mapOf(
            "ROM" to "{path}",
            "LIBRETRO" to "/data/data/{pkg}/cores/{core}_libretro_android.so",
            "CONFIGFILE" to "/storage/emulated/0/Android/data/{pkg}/files/retroarch.cfg",
            "QUITFOCUS" to "",
        ),
        platforms = Platforms.all.filter { it.core != null }.map { it.id }.toSet(),
        usesCore = true,
    )

    val all: List<EmulatorProfile> = listOf(
        retroarch("retroarch64", "RetroArch (64-bit)", "com.retroarch.aarch64"),
        retroarch("retroarch", "RetroArch", "com.retroarch"),
        EmulatorProfile("dolphin", "Dolphin", "org.dolphinemu.dolphinemu", "org.dolphinemu.dolphinemu.ui.main.MainActivity",
            action = VIEW, extras = mapOf("AutoStartFile" to "{path}"), platforms = setOf("gc", "wii")),
        EmulatorProfile("ppsspp", "PPSSPP", "org.ppsspp.ppsspp", "org.ppsspp.ppsspp.PpssppActivity",
            action = VIEW, rom = RomArg.DATA_URI, platforms = setOf("psp")),
        EmulatorProfile("ppssppgold", "PPSSPP Gold", "org.ppsspp.ppssppgold", "org.ppsspp.ppsspp.PpssppActivity",
            action = VIEW, rom = RomArg.DATA_URI, platforms = setOf("psp")),
        EmulatorProfile("duckstation", "DuckStation", "com.github.stenzek.duckstation", "com.github.stenzek.duckstation.EmulationActivity",
            extras = mapOf("bootPath" to "{path}"), platforms = setOf("psx")),
        EmulatorProfile("nethersx2", "AetherSX2 / NetherSX2", "xyz.aethersx2.android", "xyz.aethersx2.android.EmulationActivity",
            extras = mapOf("bootPath" to "{path}"), platforms = setOf("ps2")),
        EmulatorProfile("melonds", "melonDS", "me.magnum.melonds", "me.magnum.melonds.ui.emulator.EmulatorActivity",
            extras = mapOf("uri" to "{uri}"), platforms = setOf("nds")),
        EmulatorProfile("flycast", "Flycast", "com.flycast.emulator", "com.flycast.emulator.MainActivity",
            action = VIEW, rom = RomArg.DATA_URI, platforms = setOf("dreamcast")),
        EmulatorProfile("azahar", "Azahar", "org.azahar_emu.azahar", "org.citra.citra_emu.activities.EmulationActivity",
            action = VIEW, rom = RomArg.DATA_URI, platforms = setOf("n3ds")),
        EmulatorProfile("m64plus", "Mupen64Plus FZ", "org.mupen64plusae.v3.fzurita", "paulscode.android.mupen64plusae.SplashActivity",
            action = VIEW, rom = RomArg.DATA_URI, platforms = setOf("n64")),
        // Fallback: let Android ask which installed app should open the file.
        EmulatorProfile("chooser", "Ask every time (Open with…)", "", null,
            action = VIEW, rom = RomArg.DATA_URI, platforms = Platforms.all.map { it.id }.toSet()),
    )

    private val byId = all.associateBy { it.id }
    fun get(id: String?) = id?.let { byId[it] }

    /** Sensible default: a dedicated emulator if installed, else RetroArch, else the chooser. */
    val preferred = mapOf(
        "gc" to "dolphin", "wii" to "dolphin", "psp" to "ppsspp", "ps2" to "nethersx2",
        "nds" to "melonds", "n3ds" to "azahar", "dreamcast" to "flycast",
    )

    fun isInstalled(context: Context, p: EmulatorProfile): Boolean {
        if (p.pkg.isEmpty()) return true
        return try {
            context.packageManager.getPackageInfo(p.pkg, 0); true
        } catch (_: PackageManager.NameNotFoundException) { false }
    }

    fun forPlatform(context: Context, platformId: String): List<Pair<EmulatorProfile, Boolean>> =
        all.filter { platformId in it.platforms }.map { it to isInstalled(context, it) }

    fun defaultFor(context: Context, platformId: String): EmulatorProfile {
        get(preferred[platformId])?.takeIf { isInstalled(context, it) }?.let { return it }
        all.firstOrNull { it.usesCore && platformId in it.platforms && isInstalled(context, it) }?.let { return it }
        return byId.getValue("chooser")
    }
}

class GameLauncher(private val context: Context) {
    sealed interface Result {
        data object Ok : Result
        data class Failed(val reason: String) : Result
    }

    fun launch(game: Game, profile: EmulatorProfile, core: String?): Result {
        val file = File(game.path)
        if (!file.exists()) return Result.Failed("ROM file not found:\n${game.path}")
        val uri: Uri = try {
            FileProvider.getUriForFile(context, "${context.packageName}.roms", file)
        } catch (e: IllegalArgumentException) {
            Uri.fromFile(file)
        }
        val platformCore = core ?: Platforms.get(game.platformId)?.core
        if (profile.usesCore && platformCore == null) return Result.Failed("No RetroArch core set for this system")

        fun fill(v: String) = v.replace("{path}", file.absolutePath)
            .replace("{uri}", uri.toString())
            .replace("{core}", platformCore ?: "")
            .replace("{pkg}", profile.pkg)

        val intent = Intent(profile.action).apply {
            if (profile.pkg.isNotEmpty() && profile.activity != null) component = ComponentName(profile.pkg, profile.activity)
            when (profile.rom) {
                RomArg.DATA_URI -> setDataAndType(uri, "application/octet-stream")
                RomArg.DATA_PATH -> data = Uri.fromFile(file)
                RomArg.NONE -> Unit
            }
            profile.extras.forEach { (k, v) -> putExtra(k, fill(v)) }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (profile.pkg.isNotEmpty()) context.grantUriPermission(profile.pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)

        return try {
            val toStart = if (profile.pkg.isEmpty()) Intent.createChooser(intent, "Play ${game.title} with…")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) else intent
            context.startActivity(toStart)
            Result.Ok
        } catch (e: ActivityNotFoundException) {
            Result.Failed("${profile.name} isn't installed or doesn't accept this launch.")
        } catch (e: SecurityException) {
            Result.Failed("${profile.name} refused the launch: ${e.message}")
        }
    }
}
