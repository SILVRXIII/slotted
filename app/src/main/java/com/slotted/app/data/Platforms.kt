package com.slotted.app.data

/**
 * Every console Slotted knows about.
 *
 * folders      - ROM sub-folder names that map to this platform (ES-DE / RetroArch style, case-insensitive)
 * model        - 3D model in assets/models (see tools/gen_models.py)
 * ssId         - ScreenScraper "systemeid"
 * tgdbId       - TheGamesDB platform id
 * libretro     - libretro-thumbnails system folder name
 * core         - default RetroArch core (without _libretro_android.so)
 */
data class Platform(
    val id: String,
    val name: String,
    val maker: String,
    val year: Int,
    val folders: List<String>,
    val extensions: Set<String>,
    val model: String,
    val accent: Long,
    val ssId: Int?,
    val tgdbId: Int?,
    val libretro: String?,
    val core: String?,
)

object Platforms {
    private val zip = setOf("zip", "7z")

    val all: List<Platform> = listOf(
        Platform("nes", "Nintendo Entertainment System", "Nintendo", 1985, listOf("nes", "famicom", "fc"),
            setOf("nes", "fds", "unf", "unif") + zip, "nes", 0xFFD32F2F, 3, 7,
            "Nintendo - Nintendo Entertainment System", "fceumm"),
        Platform("snes", "Super Nintendo", "Nintendo", 1990, listOf("snes", "sfc", "superfamicom", "supernintendo"),
            setOf("sfc", "smc", "fig", "swc", "bs") + zip, "snes", 0xFF7E57C2, 4, 6,
            "Nintendo - Super Nintendo Entertainment System", "snes9x"),
        Platform("n64", "Nintendo 64", "Nintendo", 1996, listOf("n64", "nintendo64"),
            setOf("n64", "z64", "v64") + zip, "n64", 0xFF2E7D32, 14, 3,
            "Nintendo - Nintendo 64", "mupen64plus_next_gles3"),
        Platform("gb", "Game Boy", "Nintendo", 1989, listOf("gb", "gameboy"),
            setOf("gb", "dmg") + zip, "gb", 0xFF8BC34A, 9, 4,
            "Nintendo - Game Boy", "gambatte"),
        Platform("gbc", "Game Boy Color", "Nintendo", 1998, listOf("gbc", "gameboycolor"),
            setOf("gbc", "cgb") + zip, "gbc", 0xFFAB47BC, 10, 41,
            "Nintendo - Game Boy Color", "gambatte"),
        Platform("gba", "Game Boy Advance", "Nintendo", 2001, listOf("gba", "gameboyadvance"),
            setOf("gba", "agb") + zip, "gba", 0xFF3949AB, 12, 5,
            "Nintendo - Game Boy Advance", "mgba"),
        Platform("nds", "Nintendo DS", "Nintendo", 2004, listOf("nds", "ds"),
            setOf("nds", "dsi") + zip, "dscard", 0xFF546E7A, 15, 8,
            "Nintendo - Nintendo DS", "melonds"),
        Platform("n3ds", "Nintendo 3DS", "Nintendo", 2011, listOf("3ds", "n3ds"),
            setOf("3ds", "cci", "cxi", "cia", "3dsx", "app"), "dscard", 0xFFE53935, 17, 4912,
            "Nintendo - Nintendo 3DS", "citra"),
        Platform("gc", "GameCube", "Nintendo", 2001, listOf("gc", "gamecube", "ngc"),
            setOf("iso", "gcm", "gcz", "rvz", "ciso", "dol", "m3u"), "minidisc", 0xFF5E35B1, 13, 2,
            "Nintendo - GameCube", "dolphin"),
        Platform("wii", "Wii", "Nintendo", 2006, listOf("wii"),
            setOf("iso", "wbfs", "rvz", "gcz", "ciso", "wad", "m3u"), "dvd", 0xFF29B6F6, 16, 9,
            "Nintendo - Wii", "dolphin"),
        Platform("vb", "Virtual Boy", "Nintendo", 1995, listOf("virtualboy", "vb"),
            setOf("vb", "vboy") + zip, "gb", 0xFFC62828, 11, 4918,
            "Nintendo - Virtual Boy", "mednafen_vb"),
        Platform("genesis", "Sega Genesis / Mega Drive", "Sega", 1988, listOf("genesis", "megadrive", "md"),
            setOf("md", "gen", "smd", "bin") + zip, "genesis", 0xFF1E88E5, 1, 18,
            "Sega - Mega Drive - Genesis", "genesis_plus_gx"),
        Platform("sms", "Sega Master System", "Sega", 1985, listOf("mastersystem", "sms"),
            setOf("sms") + zip, "mastersystem", 0xFFE53935, 2, 35,
            "Sega - Master System - Mark III", "genesis_plus_gx"),
        Platform("gg", "Sega Game Gear", "Sega", 1990, listOf("gamegear", "gg"),
            setOf("gg") + zip, "gamegear", 0xFF00897B, 21, 20,
            "Sega - Game Gear", "genesis_plus_gx"),
        Platform("segacd", "Sega CD / Mega-CD", "Sega", 1991, listOf("segacd", "megacd"),
            setOf("cue", "chd", "iso", "m3u"), "cd", 0xFF1565C0, 20, 21,
            "Sega - Mega-CD - Sega CD", "genesis_plus_gx"),
        Platform("sega32x", "Sega 32X", "Sega", 1994, listOf("sega32x", "32x"),
            setOf("32x") + zip, "genesis", 0xFFF4511E, 19, 33,
            "Sega - 32X", "picodrive"),
        Platform("saturn", "Sega Saturn", "Sega", 1994, listOf("saturn"),
            setOf("cue", "chd", "iso", "m3u", "ccd"), "cd", 0xFF455A64, 22, 17,
            "Sega - Saturn", "yabasanshiro"),
        Platform("dreamcast", "Dreamcast", "Sega", 1998, listOf("dreamcast", "dc"),
            setOf("gdi", "cdi", "chd", "m3u", "cue"), "cd", 0xFFFF7043, 23, 16,
            "Sega - Dreamcast", "flycast"),
        Platform("psx", "PlayStation", "Sony", 1994, listOf("psx", "ps1", "playstation"),
            setOf("cue", "chd", "pbp", "m3u", "iso", "img", "ccd"), "psx", 0xFF78909C, 57, 10,
            "Sony - PlayStation", "swanstation"),
        Platform("ps2", "PlayStation 2", "Sony", 2000, listOf("ps2", "playstation2"),
            setOf("iso", "chd", "cso", "gz", "m3u"), "dvd", 0xFF283593, 58, 11,
            "Sony - PlayStation 2", null),
        Platform("psp", "PlayStation Portable", "Sony", 2004, listOf("psp"),
            setOf("iso", "cso", "pbp", "chd"), "umd", 0xFF37474F, 61, 13,
            "Sony - PlayStation Portable", "ppsspp"),
        Platform("pce", "PC Engine / TurboGrafx-16", "NEC", 1987, listOf("pcengine", "pce", "tg16", "turbografx16"),
            setOf("pce", "sgx") + zip, "hucard", 0xFFFF8F00, 31, 34,
            "NEC - PC Engine - TurboGrafx 16", "mednafen_pce_fast"),
        Platform("ngp", "Neo Geo Pocket", "SNK", 1998, listOf("ngp", "ngpc", "neogeopocket"),
            setOf("ngp", "ngc", "ngpc") + zip, "smallcart", 0xFF00ACC1, 82, 4923,
            "SNK - Neo Geo Pocket Color", "mednafen_ngp"),
        Platform("wswan", "WonderSwan", "Bandai", 1999, listOf("wonderswan", "wswan", "wonderswancolor", "wsc"),
            setOf("ws", "wsc") + zip, "smallcart", 0xFF8D6E63, 45, 4925,
            "Bandai - WonderSwan Color", "mednafen_wswan"),
        Platform("atari2600", "Atari 2600", "Atari", 1977, listOf("atari2600", "a2600", "2600"),
            setOf("a26", "bin") + zip, "atari2600", 0xFFBF360C, 26, 22,
            "Atari - 2600", "stella"),
        Platform("atari7800", "Atari 7800", "Atari", 1986, listOf("atari7800", "a7800", "7800"),
            setOf("a78", "bin") + zip, "atari2600", 0xFF6D4C41, 41, 27,
            "Atari - 7800", "prosystem"),
        Platform("lynx", "Atari Lynx", "Atari", 1989, listOf("atarilynx", "lynx"),
            setOf("lnx", "lyx") + zip, "smallcart", 0xFFFFB300, 28, 4924,
            "Atari - Lynx", "handy"),
        Platform("coleco", "ColecoVision", "Coleco", 1982, listOf("colecovision", "coleco"),
            setOf("col", "rom") + zip, "atari2600", 0xFF424242, 48, 31,
            "Coleco - ColecoVision", "gearcoleco"),
        Platform("arcade", "Arcade", "Various", 1978, listOf("arcade", "mame", "fbneo", "fba", "neogeo"),
            setOf("zip", "7z"), "generic", 0xFFFFD600, 75, 23,
            "MAME", "fbneo"),
    )

    private val byId = all.associateBy { it.id }
    private val byFolder: Map<String, Platform> =
        all.flatMap { p -> p.folders.map { it.lowercase() to p } }.toMap()

    fun get(id: String): Platform? = byId[id]
    fun forFolder(name: String): Platform? = byFolder[name.lowercase().replace(" ", "").replace("_", "")]
}
